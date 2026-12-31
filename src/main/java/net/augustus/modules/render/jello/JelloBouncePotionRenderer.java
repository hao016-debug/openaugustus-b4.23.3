package net.augustus.modules.render.jello;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.augustus.font.DynamicFontUtil;
import net.augustus.modules.render.PotionHUD;
import net.augustus.render.JelloBounceFont;
import net.augustus.render.JelloBounceText;
import net.augustus.render.RenderUtil;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.utils.interfaces.MC;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ShaderRenderPass;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

/**
 * JelloBounce Effects style ported from CCBlueX/LiquidBounce-Theme-JelloBounce.
 * Rendering follows the original PotionHUD path as closely as possible: two
 * text draws per effect (name+amplifier and duration), one blended background
 * task, and direct DynamicFontUtil/FontRenderer calls without per-string wrapper
 * overhead. Layout metrics are cached and rebuilt only when displayed strings,
 * the selected font or icon mode changes.
 */
public final class JelloBouncePotionRenderer implements MC {
   private static final float PADDING_X = 8.0F;
   private static final float PADDING_Y = 5.0F;
   private static final float ICON_SIZE = 16.0F;
   private static final float ICON_GAP = 8.0F;
   private static final float TEXT_GAP = 10.0F;
   private static final float GROUP_RADIUS = 12.0F;
   private static final int CARD_COLOR = 0x73000000;

   private final List<PotionRow> rows = new ArrayList<PotionRow>();
   private String layoutKey = "";
   private float rowHeight;
   private float rowWidth;

   public void render(PotionHUD module, List<PotionEffect> effects, ScaledResolution sr) {
      if (effects == null || effects.isEmpty() || sr == null) {
         return;
      }

      String fontName = module.font.getSelectedValue();
      boolean showIcon = module.potionIcon.getValue();
      StringBuilder keyBuilder = new StringBuilder(fontName).append('|').append(showIcon);
      for (PotionEffect effect : effects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null) {
            continue;
         }
         keyBuilder.append(';').append(effect.getPotionID()).append(':').append(effect.getAmplifier()).append(':')
            .append(I18n.format(potion.getName(), new Object[0])).append(':').append(formatTime(effect.getDuration()));
      }

      String key = keyBuilder.toString();
      if (!key.equals(this.layoutKey)) {
         this.rebuildLayout(effects, fontName, showIcon, key);
      }
      if (this.rows.isEmpty()) {
         return;
      }

      double scaleValue = module.scale.getValue(true);
      if (scaleValue <= 0.0D) {
         return;
      }

      float designScale = (float)(scaleValue * 0.5D);
      float screenWidth = (float)mc.displayWidth / designScale;
      float screenHeight = (float)mc.displayHeight / designScale;
      float totalHeight = this.rows.size() * this.rowHeight;
      float startX = (screenWidth - this.rowWidth) * (float)(module.xCoord.getValue() / 100.0D);
      float startY = (screenHeight - totalHeight) * (float)(module.yCoord.getValue() / 100.0D);
      final float finalStartX = startX;
      final float finalStartY = startY;
      final float finalRowWidth = this.rowWidth;
      final float finalTotalHeight = totalHeight;

      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / (float)sr.getScaleFactor(), 1.0F / (float)sr.getScaleFactor(), 1.0F);
      GlStateManager.scale((float)scaleValue, (float)scaleValue, 1.0F);
      GlStateManager.scale(0.5F, 0.5F, 1.0F);

      BlurShadowSettings settings = module.blurShadowSettings;
      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(false, pass -> this.renderBackgroundPass(pass, settings, finalStartX, finalStartY, finalRowWidth, finalTotalHeight));

      boolean shadow = module.fontShadow.getValue();
      float textLeft = startX + PADDING_X + (showIcon ? ICON_SIZE + ICON_GAP : 0.0F);
      DynamicFontUtil selectedFont = JelloBounceFont.getDynamicFont(fontName);
      boolean vanillaFont = selectedFont == null || JelloBounceFont.MINECRAFT.equals(fontName);

      JelloBounceText.beginBatch();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

      if (showIcon) {
         GlStateManager.enableTexture2D();
         mc.getTextureManager().bindTexture(GuiInventory.inventoryBackground);
         for (int i = 0; i < this.rows.size(); i++) {
            PotionRow row = this.rows.get(i);
            if (row.potion.hasStatusIcon()) {
               float iconTop = startY + i * this.rowHeight + (this.rowHeight - ICON_SIZE) / 2.0F;
               float u = (float)(row.potion.getStatusIconIndex() % 8 * 18);
               float v = (float)(198 + row.potion.getStatusIconIndex() / 8 * 18);
               Gui.drawScaledCustomSizeModalRect(Math.round(startX + PADDING_X), Math.round(iconTop), u, v, 18, 18, (int)ICON_SIZE, (int)ICON_SIZE, 256.0F, 256.0F);
            }
         }
      }

      if (vanillaFont) {
         this.drawVanillaPass(startX, startY, textLeft, 14.0F, false, shadow);
         this.drawVanillaPass(startX, startY, textLeft, 12.0F, true, shadow);
      } else {
         selectedFont.setFontSize(28);
         for (int i = 0; i < this.rows.size(); i++) {
            PotionRow row = this.rows.get(i);
            float nameY = startY + i * this.rowHeight + (this.rowHeight - row.nameHeight) / 2.0F;
            if (row.customNameOk) {
               selectedFont.drawString(row.combinedPlain, textLeft, nameY, 0xFFFFFFFF, shadow);
            } else {
               JelloBounceText.draw(row.combinedName, textLeft, nameY, fontName, 14.0F, 0xFFFFFFFF, shadow);
            }
         }

         selectedFont.setFontSize(24);
         for (int i = 0; i < this.rows.size(); i++) {
            PotionRow row = this.rows.get(i);
            float durationX = startX + this.rowWidth - PADDING_X - row.durationWidth;
            float durationY = startY + i * this.rowHeight + (this.rowHeight - row.durationHeight) / 2.0F;
            if (row.customDurationOk) {
               selectedFont.drawString(row.duration, durationX, durationY, 0xFFFFFFFF, shadow);
            } else {
               JelloBounceText.draw(row.duration, durationX, durationY, fontName, 12.0F, 0xFFFFFFFF, shadow);
            }
         }
      }

      JelloBounceText.endBatch();
      GlStateManager.popMatrix();
      RenderUtil.resetGlColorState();
   }

   private void drawVanillaPass(float startX, float startY, float textLeft, float fontSize, boolean durationPass, boolean shadow) {
      float factor = Math.round(fontSize) / (float)Math.max(1, mc.fontRendererObj.FONT_HEIGHT);
      GlStateManager.pushMatrix();
      GlStateManager.scale(factor, factor, 1.0F);
      for (int i = 0; i < this.rows.size(); i++) {
         PotionRow row = this.rows.get(i);
         float rowTop = startY + i * this.rowHeight;
         if (durationPass) {
            float durationX = (startX + this.rowWidth - PADDING_X - row.durationWidth) / factor;
            float durationY = (rowTop + (this.rowHeight - row.durationHeight) / 2.0F) / factor;
            mc.fontRendererObj.drawString(row.duration, durationX, durationY, 0xFFFFFFFF, shadow);
         } else {
            float nameY = (rowTop + (this.rowHeight - row.nameHeight) / 2.0F) / factor;
            mc.fontRendererObj.drawString(row.combinedName, textLeft / factor, nameY, 0xFFFFFFFF, shadow);
         }
      }
      GlStateManager.popMatrix();
   }

   private void rebuildLayout(List<PotionEffect> effects, String fontName, boolean showIcon, String key) {
      this.layoutKey = key;
      this.rows.clear();
      DynamicFontUtil selectedFont = JelloBounceFont.getDynamicFont(fontName);
      float nameHeight = JelloBounceText.height("Ag", fontName, 14.0F);
      this.rowHeight = Math.max(ICON_SIZE, nameHeight) + PADDING_Y * 2.0F;
      this.rowWidth = 0.0F;

      for (PotionEffect effect : effects) {
         Potion potion = Potion.potionTypes[effect.getPotionID()];
         if (potion == null) {
            continue;
         }

         PotionRow row = new PotionRow();
         row.potion = potion;
         row.name = I18n.format(potion.getName(), new Object[0]);
         row.amplifier = String.valueOf(effect.getAmplifier() + 1);
         row.combinedName = row.name + " \u00a77" + row.amplifier;
         row.combinedPlain = row.name + " " + row.amplifier;
         row.duration = formatTime(effect.getDuration());
         row.combinedWidth = JelloBounceText.width(row.combinedName, fontName, 14.0F);
         row.durationWidth = JelloBounceText.width(row.duration, fontName, 12.0F);
         row.nameHeight = JelloBounceText.height(row.combinedName, fontName, 14.0F);
         row.durationHeight = JelloBounceText.height(row.duration, fontName, 12.0F);
         row.customNameOk = selectedFont != null && selectedFont.awtFont != null && selectedFont.awtFont.canDisplayUpTo(row.combinedPlain) == -1;
         row.customDurationOk = selectedFont != null && selectedFont.awtFont != null && selectedFont.awtFont.canDisplayUpTo(row.duration) == -1;
         float contentWidth = (showIcon ? ICON_SIZE + ICON_GAP : 0.0F) + row.combinedWidth + TEXT_GAP + row.durationWidth;
         this.rowWidth = Math.max(this.rowWidth, contentWidth + PADDING_X * 2.0F);
         this.rows.add(row);
      }
   }

   private void renderBackgroundPass(
      ShaderRenderPass pass, BlurShadowSettings settings, float x, float y, float width, float height
   ) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int color = maskPass ? settings.resolvePassColor(pass, Color.black.getRGB()) : settings.resolvePassColor(ShaderRenderPass.NONE, CARD_COLOR);
      RenderUtil.drawRoundedRect(x, y, x + width, y + height, GROUP_RADIUS, 1, color);
   }

   private static String formatTime(int durationTicks) {
      if (durationTicks == -1) {
         return "*:*";
      }

      int totalSeconds = durationTicks / 20;
      int minutes = totalSeconds / 60;
      int seconds = totalSeconds % 60;
      return String.format("%d:%02d", minutes, seconds);
   }

   private static final class PotionRow {
      Potion potion;
      String name;
      String amplifier;
      String combinedName;
      String combinedPlain;
      String duration;
      float combinedWidth;
      float durationWidth;
      float nameHeight;
      float durationHeight;
      boolean customNameOk;
      boolean customDurationOk;
   }
}
