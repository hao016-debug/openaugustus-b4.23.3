package net.augustus.render.optimization;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

/**
 * Allows Forge's visible chunk list to survive camera movement too small to change its contents.
 * Non-camera invalidations are handled by RenderGlobal before this class is consulted.
 */
public final class VisibleChunkReuse {
   private static final double POSITION_THRESHOLD = 0.25D;
   private static final float ROTATION_THRESHOLD = 0.5F;
   private static final long MAX_REUSE_MILLIS = 200L;
   private static double anchorX;
   private static double anchorY;
   private static double anchorZ;
   private static float anchorYaw;
   private static float anchorPitch;
   private static int anchorChunkX = Integer.MIN_VALUE;
   private static int anchorChunkY;
   private static int anchorChunkZ;
   private static long anchorMillis;
   private static float anchorFov;
   private static int anchorWidth;
   private static int anchorHeight;

   private VisibleChunkReuse() {
   }

   public static boolean canReuse(Entity camera, Minecraft mc) {
      if (!RenderOptimizationState.isReuseVisibleChunksEnabled() || anchorChunkX == Integer.MIN_VALUE) {
         return false;
      }

      double dx = camera.posX - anchorX;
      double dy = camera.posY - anchorY;
      double dz = camera.posZ - anchorZ;
      boolean moved = dx * dx + dy * dy + dz * dz > POSITION_THRESHOLD * POSITION_THRESHOLD
         || camera.chunkCoordX != anchorChunkX
         || camera.chunkCoordY != anchorChunkY
         || camera.chunkCoordZ != anchorChunkZ;
      boolean turned = Math.abs(wrap(camera.rotationYaw - anchorYaw)) > ROTATION_THRESHOLD
         || Math.abs(camera.rotationPitch - anchorPitch) > ROTATION_THRESHOLD;
      boolean projectionChanged = anchorFov != mc.gameSettings.fovSetting
         || anchorWidth != mc.displayWidth
         || anchorHeight != mc.displayHeight;
      return !moved && !turned && !projectionChanged && System.currentTimeMillis() - anchorMillis <= MAX_REUSE_MILLIS;
   }

   public static void markRebuilt(Entity camera, Minecraft mc) {
      anchorX = camera.posX;
      anchorY = camera.posY;
      anchorZ = camera.posZ;
      anchorYaw = camera.rotationYaw;
      anchorPitch = camera.rotationPitch;
      anchorChunkX = camera.chunkCoordX;
      anchorChunkY = camera.chunkCoordY;
      anchorChunkZ = camera.chunkCoordZ;
      anchorMillis = System.currentTimeMillis();
      anchorFov = mc.gameSettings.fovSetting;
      anchorWidth = mc.displayWidth;
      anchorHeight = mc.displayHeight;
   }

   public static void reset() {
      anchorChunkX = Integer.MIN_VALUE;
      anchorMillis = 0L;
   }

   private static float wrap(float degrees) {
      float wrapped = degrees % 360.0F;
      if (wrapped >= 180.0F) {
         wrapped -= 360.0F;
      }
      if (wrapped < -180.0F) {
         wrapped += 360.0F;
      }
      return wrapped;
   }
}
