package net.augustus.render.optimization;

public final class RenderOptimizationState {
   private static volatile boolean active;
   private static volatile boolean entityCulling;
   private static volatile boolean visGraphLimit;
   private static volatile boolean chunkThrottle;
   private static volatile long chunkDelayMillis;
   private static volatile double cullingDistanceSq = 48.0 * 48.0;
   private static volatile long cullingIntervalMillis = 25L;

   private RenderOptimizationState() {
   }

   public static void update(
      boolean active,
      boolean entityCulling,
      double cullingDistance,
      long cullingIntervalMillis,
      boolean visGraphLimit,
      boolean chunkThrottle,
      long chunkDelayMillis
   ) {
      RenderOptimizationState.active = active;
      RenderOptimizationState.entityCulling = entityCulling;
      RenderOptimizationState.cullingDistanceSq = cullingDistance * cullingDistance;
      RenderOptimizationState.cullingIntervalMillis = Math.max(1L, cullingIntervalMillis);
      RenderOptimizationState.visGraphLimit = visGraphLimit;
      RenderOptimizationState.chunkThrottle = chunkThrottle;
      RenderOptimizationState.chunkDelayMillis = Math.max(0L, chunkDelayMillis);
   }

   public static void deactivate() {
      active = false;
      entityCulling = false;
      visGraphLimit = false;
      chunkThrottle = false;
   }

   public static boolean isEntityCullingEnabled() {
      return active && entityCulling;
   }

   public static double getCullingDistanceSq() {
      return cullingDistanceSq;
   }

   public static long getCullingIntervalMillis() {
      return cullingIntervalMillis;
   }

   public static boolean isVisGraphLimitEnabled() {
      return active && visGraphLimit;
   }

   public static boolean isChunkThrottleEnabled() {
      return active && chunkThrottle;
   }

   public static long getChunkDelayMillis() {
      return chunkDelayMillis;
   }
}
