package net.augustus.render.optimization;

import net.minecraft.entity.Entity;

/**
 * Changes the chunk-builder wait based on whether the camera is moving. A stationary camera has a
 * finite chunk backlog, so waiting less lets the world settle sooner.
 */
public final class ChunkUpdateBudget {
   private static final long SAMPLE_MILLIS = 50L;
   private static final long MAX_WAIT_MILLIS = 50L;
   private static final double MOVING_THRESHOLD_SQUARED = 0.0025D;
   private static final float TURNING_THRESHOLD = 2.0F;
   private static final Object MONITOR = new Object();
   private static volatile boolean throttle;
   private static volatile boolean adaptive;
   private static volatile long currentDelayMillis;
   private static boolean tracking;
   private static double lastX;
   private static double lastY;
   private static double lastZ;
   private static float lastYaw;
   private static float lastPitch;
   private static long lastSampleMillis;

   private ChunkUpdateBudget() {
   }

   public static void configure(boolean throttleEnabled, boolean adaptiveEnabled, long delayMillis) {
      throttle = throttleEnabled;
      adaptive = adaptiveEnabled;
      if (!throttleEnabled) {
         setDelay(0L);
      } else if (!adaptiveEnabled) {
         setDelay(Math.max(1L, delayMillis));
      } else if (!tracking) {
         setDelay(Math.max(1L, delayMillis));
      }
   }

   public static void onRenderFrame(Entity camera) {
      if (!throttle || !adaptive || camera == null) {
         tracking = false;
         return;
      }

      long now = System.currentTimeMillis();
      if (!tracking) {
         remember(camera, now);
         setDelay(Math.max(1L, RenderOptimizationState.getConfiguredChunkDelayMillis()));
         return;
      }

      if (now - lastSampleMillis < SAMPLE_MILLIS) {
         return;
      }

      double dx = camera.posX - lastX;
      double dy = camera.posY - lastY;
      double dz = camera.posZ - lastZ;
      boolean moving = dx * dx + dy * dy + dz * dz > MOVING_THRESHOLD_SQUARED
         || Math.abs(camera.rotationYaw - lastYaw) > TURNING_THRESHOLD
         || Math.abs(camera.rotationPitch - lastPitch) > TURNING_THRESHOLD;
      remember(camera, now);
      long base = Math.max(1L, RenderOptimizationState.getConfiguredChunkDelayMillis());
      setDelay(moving ? base : Math.max(1L, base / 2L));
   }

   public static void awaitDelay() throws InterruptedException {
      synchronized (MONITOR) {
         long delay = currentDelayMillis;
         long deadline = System.currentTimeMillis() + delay;
         while (delay > 0L) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0L) {
               return;
            }

            MONITOR.wait(Math.min(remaining, MAX_WAIT_MILLIS));
            long updatedDelay = currentDelayMillis;
            if (updatedDelay != delay) {
               delay = updatedDelay;
               deadline = System.currentTimeMillis() + delay;
            }
         }
      }
   }

   public static void reset() {
      tracking = false;
      lastSampleMillis = 0L;
   }

   private static void remember(Entity camera, long now) {
      lastX = camera.posX;
      lastY = camera.posY;
      lastZ = camera.posZ;
      lastYaw = camera.rotationYaw;
      lastPitch = camera.rotationPitch;
      lastSampleMillis = now;
      tracking = true;
   }

   private static void setDelay(long delay) {
      if (currentDelayMillis == delay) {
         return;
      }

      currentDelayMillis = delay;
      synchronized (MONITOR) {
         MONITOR.notifyAll();
      }
   }
}
