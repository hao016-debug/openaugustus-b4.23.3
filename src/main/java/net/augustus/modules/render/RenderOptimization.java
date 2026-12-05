package net.augustus.modules.render;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.augustus.ClientManagers;
import net.augustus.events.EventShouldRenderEntity;
import net.augustus.events.listeners.ShouldRenderEntityListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.render.optimization.RenderOptimizationState;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;

public class RenderOptimization extends Module implements ShouldRenderEntityListener {
   private final BooleanValue entityCulling;
   private final DoubleValue cullingDistance;
   private final DoubleValue cullingInterval;
   private final BooleanValue visGraphLimit;
   private final BooleanValue chunkThrottle;
   private final DoubleValue chunkDelay;
   private final Map<UUID, OcclusionQuery> queries = new HashMap<>();
   private final boolean supportsOpenGl33 = GLContext.getCapabilities().OpenGL33;
   private final ByteBuffer colorMaskBuffer = BufferUtils.createByteBuffer(4);
   private long lastCleanupTimeMs;

   public RenderOptimization() {
      super("RenderOptimization", "Render-Optimierung", new Color(83, 173, 255), Categorys.RENDER);
      this.entityCulling = (BooleanValue)new BooleanValue(this, "Entity Culling", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.cullingDistance = (DoubleValue)new DoubleValue(this, "Culling Distance", 48.0, 16.0, 128.0, 0)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.cullingInterval = (DoubleValue)new DoubleValue(this, "Culling Interval", 25.0, 10.0, 100.0, 0)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.visGraphLimit = (BooleanValue)new BooleanValue(this, "Limit VisGraph Scan", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.chunkThrottle = (BooleanValue)new BooleanValue(this, "Limit Chunk Updates", false)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.chunkDelay = (DoubleValue)((DoubleValue)new DoubleValue(this, "Chunk Delay", 5.0, 1.0, 12.0, 0)
            .withChangeListener(this::syncState))
         .visibleWhen(() -> this.chunkThrottle.getValue())
         .markVisualOnly();
      this.setDescription("Caches render hot paths and optionally culls occluded entities or limits chunk builds.");
      this.setLoadFromConfig(true);
   }

   @Override
   public void onEnable() {
      this.syncState();
   }

   @Override
   public void onDisable() {
      RenderOptimizationState.deactivate();
      this.releaseQueries();
   }

   @Override
   public void onAfterDeserialize() {
      this.syncState();
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription(EventShouldRenderEntity.ID);
   }

   @Override
   public void onShouldRenderEntity(EventShouldRenderEntity event) {
      if (event.shouldRender() || !RenderOptimizationState.isEntityCullingEnabled()) {
         return;
      }

      Entity entity = event.getEntity();
      if (entity == null || !(entity instanceof EntityLivingBase) || this.shouldBypassCulling(entity)) {
         return;
      }

      if (this.isOccluded(entity)) {
         event.setShouldRender(true);
      }
   }

   private void syncState() {
      RenderOptimizationState.update(
         this.isToggled(),
         this.entityCulling != null && this.entityCulling.getValue(),
         this.cullingDistance == null ? 48.0 : this.cullingDistance.getValue(),
         this.cullingInterval == null ? 25L : (long)this.cullingInterval.getValue(),
         this.visGraphLimit != null && this.visGraphLimit.getValue(),
         this.chunkThrottle != null && this.chunkThrottle.getValue(),
         this.chunkDelay == null ? 75L : (long)this.chunkDelay.getValue() * 15L
      );
   }

   private boolean shouldBypassCulling(Entity entity) {
      if (entity == mc.thePlayer
         || entity.entityWorld == null
         || entity.entityWorld != mc.theWorld
         || mc.thePlayer == null
         || entity.isInvisibleToPlayer(mc.thePlayer)
         || entity.getUniqueID() == null) {
         return true;
      }

      if (entity instanceof EntityArmorStand && ((EntityArmorStand)entity).hasMarker()) {
         return true;
      }

      if (mc.thePlayer.getDistanceSqToEntity(entity) > RenderOptimizationState.getCullingDistanceSq()) {
         return true;
      }

      return ClientManagers.moduleManager != null
         && ClientManagers.moduleManager.killAura != null
         && ClientManagers.moduleManager.killAura.isToggled()
         && ClientManagers.moduleManager.killAura.target == entity;
   }

   private boolean isOccluded(Entity entity) {
      long now = System.currentTimeMillis();
      this.cleanupQueries(now);

      UUID uuid = entity.getUniqueID();
      OcclusionQuery query = this.queries.get(uuid);
      if (query == null) {
         query = new OcclusionQuery(entity.getEntityId());
         this.queries.put(uuid, query);
      }

      query.entityId = entity.getEntityId();
      this.pollQuery(query);
      if (query.nextQuery == 0 && now - query.lastQueryTimeMs >= RenderOptimizationState.getCullingIntervalMillis()) {
         this.startQuery(entity, query, now);
      }

      return query.occluded;
   }

   private void pollQuery(OcclusionQuery query) {
      if (query.nextQuery == 0) {
         return;
      }

      if (GL15.glGetQueryObjecti(query.nextQuery, GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
         query.occluded = GL15.glGetQueryObjecti(query.nextQuery, GL15.GL_QUERY_RESULT) == 0;
         GL15.glDeleteQueries(query.nextQuery);
         query.nextQuery = 0;
      }
   }

   private void startQuery(Entity entity, OcclusionQuery query, long now) {
      int queryId = GL15.glGenQueries();
      if (queryId == 0) {
         return;
      }

      boolean depthEnabled = GlStateManager.isDepthEnabled();
      boolean depthMask = GlStateManager.isDepthMaskEnabled();
      boolean alphaEnabled = GlStateManager.isAlphaEnabled();
      boolean cullEnabled = GlStateManager.isCullEnabled();
      this.colorMaskBuffer.clear();
      GL11.glGetBoolean(GL11.GL_COLOR_WRITEMASK, this.colorMaskBuffer);
      boolean red = this.colorMaskBuffer.get(0) != 0;
      boolean green = this.colorMaskBuffer.get(1) != 0;
      boolean blue = this.colorMaskBuffer.get(2) != 0;
      boolean alpha = this.colorMaskBuffer.get(3) != 0;
      int mode = this.supportsOpenGl33 ? GL33.GL_ANY_SAMPLES_PASSED : GL15.GL_SAMPLES_PASSED;
      boolean queryStarted = false;

      try {
         if (!depthEnabled) {
            GlStateManager.enableDepth();
         }

         GlStateManager.depthMask(false);
         GlStateManager.colorMask(false, false, false, false);
         GlStateManager.disableAlpha();
         GlStateManager.disableCull();
         GL15.glBeginQuery(mode, queryId);
         queryStarted = true;
         this.drawQueryBox(entity.getEntityBoundingBox().expand(0.1, 0.1, 0.1));
         GL15.glEndQuery(mode);
         queryStarted = false;
      } catch (RuntimeException e) {
         if (queryStarted) {
            try {
               GL15.glEndQuery(mode);
            } catch (RuntimeException ignored) {
            }
         }

         try {
            GL15.glDeleteQueries(queryId);
         } catch (RuntimeException ignored) {
         }

         return;
      } finally {
         GlStateManager.colorMask(red, green, blue, alpha);
         GlStateManager.depthMask(depthMask);
         if (alphaEnabled) {
            GlStateManager.enableAlpha();
         } else {
            GlStateManager.disableAlpha();
         }

         if (cullEnabled) {
            GlStateManager.enableCull();
         } else {
            GlStateManager.disableCull();
         }

         if (!depthEnabled) {
            GlStateManager.disableDepth();
         }
      }

      query.nextQuery = queryId;
      query.lastQueryTimeMs = now;
   }

   private void drawQueryBox(AxisAlignedBB box) {
      double renderX = mc.getRenderManager().getRenderPosX();
      double renderY = mc.getRenderManager().getRenderPosY();
      double renderZ = mc.getRenderManager().getRenderPosZ();
      double minX = box.minX - renderX;
      double minY = box.minY - renderY;
      double minZ = box.minZ - renderZ;
      double maxX = box.maxX - renderX;
      double maxY = box.maxY - renderY;
      double maxZ = box.maxZ - renderZ;
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer renderer = tessellator.getWorldRenderer();
      renderer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);

      this.addQuad(renderer, minX, minY, minZ, maxX, minY, minZ, maxX, maxY, minZ, minX, maxY, minZ);
      this.addQuad(renderer, maxX, minY, maxZ, minX, minY, maxZ, minX, maxY, maxZ, maxX, maxY, maxZ);
      this.addQuad(renderer, minX, minY, maxZ, minX, minY, minZ, minX, maxY, minZ, minX, maxY, maxZ);
      this.addQuad(renderer, maxX, minY, minZ, maxX, minY, maxZ, maxX, maxY, maxZ, maxX, maxY, minZ);
      this.addQuad(renderer, minX, minY, minZ, minX, minY, maxZ, maxX, minY, maxZ, maxX, minY, minZ);
      this.addQuad(renderer, minX, maxY, maxZ, minX, maxY, minZ, maxX, maxY, minZ, maxX, maxY, maxZ);
      tessellator.draw();
   }

   private void addQuad(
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

   private void cleanupQueries(long now) {
      if (now - this.lastCleanupTimeMs < 1000L) {
         return;
      }

      this.lastCleanupTimeMs = now;
      Iterator<Map.Entry<UUID, OcclusionQuery>> iterator = this.queries.entrySet().iterator();

      while (iterator.hasNext()) {
         OcclusionQuery query = iterator.next().getValue();
         if (mc.theWorld == null || mc.theWorld.getEntityByID(query.entityId) == null) {
            if (query.nextQuery != 0) {
               GL15.glDeleteQueries(query.nextQuery);
            }

            iterator.remove();
         }
      }
   }

   private void releaseQueries() {
      for (OcclusionQuery query : this.queries.values()) {
         if (query.nextQuery != 0) {
            GL15.glDeleteQueries(query.nextQuery);
         }
      }

      this.queries.clear();
   }

   private static final class OcclusionQuery {
      private int entityId;
      private int nextQuery;
      private boolean occluded;
      private long lastQueryTimeMs;

      private OcclusionQuery(int entityId) {
         this.entityId = entityId;
      }
   }
}
