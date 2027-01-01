package net.augustus.modules.render;

import java.awt.Color;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.utils.render.ShaderRenderPass;
import net.augustus.events.listeners.RenderListener;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.settings.options.PotionHudEffectOption;
import net.augustus.settings.MultiOptionSetting;
import net.augustus.settings.SelectableOption;
import net.augustus.settings.ColorSetting;
import net.augustus.render.RenderUtil;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import org.lwjgl.opengl.GL11;

public class PotionHUD extends Module implements RenderListener {
   public final StringValue mode;
   public final DoubleValue xCoord;
   public final DoubleValue yCoord;
   public final DoubleValue scale;
   private final DoubleValue margin;
   private final ColorSetting backgroundColor;
   public final BooleanValue potionIcon;
   public final BooleanValue fontShadow;
   public final BooleanValue glideCompact;
   public final BlurShadowSettings blurShadowSettings;
   private final MultiOptionSetting potionsToDisplay;
   private final Map potionOptionMap;
   private final Int2IntOpenHashMap jelloRingMaxDuration = new Int2IntOpenHashMap();
   private final IntOpenHashSet activeJelloRingKeys = new IntOpenHashSet();

   public PotionHUD() {
       super("PotionHUD", "Tränke-ÜberlagerungsElemente", new Color(123, 252, 3), Categorys.RENDER);
      this.mode = new StringValue(this, "Mode", "Default", new String[]{"Default", "JelloBounce", "Glide"});
      this.xCoord = new DoubleValue(this, "X-Coord", 0.0, 0.0, 100.0, 2);
      this.yCoord = new DoubleValue(this, "Y-Coord", 0.0, 0.0, 100.0, 2);
      this.scale = new DoubleValue(this, "Scale", 2.0, 0.5, 4.0, 2);
      this.margin = (DoubleValue)new DoubleValue(this, "Margin", 1.0, 0.0, 10.0, 0).withVisibility(this::isDefaultMode);
      this.backgroundColor = (ColorSetting)new ColorSetting(this, "BackgroundColor", new Color(0, 0, 0, 150)).withVisibility(this::isDefaultMode);
      this.potionIcon = new BooleanValue(this, "PotionIcon", true);
      this.fontShadow = new BooleanValue(this, "FontShadow", true);
      this.glideCompact = (BooleanValue)new BooleanValue(this, "GlideCompact", false).withVisibility(this::isGlideMode);
      this.blurShadowSettings = new BlurShadowSettings(this).withCustomShadowColor(Color.black);
      this.potionOptionMap = new HashMap();
      this.jelloRingMaxDuration.defaultReturnValue(-1);
      List list = PotionHudEffectOption.createAllOptions();
      this.potionsToDisplay = new MultiOptionSetting(this, "PotionsToDisplay", (SelectableOption[])list.toArray(new PotionHudEffectOption[0]));

      for (PotionHudEffectOption potionHudEffectOption : (Iterable<PotionHudEffectOption>)(list)) {
         this.potionOptionMap.put(potionHudEffectOption.getPotion(), potionHudEffectOption);
      }
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
      this.jelloRingMaxDuration.clear();
      this.activeJelloRingKeys.clear();
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)32);
   }

   @Override
   public void onRender(float f, ScaledResolution sr) {
      if (this.isJelloBounceMode()) {
         this.renderJelloBounce(sr);
         return;
      }
      this.jelloRingMaxDuration.clear();
      this.activeJelloRingKeys.clear();
      if (this.isGlideMode()) {
         this.renderGlide(sr);
         return;
      }

      Collection activePotionEffects = mc.thePlayer.getActivePotionEffects();
      GL11.glPushMatrix();
      GL11.glScaled((double)(1.0F / (float)sr.getScaleFactor()), (double)(1.0F / (float)sr.getScaleFactor()), 1.0);
      GL11.glScaled(this.scale.getValue(), this.scale.getValue(), 1.0);
      ScaledResolution sr2 = new ScaledResolution(
         (double)mc.displayWidth * (1.0 / this.scale.getValue()), (double)mc.displayHeight * (1.0 / this.scale.getValue()), (int)this.scale.getValue()
      );
      if (!activePotionEffects.isEmpty()) {
         byte b = 32;
         int n = (int)((double)b + this.margin.getValue());
         int n2 = (int)((double)(sr2.getScaledWidth() - 142) * (this.xCoord.getValue() / 100.0));
         int n3 = (int)((double)(sr2.getScaledHeight() - (n * (activePotionEffects.size() - 1) + b)) * (this.yCoord.getValue() / 100.0));
         GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
         GlStateManager.disableLighting();
         GlStateManager.enableAlpha();
         int colorInt = this.backgroundColor.getColorInt((byte)0);
         int n4 = this.potionIcon.getValue() ? 23 : 0;
         int n5 = 119 + n4;

         for (PotionEffect potionEffect : (Iterable<PotionEffect>)(mc.thePlayer.getActivePotionEffects())) {
            Potion potion = Potion.potionTypes[potionEffect.getPotionID()];
            if (potion != null) {
               if (this.shouldShowPotion(potion)) {
                  int n6 = n3;
                  int n7 = n3;
                  BlurShadowManager.enableOneShotPass(this.blurShadowSettings.isBlurActive(), this.blurShadowSettings.isShadowActive());
                  BlurShadowManager.submitRenderTask(false, shaderRenderPass -> this.renderEntryBackgroundPass(n2, n6, n5, n7, b, colorInt, shaderRenderPass));
                  GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                  if (this.potionIcon.getValue() && potion.hasStatusIcon()) {
                     this.drawPotionIcon(potion, n2 + 6, n3 + 7);
                  }

                  String str = this.buildPotionName(potionEffect, potion, false);

                  mc.fontRendererObj.drawString(str, (float)(n2 + 5 + n4), (float)(n3 + 6), 16777215, this.fontShadow.getValue());
                  String durationString = Potion.getDurationString(potionEffect);
                  mc.fontRendererObj.drawString(durationString, (float)(n2 + 5 + n4), (float)(n3 + 6 + 10), 8355711, this.fontShadow.getValue());
                  n3 += n;
               }
            }
         }
      }

      GL11.glPopMatrix();
      RenderUtil.resetGlColorState();
   }

   private void renderJelloBounce(ScaledResolution sr) {
      if (mc.thePlayer == null || sr == null) {
         return;
      }
      double scaleValue = this.scale.getValue(true);
      if (scaleValue <= 0.0D) {
         return;
      }

      Collection<PotionEffect> activeEffects = mc.thePlayer.getActivePotionEffects();
      if (activeEffects.isEmpty()) {
         this.jelloRingMaxDuration.clear();
         this.activeJelloRingKeys.clear();
         return;
      }

      boolean showIcon = this.potionIcon.getValue();
      float nameFactor = Math.max(1.0F, (float)Math.round(14.0F / (float)Math.max(1, mc.fontRendererObj.FONT_HEIGHT)));
      float nameHeight = mc.fontRendererObj.FONT_HEIGHT * nameFactor;
      float visualTextHeight = Math.max(1, mc.fontRendererObj.FONT_HEIGHT - 1) * nameFactor;
      float rowHeight = Math.max(16.0F, nameHeight) + PADDING_Y * 2.0F;
      int visibleCount = 0;
      float maxNameWidth = 0.0F;
      for (PotionEffect effect : activeEffects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null || !this.shouldShowPotion(potion)) {
            continue;
         }
         visibleCount++;
         maxNameWidth = Math.max(
            maxNameWidth, mc.fontRendererObj.getStringWidth(this.buildPotionName(effect, potion, true)) * nameFactor
         );
      }
      if (visibleCount == 0) {
         this.jelloRingMaxDuration.clear();
         this.activeJelloRingKeys.clear();
         return;
      }

      float contentWidth = (showIcon ? JELLO_ICON_SIZE + ICON_GAP : 0.0F) + maxNameWidth + TEXT_GAP + RING_AREA_SIZE;
      float rowWidth = contentWidth + PADDING_X * 2.0F;
      float totalHeight = visibleCount * rowHeight;
      float designScale = (float)(scaleValue * 0.5D);
      float screenWidth = (float)mc.displayWidth / designScale;
      float screenHeight = (float)mc.displayHeight / designScale;
      final float startX = (screenWidth - rowWidth) * (float)(this.xCoord.getValue() / 100.0D);
      final float startY = (screenHeight - totalHeight) * (float)(this.yCoord.getValue() / 100.0D);
      final float finalRowWidth = rowWidth;
      final float finalTotalHeight = totalHeight;

      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / (float)sr.getScaleFactor(), 1.0F / (float)sr.getScaleFactor(), 1.0F);
      GlStateManager.scale((float)scaleValue, (float)scaleValue, 1.0F);
      GlStateManager.scale(0.5F, 0.5F, 1.0F);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.disableLighting();
      GlStateManager.enableAlpha();

      BlurShadowSettings settings = this.blurShadowSettings;
      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(false, pass -> this.renderJelloBackgroundPass(pass, settings, startX, startY, finalRowWidth, finalTotalHeight));

      this.drawJelloDurationRings(activeEffects, startX, startY, rowHeight, rowWidth);
      float textLeft = startX + PADDING_X + (showIcon ? JELLO_ICON_SIZE + ICON_GAP : 0.0F);
      if (showIcon) {
         GlStateManager.enableTexture2D();
         int index = 0;
         for (PotionEffect effect : activeEffects) {
            Potion potion = Potion.potionTypes[effect.getPotionID()];
            if (potion == null || !this.shouldShowPotion(potion)) {
               continue;
            }
            float iconTop = startY + index * rowHeight + (rowHeight - JELLO_ICON_SIZE) / 2.0F;
            index++;
            if (potion.hasStatusIcon()) {
               this.drawPotionIcon(potion, Math.round(startX + PADDING_X), Math.round(iconTop));
            }
         }
      }

      boolean shadow = this.fontShadow.getValue();
      GlStateManager.pushMatrix();
      GlStateManager.scale(nameFactor, nameFactor, 1.0F);
      int index = 0;
      for (PotionEffect effect : activeEffects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null || !this.shouldShowPotion(potion)) {
            continue;
         }
         float rowTop = startY + index * rowHeight;
         float nameY = (rowTop + (rowHeight - visualTextHeight) / 2.0F) / nameFactor;
         mc.fontRendererObj.drawString(
            this.buildPotionName(effect, potion, true), textLeft / nameFactor, nameY, 0xFFFFFFFF, shadow
         );
         index++;
      }
      GlStateManager.popMatrix();

      GlStateManager.popMatrix();
      RenderUtil.resetGlColorState();
   }

   private void drawJelloDurationRings(
      Collection<PotionEffect> activeEffects, float startX, float startY, float rowHeight, float rowWidth
   ) {
      this.activeJelloRingKeys.clear();
      float previousLineWidth = RenderUtil.beginArcBatch(JELLO_RING_WIDTH);
      GL11.glBegin(GL11.GL_LINES);
      int index = 0;
      for (PotionEffect effect : activeEffects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null || !this.shouldShowPotion(potion)) {
            continue;
         }

         int key = (effect.getPotionID() & 0xFFFF) << 16 | effect.getAmplifier() & 0xFFFF;
         this.activeJelloRingKeys.add(key);
         float ratio;
         if (effect.getDuration() < 0 || effect.getIsPotionDurationMax()) {
            ratio = 1.0F;
         } else {
            int currentDuration = effect.getDuration();
            int maximumDuration = this.jelloRingMaxDuration.get(key);
            if (maximumDuration <= 0 || currentDuration > maximumDuration) {
               maximumDuration = currentDuration;
               this.jelloRingMaxDuration.put(key, maximumDuration);
            }
            ratio = maximumDuration > 0 ? Math.min(1.0F, Math.max(0.0F, (float)currentDuration / (float)maximumDuration)) : 0.0F;
         }

         float centerX = startX + rowWidth - PADDING_X - RING_AREA_SIZE * 0.5F;
         float centerY = startY + index * rowHeight + rowHeight * 0.5F;
         RenderUtil.setGlColor(0x66FFFFFF);
         RenderUtil.appendArcLineSegments(centerX, centerY, JELLO_RING_RADIUS, -90.0F, 270.0F, 48);
         if (ratio > 0.0F) {
            RenderUtil.setGlColor(0xFFFFFFFF);
            int progressSegments = Math.max(1, (int)Math.ceil(48.0D * (double)ratio));
            RenderUtil.appendArcLineSegments(
               centerX, centerY, JELLO_RING_RADIUS, -90.0F, -90.0F + 360.0F * ratio, progressSegments
            );
         }
         index++;
      }
      GL11.glEnd();
      RenderUtil.endArcBatch(previousLineWidth);

      IntIterator iterator = this.jelloRingMaxDuration.keySet().iterator();
      while (iterator.hasNext()) {
         int key = iterator.nextInt();
         if (!this.activeJelloRingKeys.contains(key)) {
            iterator.remove();
         }
      }
   }

   private void drawPotionIcon(Potion potion, int x, int y) {
      mc.getTextureManager().bindTexture(GuiInventory.inventoryBackground);
      int statusIconIndex = potion.getStatusIconIndex();
      mc.ingameGUI.drawTexturedModalRect(x, y, statusIconIndex % 8 * 18, 198 + statusIconIndex / 8 * 18, 18, 18);
   }

   private String buildPotionName(PotionEffect effect, Potion potion, boolean alwaysShowAmplifier) {
      String name = I18n.format(potion.getName(), new Object[0]);
      if (alwaysShowAmplifier) {
         return name + " \u00a77" + (effect.getAmplifier() + 1);
      }
      if (effect.getAmplifier() == 1) {
         return name + " " + I18n.format("enchantment.level.2", new Object[0]);
      }
      if (effect.getAmplifier() == 2) {
         return name + " " + I18n.format("enchantment.level.3", new Object[0]);
      }
      if (effect.getAmplifier() == 3) {
         return name + " " + I18n.format("enchantment.level.4", new Object[0]);
      }
      return name;
   }

   private void renderJelloBackgroundPass(
      ShaderRenderPass pass, BlurShadowSettings settings, float x, float y, float width, float height
   ) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int color = maskPass
         ? settings.resolvePassColor(pass, Color.black.getRGB())
         : settings.resolvePassColor(ShaderRenderPass.NONE, 0x73000000);
      RenderUtil.drawRoundedRect(x, y, x + width, y + height, GROUP_RADIUS, 1, color);
   }

   private void renderGlide(ScaledResolution sr) {
      if (mc.thePlayer == null || sr == null) {
         return;
      }
      double scaleValue = this.scale.getValue(true);
      if (scaleValue <= 0.0D) {
         return;
      }

      Collection<PotionEffect> activeEffects = mc.thePlayer.getActivePotionEffects();
      if (activeEffects.isEmpty()) {
         return;
      }

      boolean compact = this.glideCompact.getValue();
      int rowHeight = compact ? 16 : 23;
      int visibleCount = 0;
      float maxTextWidth = 0.0F;
      for (PotionEffect effect : activeEffects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null || !this.shouldShowPotion(potion)) {
            continue;
         }
         visibleCount++;
         String name = this.buildPotionName(effect, potion, false);
         String duration = Potion.getDurationString(effect);
         float width;
         if (compact) {
            width = (float)mc.fontRendererObj.getStringWidth(name + " | " + duration);
         } else {
            width = (float)Math.max(mc.fontRendererObj.getStringWidth(name), mc.fontRendererObj.getStringWidth(duration));
         }
         maxTextWidth = Math.max(maxTextWidth, width);
      }
      if (visibleCount == 0) {
         return;
      }

      float cardWidth = maxTextWidth + 29.0F;
      float cardHeight = rowHeight * visibleCount + 2.0F;
      float designScale = (float)(scaleValue * 0.5D);
      float screenWidth = (float)mc.displayWidth / designScale;
      float screenHeight = (float)mc.displayHeight / designScale;
      final float startX = (screenWidth - cardWidth) * (float)(this.xCoord.getValue() / 100.0D);
      final float startY = (screenHeight - cardHeight) * (float)(this.yCoord.getValue() / 100.0D);
      final float finalCardWidth = cardWidth;
      final float finalCardHeight = cardHeight;

      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / (float)sr.getScaleFactor(), 1.0F / (float)sr.getScaleFactor(), 1.0F);
      GlStateManager.scale((float)scaleValue, (float)scaleValue, 1.0F);
      GlStateManager.scale(0.5F, 0.5F, 1.0F);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.disableLighting();
      GlStateManager.enableAlpha();

      BlurShadowSettings settings = this.blurShadowSettings;
      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(
         false, pass -> this.renderGlideBackgroundPass(pass, settings, startX, startY, finalCardWidth, finalCardHeight)
      );

      int index = 0;
      for (PotionEffect effect : activeEffects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null || !this.shouldShowPotion(potion)) {
            continue;
         }
         float rowTop = startY + index * rowHeight;
         if (this.potionIcon.getValue() && potion.hasStatusIcon()) {
            if (compact) {
               this.drawPotionIconScaled(potion, startX + 3.5F, rowTop + 2.5F, 18.0F * 0.72F);
            } else {
               this.drawPotionIcon(potion, Math.round(startX + 4.0F), Math.round(rowTop + 4.0F));
            }
         }
         String name = this.buildPotionName(effect, potion, false);
         String duration = Potion.getDurationString(effect);
         if (compact) {
            mc.fontRendererObj.drawString(name + " | " + duration, startX + 20.0F, rowTop + 5.5F, 0xFFFFFFFF, this.fontShadow.getValue());
         } else {
            mc.fontRendererObj.drawString(name, startX + 25.0F, rowTop + 4.0F, 0xFFFFFFFF, this.fontShadow.getValue());
            mc.fontRendererObj.drawString(duration, startX + 25.0F, rowTop + 15.0F, 0xFFFFFFFF, this.fontShadow.getValue());
         }
         index++;
      }

      GlStateManager.popMatrix();
      RenderUtil.resetGlColorState();
   }

   private void drawPotionIconScaled(Potion potion, float x, float y, float size) {
      GlStateManager.enableTexture2D();
      mc.getTextureManager().bindTexture(GuiInventory.inventoryBackground);
      int statusIconIndex = potion.getStatusIconIndex();
      Gui.drawScaledCustomSizeModalRect(
         Math.round(x), Math.round(y), (float)(statusIconIndex % 8 * 18), (float)(198 + statusIconIndex / 8 * 18), 18, 18,
         Math.round(size), Math.round(size), 256.0F, 256.0F
      );
   }

   private void renderGlideBackgroundPass(
      ShaderRenderPass pass, BlurShadowSettings settings, float x, float y, float width, float height
   ) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int color = maskPass
         ? settings.resolvePassColor(pass, Color.black.getRGB())
         : settings.resolvePassColor(ShaderRenderPass.NONE, GLIDE_CARD_COLOR);
      RenderUtil.drawRoundedRect(x, y, x + width, y + height, GLIDE_CARD_RADIUS, 1, color);
   }

   public boolean isJelloBounceMode() {
      return this.mode.getSelectedValue().equals("JelloBounce");
   }

   public boolean isGlideMode() {
      return this.mode.getSelectedValue().equals("Glide");
   }

   private boolean isDefaultMode() {
      return this.mode.getSelectedValue().equals("Default");
   }

   public boolean shouldShowPotion(Potion potion) {
      PotionHudEffectOption option = (PotionHudEffectOption)this.potionOptionMap.get(potion);
      return option == null || option.isSelected();
   }

   private void renderEntryBackgroundPass(int n, int n2, int n3, int n4, int n5, int n6, ShaderRenderPass shaderRenderPass) {
      RenderUtil.drawRect3(n, n2, n + n3, n4 + n5, this.blurShadowSettings.resolvePassColor(shaderRenderPass, ColorUtil.resolvePassColor(shaderRenderPass, n6)));
   }

   private static final float PADDING_X = 8.0F;
   private static final float PADDING_Y = 5.0F;
   private static final float ICON_SIZE = 16.0F;
   private static final float JELLO_ICON_SIZE = 18.0F;
   private static final float ICON_GAP = 8.0F;
   private static final float TEXT_GAP = 10.0F;
   private static final float GROUP_RADIUS = 12.0F;
   private static final float RING_AREA_SIZE = 24.0F;
   private static final float JELLO_RING_RADIUS = 9.5F;
   private static final float JELLO_RING_WIDTH = 3.0F;
   private static final float GLIDE_CARD_RADIUS = 6.0F;
   private static final int GLIDE_CARD_COLOR = 0x66000000;

}
