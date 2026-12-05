package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.events.EventShouldRenderEntity;
import net.augustus.events.listeners.ShouldRenderEntityListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.render.optimization.EntityCullingManager;
import net.augustus.render.optimization.RenderOptimizationState;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;

public class RenderOptimization extends Module implements ShouldRenderEntityListener {
   private final BooleanValue entityCulling;
   private final BooleanValue cullPlayers;
   private final DoubleValue cullingDistance;
   private final DoubleValue cullingInterval;
   private final BooleanValue visGraphLimit;
   private final BooleanValue reuseVisibleChunks;
   private final BooleanValue particleCulling;
   private final BooleanValue fastTextureUpload;
   private final BooleanValue fastGlyphLookup;
   private final BooleanValue cacheSkyColor;
   private final BooleanValue chunkThrottle;
   private final BooleanValue adaptiveChunkBudget;
   private final DoubleValue chunkDelay;

   public RenderOptimization() {
      super("RenderOptimization", "Render-Optimierung", new Color(83, 173, 255), Categorys.RENDER);
      this.entityCulling = (BooleanValue)new BooleanValue(this, "Entity Culling", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.cullPlayers = (BooleanValue)new BooleanValue(this, "Cull Players", false)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.cullingDistance = (DoubleValue)((DoubleValue)new DoubleValue(this, "Culling Distance", 48.0, 16.0, 128.0, 0)
            .withChangeListener(this::syncState))
         .visibleWhen(() -> this.entityCulling.getValue())
         .markVisualOnly();
      this.cullingInterval = (DoubleValue)((DoubleValue)new DoubleValue(this, "Culling Interval", 50.0, 10.0, 200.0, 0)
            .withChangeListener(this::syncState))
         .visibleWhen(() -> this.entityCulling.getValue())
         .markVisualOnly();
      this.visGraphLimit = (BooleanValue)new BooleanValue(this, "Limit VisGraph Scan", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.reuseVisibleChunks = (BooleanValue)new BooleanValue(this, "Reuse Visible Chunks", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.particleCulling = (BooleanValue)new BooleanValue(this, "Particle Culling", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.fastTextureUpload = (BooleanValue)new BooleanValue(this, "Fast Texture Upload", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.fastGlyphLookup = (BooleanValue)new BooleanValue(this, "Fast Glyph Lookup", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.cacheSkyColor = (BooleanValue)new BooleanValue(this, "Cache Sky Color", true)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.chunkThrottle = (BooleanValue)new BooleanValue(this, "Limit Chunk Updates", false)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.adaptiveChunkBudget = (BooleanValue)new BooleanValue(this, "Adaptive Chunk Budget", false)
         .withChangeListener(this::syncState)
         .markVisualOnly();
      this.chunkDelay = (DoubleValue)((DoubleValue)new DoubleValue(this, "Chunk Delay", 5.0, 1.0, 12.0, 0)
            .withChangeListener(this::syncState))
         .visibleWhen(() -> this.chunkThrottle.getValue())
         .markVisualOnly();
      this.setDescription("Batches render hot paths, culls invisible geometry, and caches stable frame data.");
      this.setLoadFromConfig(true);
   }

   @Override
   public void onEnable() {
      this.syncState();
   }

   @Override
   public void onDisable() {
      RenderOptimizationState.deactivate();
      EntityCullingManager.release();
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
      if (!event.shouldRender() && EntityCullingManager.isOccluded(event.getEntity())) {
         event.setShouldRender(true);
      }
   }

   private void syncState() {
      RenderOptimizationState.update(
         this.isToggled(),
         this.getValue(this.entityCulling, true),
         this.getValue(this.cullPlayers, false),
         this.value(this.cullingDistance, 48.0),
         (long)this.value(this.cullingInterval, 50.0),
         this.getValue(this.visGraphLimit, true),
         this.getValue(this.chunkThrottle, false),
         (long)this.value(this.chunkDelay, 5.0) * 15L,
         this.getValue(this.adaptiveChunkBudget, false),
         this.getValue(this.reuseVisibleChunks, true),
         this.getValue(this.particleCulling, true),
         this.getValue(this.fastTextureUpload, true),
         this.getValue(this.fastGlyphLookup, true),
         this.getValue(this.cacheSkyColor, true)
      );
   }

   private boolean getValue(BooleanValue setting, boolean fallback) {
      return setting == null ? fallback : setting.getValue();
   }

   private double value(DoubleValue setting, double fallback) {
      return setting == null ? fallback : setting.getValue();
   }
}
