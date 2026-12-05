package net.augustus.render.optimization;

public final class RenderOptimizationState {
   private static volatile boolean active;
   private static volatile boolean entityCulling;
   private static volatile boolean cullPlayers;
   private static volatile boolean visGraphLimit;
   private static volatile boolean chunkThrottle;
   private static volatile boolean adaptiveChunkBudget;
   private static volatile boolean reuseVisibleChunks;
   private static volatile boolean particleCulling;
   private static volatile boolean fastTextureUpload;
   private static volatile boolean fastGlyphLookup;
   private static volatile boolean cacheSkyColor;
   private static volatile long configuredChunkDelayMillis = 75L;
   private static volatile long chunkDelayMillis;
   private static volatile double cullingDistanceSq = 48.0 * 48.0;
   private static volatile long cullingIntervalMillis = 25L;

   private RenderOptimizationState() {
   }

   public static void update(
      boolean active,
      boolean entityCulling,
      boolean cullPlayers,
      double cullingDistance,
      long cullingIntervalMillis,
      boolean visGraphLimit,
      boolean chunkThrottle,
      long chunkDelayMillis,
      boolean adaptiveChunkBudget,
      boolean reuseVisibleChunks,
      boolean particleCulling,
      boolean fastTextureUpload,
      boolean fastGlyphLookup,
      boolean cacheSkyColor
   ) {
      RenderOptimizationState.active = active;
      RenderOptimizationState.entityCulling = entityCulling;
      RenderOptimizationState.cullPlayers = cullPlayers;
      RenderOptimizationState.cullingDistanceSq = cullingDistance * cullingDistance;
      RenderOptimizationState.cullingIntervalMillis = Math.max(1L, cullingIntervalMillis);
      RenderOptimizationState.visGraphLimit = visGraphLimit;
      RenderOptimizationState.chunkThrottle = chunkThrottle;
      RenderOptimizationState.configuredChunkDelayMillis = Math.max(0L, chunkDelayMillis);
      RenderOptimizationState.adaptiveChunkBudget = adaptiveChunkBudget;
      RenderOptimizationState.reuseVisibleChunks = reuseVisibleChunks;
      RenderOptimizationState.particleCulling = particleCulling;
      RenderOptimizationState.fastTextureUpload = fastTextureUpload;
      RenderOptimizationState.fastGlyphLookup = fastGlyphLookup;
      RenderOptimizationState.cacheSkyColor = cacheSkyColor;
      RenderOptimizationState.chunkDelayMillis = RenderOptimizationState.configuredChunkDelayMillis;
      ChunkUpdateBudget.configure(
         active && chunkThrottle,
         active && adaptiveChunkBudget,
         RenderOptimizationState.configuredChunkDelayMillis
      );
   }

   public static void deactivate() {
      active = false;
      entityCulling = false;
      cullPlayers = false;
      visGraphLimit = false;
      chunkThrottle = false;
      adaptiveChunkBudget = false;
      reuseVisibleChunks = false;
      particleCulling = false;
      fastTextureUpload = false;
      fastGlyphLookup = false;
      cacheSkyColor = false;
      ChunkUpdateBudget.configure(false, false, 0L);
   }

   public static boolean isEntityCullingEnabled() {
      return active && entityCulling;
   }

   public static boolean isCullPlayersEnabled() {
      return active && cullPlayers;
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

   public static boolean isAdaptiveChunkBudgetEnabled() {
      return active && chunkThrottle && adaptiveChunkBudget;
   }

   public static boolean isReuseVisibleChunksEnabled() {
      return active && reuseVisibleChunks;
   }

   public static boolean isParticleCullingEnabled() {
      return active && particleCulling;
   }

   public static boolean isFastTextureUploadEnabled() {
      return active && fastTextureUpload;
   }

   public static boolean isFastGlyphLookupEnabled() {
      return active && fastGlyphLookup;
   }

   public static boolean isCacheSkyColorEnabled() {
      return active && cacheSkyColor;
   }

   public static long getChunkDelayMillis() {
      return configuredChunkDelayMillis;
   }

   public static long getConfiguredChunkDelayMillis() {
      return configuredChunkDelayMillis;
   }
}
