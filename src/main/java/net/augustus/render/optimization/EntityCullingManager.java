package net.augustus.render.optimization;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.augustus.ClientManagers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;

/**
 * Batched, non-blocking hardware occlusion queries for inexpensive entity types.
 *
 * <p>The result is advisory. Unknown or stale entities are visible, and culling only starts after
 * enough entities have actually been hidden to pay for the probes.</p>
 */
public final class EntityCullingManager {
   private static final EntityCullingManager INSTANCE = new EntityCullingManager();
   private static final int MAX_QUERIES = 512;
   private static final double PROBE_EXPANSION = 0.15D;
   private static final double NAMEPLATE_HEADROOM = 1.8D;
   private static final int RATE_WINDOW = 256;
   private static final double IDLE_FRACTION = 0.05D;
   private static final double BUSY_FRACTION = 0.10D;
   private static final double CULL_FLOOR = 8.0D;
   private static final long SCOUT_INTERVAL_MILLIS = 500L;
   private static final long CLEANUP_INTERVAL_MILLIS = 1000L;
   private static final long STATE_STALE_MILLIS = 5000L;

   private final Map<Entity, CullState> states = new IdentityHashMap<>();
   private final List<CullState> pendingProbes = new ArrayList<>();
   private final List<CullState> candidates = new ArrayList<>();
   private final ArrayDeque<Integer> freeQueries = new ArrayDeque<>();
   // LWJGL 2 validates this call against GL_MAX_COLOR_ATTACHMENTS (16), not four channels.
   private final ByteBuffer colorMask = BufferUtils.createByteBuffer(16);
   private final boolean supported = GLContext.getCapabilities().OpenGL15;
   private final int queryTarget = GLContext.getCapabilities().OpenGL33
      ? GL33.GL_ANY_SAMPLES_PASSED
      : GL15.GL_SAMPLES_PASSED;
   private WorldClient lastWorld;
   private int allocatedQueries;
   private boolean scouting = true;
   private boolean discardVerdicts;
   private long lastSweepMillis;
   private long lastCleanupMillis;
   private int windowHarvested;
   private int windowOccluded;
   private int windowSweeps;

   private EntityCullingManager() {
   }

   public static void update(Minecraft mc, ICamera camera, double renderPosX, double renderPosY, double renderPosZ) {
      INSTANCE.updateInternal(mc, camera, renderPosX, renderPosY, renderPosZ);
   }

   public static boolean isOccluded(Entity entity) {
      return INSTANCE.isOccludedInternal(entity);
   }

   public static void resetWorld() {
      INSTANCE.lastWorld = null;
      INSTANCE.resetPass();
   }

   public static void release() {
      INSTANCE.releaseQueries();
   }

   private void updateInternal(Minecraft mc, ICamera camera, double renderPosX, double renderPosY, double renderPosZ) {
      updateWorld(mc.theWorld instanceof WorldClient ? (WorldClient)mc.theWorld : null);
      if (!RenderOptimizationState.isEntityCullingEnabled()
         || !this.supported
         || mc.theWorld == null
         || mc.getRenderViewEntity() == null) {
         return;
      }

      this.harvest();
      long now = System.currentTimeMillis();
      long interval = this.scouting
         ? SCOUT_INTERVAL_MILLIS
         : RenderOptimizationState.getCullingIntervalMillis();
      if (now - this.lastSweepMillis < interval) {
         return;
      }

      this.lastSweepMillis = now;
      this.windowSweeps++;
      this.cleanupStates(now, mc);
      Entity viewEntity = mc.getRenderViewEntity();
      this.candidates.clear();
      List<Entity> loadedEntities = mc.theWorld.getLoadedEntityList();

      for (Entity entity : loadedEntities) {
         CullState state = this.stateFor(entity);
         state.lastSeenMillis = now;
         if (!this.isCullable(entity, viewEntity) || this.isOutsideDistance(entity, renderPosX, renderPosY, renderPosZ)) {
            state.inFrustum = false;
            state.occluded = false;
            continue;
         }

         AxisAlignedBB box = entity.getEntityBoundingBox();
         if (box.hasNaN() || box.getAverageEdgeLength() == 0.0D) {
            box = new AxisAlignedBB(
               entity.posX - 0.5D,
               entity.posY - 0.5D,
               entity.posZ - 0.5D,
               entity.posX + 0.5D,
               entity.posY + 0.5D,
               entity.posZ + 0.5D
            );
         }

         if (!entity.isInRangeToRender3d(renderPosX, renderPosY, renderPosZ)
            || !entity.ignoreFrustumCheck && !camera.isBoundingBoxInFrustum(box)) {
            state.inFrustum = false;
            state.occluded = false;
            continue;
         }

         this.candidates.add(state);
      }

      boolean discard = this.discardVerdicts;
      this.discardVerdicts = false;
      this.beginProbeState();
      try {
         WorldRenderer renderer = Tessellator.getInstance().getWorldRenderer();
         for (CullState state : this.candidates) {
            Entity entity = state.entity;
            boolean reentered = discard || !state.inFrustum;
            state.inFrustum = true;
            if (reentered) {
               state.occluded = false;
            }

            if (state.queryPending
               || !reentered
                  && now - state.lastProbeMillis < RenderOptimizationState.getCullingIntervalMillis()) {
               continue;
            }

            AxisAlignedBB box = entity.getEntityBoundingBox().expand(PROBE_EXPANSION, PROBE_EXPANSION, PROBE_EXPANSION);
            if (entity instanceof EntityPlayer) {
               box = box.addCoord(0.0D, NAMEPLATE_HEADROOM, 0.0D);
            }

            if (contains(box, renderPosX, renderPosY, renderPosZ)) {
               state.occluded = false;
               continue;
            }

            int queryId = this.acquireQuery();
            if (queryId == 0) {
               state.occluded = false;
               continue;
            }

            state.queryId = queryId;
            state.queryPending = true;
            state.lastProbeMillis = now;
            this.pendingProbes.add(state);
            GL15.glBeginQuery(this.queryTarget, queryId);
            drawBox(renderer, box, renderPosX, renderPosY, renderPosZ);
            GL15.glEndQuery(this.queryTarget);
         }
      } finally {
         this.endProbeState();
      }
   }

   private boolean isOccludedInternal(Entity entity) {
      if (!RenderOptimizationState.isEntityCullingEnabled()
         || this.scouting
         || !this.supported
         || entity == null
         || !this.isCullable(entity, Minecraft.getMinecraft().getRenderViewEntity())) {
         return false;
      }

      CullState state = this.states.get(entity);
      if (state == null) {
         return false;
      }

      state.lastSeenMillis = System.currentTimeMillis();
      return state.occluded;
   }

   private boolean isCullable(Entity entity, Entity viewEntity) {
      if (entity == null
         || entity == viewEntity
         || Minecraft.getMinecraft().thePlayer == null
         || entity.entityWorld != Minecraft.getMinecraft().theWorld
         || entity.getUniqueID() == null
         || entity.hasCustomName()
         || entity.isInvisibleToPlayer(Minecraft.getMinecraft().thePlayer)) {
         return false;
      }

      if (entity instanceof EntityArmorStand && ((EntityArmorStand)entity).hasMarker()) {
         return false;
      }

      if (ClientManagers.moduleManager != null
         && ClientManagers.moduleManager.killAura != null
         && ClientManagers.moduleManager.killAura.isToggled()
         && ClientManagers.moduleManager.killAura.target == entity) {
         return false;
      }

      if (entity instanceof EntityPlayer) {
         return RenderOptimizationState.isCullPlayersEnabled();
      }

      return entity instanceof EntityArmorStand || entity instanceof EntityItem;
   }

   private boolean isOutsideDistance(Entity entity, double x, double y, double z) {
      double dx = entity.posX - x;
      double dy = entity.posY - y;
      double dz = entity.posZ - z;
      return dx * dx + dy * dy + dz * dz > RenderOptimizationState.getCullingDistanceSq();
   }

   private void harvest() {
      for (int i = this.pendingProbes.size() - 1; i >= 0; i--) {
         CullState state = this.pendingProbes.get(i);
         if (GL15.glGetQueryObjecti(state.queryId, GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
            continue;
         }

         boolean occluded = state.inFrustum && GL15.glGetQueryObjecti(state.queryId, GL15.GL_QUERY_RESULT) == 0;
         state.occluded = occluded;
         state.queryPending = false;
         this.windowHarvested++;
         if (occluded) {
            this.windowOccluded++;
         }

         if (this.windowHarvested >= RATE_WINDOW) {
            double fraction = this.windowOccluded / (double)this.windowHarvested;
            double hiddenPerSweep = this.windowOccluded / Math.max(1.0D, (double)this.windowSweeps);
            if (fraction <= IDLE_FRACTION || hiddenPerSweep < CULL_FLOOR) {
               this.scouting = true;
            } else if (fraction >= BUSY_FRACTION && this.scouting) {
               this.scouting = false;
               this.discardVerdicts = true;
            }

            this.windowHarvested = 0;
            this.windowOccluded = 0;
            this.windowSweeps = 0;
         }

         int queryId = state.queryId;
         state.queryId = 0;
         this.freeQueries.addLast(queryId);
         swapRemove(this.pendingProbes, i);
      }
   }

   private int acquireQuery() {
      Integer pooled = this.freeQueries.pollFirst();
      if (pooled != null) {
         return pooled;
      }

      if (this.allocatedQueries >= MAX_QUERIES) {
         return 0;
      }

      this.allocatedQueries++;
      return GL15.glGenQueries();
   }

   private CullState stateFor(Entity entity) {
      CullState state = this.states.get(entity);
      if (state == null) {
         state = new CullState(entity);
         this.states.put(entity, state);
      }

      return state;
   }

   private void cleanupStates(long now, Minecraft mc) {
      if (now - this.lastCleanupMillis < CLEANUP_INTERVAL_MILLIS) {
         return;
      }

      this.lastCleanupMillis = now;
      Iterator<Map.Entry<Entity, CullState>> iterator = this.states.entrySet().iterator();
      while (iterator.hasNext()) {
         CullState state = iterator.next().getValue();
         Entity entity = state.entity;
         if (!state.queryPending
            && (entity.isDead
               || entity.entityWorld != mc.theWorld
               || now - state.lastSeenMillis > STATE_STALE_MILLIS)) {
            iterator.remove();
         }
      }
   }

   private void updateWorld(WorldClient world) {
      if (world == this.lastWorld) {
         return;
      }

      this.resetPass();
      this.lastWorld = world;
   }

   private void resetPass() {
      for (CullState state : this.pendingProbes) {
         state.queryPending = false;
         state.occluded = false;
         state.inFrustum = false;
         if (state.queryId != 0) {
            this.freeQueries.addLast(state.queryId);
            state.queryId = 0;
         }
      }

      this.pendingProbes.clear();
      this.candidates.clear();
      this.states.clear();
      this.scouting = true;
      this.discardVerdicts = false;
      this.lastSweepMillis = 0L;
      this.lastCleanupMillis = 0L;
      this.windowHarvested = 0;
      this.windowOccluded = 0;
      this.windowSweeps = 0;
   }

   private void releaseQueries() {
      this.resetPass();
      while (!this.freeQueries.isEmpty()) {
         int query = this.freeQueries.pollFirst();
         if (query != 0) {
            GL15.glDeleteQueries(query);
         }
      }

      this.allocatedQueries = 0;
   }

   private void beginProbeState() {
      this.depthEnabled = GlStateManager.isDepthEnabled();
      this.depthMask = GlStateManager.isDepthMaskEnabled();
      this.textureEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
      this.colorMask.clear();
      GL11.glGetBoolean(GL11.GL_COLOR_WRITEMASK, this.colorMask);
      this.red = this.colorMask.get(0) != 0;
      this.green = this.colorMask.get(1) != 0;
      this.blue = this.colorMask.get(2) != 0;
      this.alpha = this.colorMask.get(3) != 0;
      if (!this.depthEnabled) {
         GlStateManager.enableDepth();
      }

      GlStateManager.disableTexture2D();
      GlStateManager.depthMask(false);
      GlStateManager.colorMask(false, false, false, false);
   }

   private void endProbeState() {
      GlStateManager.colorMask(this.red, this.green, this.blue, this.alpha);
      GlStateManager.depthMask(this.depthMask);
      if (this.textureEnabled) {
         GlStateManager.enableTexture2D();
      } else {
         GlStateManager.disableTexture2D();
      }

      if (!this.depthEnabled) {
         GlStateManager.disableDepth();
      }
   }

   private boolean depthEnabled;
   private boolean depthMask;
   private boolean textureEnabled;
   private boolean red;
   private boolean green;
   private boolean blue;
   private boolean alpha;

   private static boolean contains(AxisAlignedBB box, double x, double y, double z) {
      return x >= box.minX && x <= box.maxX
         && y >= box.minY && y <= box.maxY
         && z >= box.minZ && z <= box.maxZ;
   }

   private static void drawBox(WorldRenderer renderer, AxisAlignedBB box, double renderX, double renderY, double renderZ) {
      double x0 = box.minX - renderX;
      double y0 = box.minY - renderY;
      double z0 = box.minZ - renderZ;
      double x1 = box.maxX - renderX;
      double y1 = box.maxY - renderY;
      double z1 = box.maxZ - renderZ;
      renderer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
      quad(renderer, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
      quad(renderer, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
      quad(renderer, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
      quad(renderer, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
      quad(renderer, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
      quad(renderer, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
      Tessellator.getInstance().draw();
   }

   private static void quad(
      WorldRenderer renderer,
      double x1,
      double y1,
      double z1,
      double x2,
      double y2,
      double z2,
      double x3,
      double y3,
      double z3,
      double x4,
      double y4,
      double z4
   ) {
      renderer.pos(x1, y1, z1).endVertex();
      renderer.pos(x2, y2, z2).endVertex();
      renderer.pos(x3, y3, z3).endVertex();
      renderer.pos(x4, y4, z4).endVertex();
   }

   private static <T> void swapRemove(List<T> list, int index) {
      int last = list.size() - 1;
      list.set(index, list.get(last));
      list.remove(last);
   }

   private static final class CullState {
      private final Entity entity;
      private int queryId;
      private boolean queryPending;
      private boolean inFrustum;
      private boolean occluded;
      private long lastProbeMillis;
      private long lastSeenMillis;

      private CullState(Entity entity) {
         this.entity = entity;
      }
   }
}
