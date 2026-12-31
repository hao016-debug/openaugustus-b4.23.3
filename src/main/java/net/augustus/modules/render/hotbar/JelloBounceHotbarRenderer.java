package net.augustus.modules.render.hotbar;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import net.augustus.modules.render.Hotbar;
import net.augustus.render.JelloBounceFont;
import net.augustus.render.JelloBounceText;
import net.augustus.render.RenderUtil;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.utils.interfaces.MC;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ShaderRenderPass;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * Native OpenAugustus renderer for the JelloBounce hotbar visual style.
 *
 * <p>Visual design and the bundled icon resources originate from
 * https://github.com/CCBlueX/LiquidBounce-Theme-JelloBounce (commit ceb352b5),
 * authored by Izuna and based on the original LiquidBounce theme by larryngton
 * and CCBlueX. The original Svelte/CSS implementation is intentionally not
 * embedded here; this class recreates the layout using OpenAugustus' existing
 * rounded-rectangle, blur and shadow pipelines.</p>
 */
public final class JelloBounceHotbarRenderer implements MC {
   private static final float HOTBAR_WIDTH = 405.0F;
   private static final float HOTBAR_HEIGHT = 45.0F;
   private static final float SLOT_SIZE = 45.0F;
   private static final float BOTTOM_MARGIN = 15.0F;
   private static final float STATUS_HEIGHT = 20.0F;
   private static final float STATUS_GAP = 5.0F;
   private static final float STATUS_COLUMN_GAP = 25.0F;
   private static final float STATUS_CARD_WIDTH = (HOTBAR_WIDTH - STATUS_COLUMN_GAP) / 2.0F;
   private static final float STATUS_MARGIN_BOTTOM = 5.0F;
   private static final float ITEM_NAME_MARGIN_BOTTOM = 15.0F;
   private static final float OVERLAY_MARGIN_BOTTOM = 22.0F;
   private static final float TEXT_SCALE = 1.1F;
   private static final float FADE_MS = 200.0F;
   private static final float ITEM_NAME_SHOW_MS = 2000.0F;
   private static final float OVERLAY_SHOW_MS = 3000.0F;
   private static final float SLIDER_TRANSITION_MS = 150.0F;
   private static final float BAR_TRANSITION_MS = 200.0F;
   private static final float APPEARANCE_MS = 700.0F;
   private static final float APPEARANCE_OFFSET = 50.0F;
   private static final int MAX_AIR = 300;
   private static final int MAX_CARDS = 8;
   private static final int HOTBAR_BACKGROUND = 0x73000000;
   private static final ResourceLocation ICON_SHIELD = new ResourceLocation("augustus", "hud/jello/icon-shield.png");
   private static final ResourceLocation ICON_HEART = new ResourceLocation("augustus", "hud/jello/icon-heart.png");
   private static final ResourceLocation ICON_HEART2 = new ResourceLocation("augustus", "hud/jello/icon-heart2.png");
   private static final ResourceLocation ICON_FOOD = new ResourceLocation("augustus", "hud/jello/icon-food.png");

   private final StatusCard[] cards = new StatusCard[MAX_CARDS];
   private final List<String> overlayLines = new ArrayList<String>();
   private final BarAnimation armorBar = new BarAnimation();
   private final BarAnimation airBar = new BarAnimation();
   private final BarAnimation absorptionBar = new BarAnimation();
   private final BarAnimation healthBar = new BarAnimation();
   private final BarAnimation foodBar = new BarAnimation();
   private final BarAnimation experienceBar = new BarAnimation();
   private int cardCount;
   private EntityPlayer trackedPlayer;
   private long appearanceStartNanos;
   private int lastTrackedSlot = -1;
   private String itemNameText = "";
   private long itemNameStartNanos;
   private String overlayText = "";
   private long overlayStartNanos;
   private float maxAbsorption;
   private float sliderFrom;
   private float sliderTo;
   private float sliderCurrent;
   private long sliderStartNanos;
   private boolean sliderInitialized;
   private String currentFont = JelloBounceFont.MINECRAFT;
   private boolean currentFontShadow = true;

   public JelloBounceHotbarRenderer() {
      for (int i = 0; i < this.cards.length; i++) {
         this.cards[i] = new StatusCard();
      }
   }

   public void reset() {
      this.trackedPlayer = null;
      this.appearanceStartNanos = 0L;
      this.lastTrackedSlot = -1;
      this.itemNameText = "";
      this.itemNameStartNanos = 0L;
      this.overlayText = "";
      this.overlayStartNanos = 0L;
      this.maxAbsorption = 0.0F;
      this.sliderInitialized = false;
      this.sliderCurrent = 0.0F;
      this.sliderFrom = 0.0F;
      this.sliderTo = 0.0F;
      this.cardCount = 0;
      this.overlayLines.clear();
      this.resetBars();
   }

   public void onOverlayMessage(String message, boolean playing) {
      if (message == null || message.isEmpty()) {
         return;
      }

      this.overlayText = message;
      this.overlayStartNanos = System.nanoTime();
   }

   public void render(Hotbar hotbar, float partialTicks, ScaledResolution sr) {
      if (mc.thePlayer == null || mc.theWorld == null || mc.playerController == null || sr == null) {
         return;
      }

      if (mc.playerController.isSpectator()) {
         return;
      }

      long now = System.nanoTime();
      this.currentFont = hotbar.font.getSelectedValue();
      this.currentFontShadow = hotbar.fontShadow.getValue();
      if (this.trackedPlayer != mc.thePlayer) {
         this.resetForPlayer();
         this.trackedPlayer = mc.thePlayer;
         this.appearanceStartNanos = now;
      }

      double hotbarScale = hotbar.hotbarScale.getValue(true);
      if (hotbarScale <= 0.0D) {
         return;
      }

      float designScale = (float)(hotbarScale * 0.5D);
      float screenWidth = (float)mc.displayWidth / designScale;
      float screenHeight = (float)mc.displayHeight / designScale;
      float appearanceOffset = this.updateAppearanceOffset(now);
      float bottomY = screenHeight - BOTTOM_MARGIN + appearanceOffset;
      float hotbarLeft = screenWidth / 2.0F - HOTBAR_WIDTH / 2.0F;
      float hotbarTop = bottomY - HOTBAR_HEIGHT;

      this.updatePlayerState(now);
      boolean creative = mc.playerController.isInCreativeMode();
      boolean showArmor = mc.thePlayer.getTotalArmorValue() > 0;
      boolean showAir = mc.thePlayer.getAir() < MAX_AIR;
      float absorption = mc.thePlayer.getAbsorptionAmount();
      this.updateMaxAbsorption(absorption);
      boolean showAbsorption = !creative && absorption > 0.0F;
      boolean showVitals = !creative;
      boolean showExperience = hotbar.experienceBar.getValue() && mc.thePlayer.experienceLevel > 0;

      this.updateBars(now, absorption, showArmor, showAir, showAbsorption, showVitals, showExperience);
      int rowCount = (showArmor || showAir ? 1 : 0)
         + (showAbsorption ? 1 : 0)
         + (showVitals ? 1 : 0)
         + (showExperience ? 1 : 0);
      float statusBlockBottom = hotbarTop - STATUS_MARGIN_BOTTOM;
      float statusHeight = rowCount * STATUS_HEIGHT + Math.max(0, rowCount - 1) * STATUS_GAP;
      float statusTop = rowCount > 0 ? statusBlockBottom - statusHeight : statusBlockBottom;
      this.buildCards(hotbar, hotbarLeft, statusTop, showArmor, showAir, showAbsorption, showVitals, showExperience);

      float itemNameAlpha = alphaFor(this.itemNameStartNanos, now, ITEM_NAME_SHOW_MS, FADE_MS);
      float overlayAlpha = alphaFor(this.overlayStartNanos, now, OVERLAY_SHOW_MS, FADE_MS);
      this.overlayLines.clear();
      if (overlayAlpha > 0.0F) {
         this.wrapText(this.overlayText, HOTBAR_WIDTH, TEXT_SCALE, this.overlayLines);
      }

      float itemNameHeight = itemNameAlpha > 0.0F ? this.measureTextHeight(this.itemNameText, TEXT_SCALE) : 0.0F;
      float lineHeight = !this.overlayLines.isEmpty() ? this.measureTextHeight(this.overlayLines.get(0), TEXT_SCALE) : 0.0F;
      float flowTop = statusTop;
      float itemNameTop = 0.0F;
      if (itemNameAlpha > 0.0F) {
         itemNameTop = flowTop - ITEM_NAME_MARGIN_BOTTOM - itemNameHeight;
         flowTop = itemNameTop;
      }

      float overlayTop = 0.0F;
      if (!this.overlayLines.isEmpty()) {
         overlayTop = flowTop - OVERLAY_MARGIN_BOTTOM - lineHeight * this.overlayLines.size();
      }

      float finalSliderX = this.updateSlider(now, (float)hotbar.sliderSpeed.getValue());
      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / (float)sr.getScaleFactor(), 1.0F / (float)sr.getScaleFactor(), 1.0F);
      GlStateManager.scale(hotbarScale, hotbarScale, 1.0D);
      GlStateManager.scale(0.5D, 0.5D, 1.0D);

      final float finalHotbarLeft = hotbarLeft;
      final float finalHotbarTop = hotbarTop;
      final float finalSlider = finalSliderX;
      final int sliderColor = hotbar.sliderColor.getColorInt((byte)0);
      BlurShadowSettings blurShadowSettings = hotbar.blurShadowSettings;
      BlurShadowManager.enableOneShotPass(blurShadowSettings.isBlurActive(), blurShadowSettings.isShadowActive());
      BlurShadowManager.submitRenderTask(false, pass -> this.renderBackgroundPass(pass, blurShadowSettings, finalHotbarLeft, finalHotbarTop, finalSlider, sliderColor));

      EntityPlayer player = mc.thePlayer;
      this.renderItems(player, partialTicks, hotbarLeft, hotbarTop);
      this.renderStatusDetails();

      if (!this.overlayLines.isEmpty() || itemNameAlpha > 0.0F) {
         JelloBounceText.beginBatch();
         if (!this.overlayLines.isEmpty()) {
            for (int i = 0; i < this.overlayLines.size(); i++) {
               String line = this.overlayLines.get(i);
               float x = screenWidth / 2.0F - this.measureTextWidth(line, TEXT_SCALE) / 2.0F;
               this.drawTextLine(line, x, overlayTop + i * lineHeight, TEXT_SCALE, (int)(overlayAlpha * 255.0F));
            }
         }

         if (itemNameAlpha > 0.0F) {
            float x = screenWidth / 2.0F - this.measureTextWidth(this.itemNameText, TEXT_SCALE) / 2.0F;
            this.drawTextLine(this.itemNameText, x, itemNameTop, TEXT_SCALE, (int)(itemNameAlpha * 255.0F));
         }
         JelloBounceText.endBatch();
      }

      GlStateManager.popMatrix();
      RenderUtil.resetGlColorState();
   }

   private void renderBackgroundPass(
      ShaderRenderPass pass, BlurShadowSettings settings, float hotbarLeft, float hotbarTop, float sliderX, int sliderColor
   ) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int maskColor = maskPass ? settings.resolvePassColor(pass, Color.black.getRGB()) : 0;
      if (maskPass) {
         RenderUtil.drawRoundedRect(hotbarLeft, hotbarTop, hotbarLeft + HOTBAR_WIDTH, hotbarTop + HOTBAR_HEIGHT, 12.0F, 1, maskColor);
         for (int i = 0; i < this.cardCount; i++) {
            StatusCard card = this.cards[i];
            RenderUtil.drawRoundedRect(card.left, card.top, card.left + card.width, card.top + STATUS_HEIGHT, 12.0F, 1, maskColor);
         }
         return;
      }

      int background = settings.resolvePassColor(ShaderRenderPass.NONE, HOTBAR_BACKGROUND);
      RenderUtil.drawRoundedRect(hotbarLeft, hotbarTop, hotbarLeft + HOTBAR_WIDTH, hotbarTop + HOTBAR_HEIGHT, 12.0F, 1, background);
      for (int i = 0; i < this.cardCount; i++) {
         StatusCard card = this.cards[i];
         RenderUtil.drawRoundedRect(card.left, card.top, card.left + card.width, card.top + STATUS_HEIGHT, 12.0F, 1, background);
         if (card.fillWidth > 0.01F) {
            RenderUtil.drawRoundedRect(card.left, card.top, card.left + card.fillWidth, card.top + STATUS_HEIGHT, 12.0F, 1, card.color);
         }
      }

      float sliderLeft = hotbarLeft + sliderX + 2.25F;
      float sliderTop = hotbarTop + 2.25F;
      RenderUtil.drawRoundedRect(sliderLeft, sliderTop, sliderLeft + 40.5F, sliderTop + 40.5F, 10.8F, 1, sliderColor);
   }

   private void renderItems(EntityPlayer player, float partialTicks, float hotbarLeft, float hotbarTop) {
      GlStateManager.enableRescaleNormal();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      RenderHelper.enableGUIStandardItemLighting();

      for (int i = 0; i < 9; i++) {
         float slotLeft = hotbarLeft + i * SLOT_SIZE;
         float itemLeft = slotLeft + 6.5F;
         float itemTop = hotbarTop + 6.5F;
         GlStateManager.pushMatrix();
         GlStateManager.translate(itemLeft, itemTop, 0.0F);
         GlStateManager.scale(2.0F, 2.0F, 1.0F);
         mc.ingameGUI.renderHotbarItem(i, 0, 0, partialTicks, player);
         GlStateManager.popMatrix();
      }

      RenderHelper.disableStandardItemLighting();
      GlStateManager.disableRescaleNormal();
      GlStateManager.disableBlend();
      GlStateManager.blendFunc(770, 771);
   }

   private void renderStatusDetails() {
      JelloBounceText.beginBatch();
      for (int i = 0; i < this.cardCount; i++) {
         StatusCard card = this.cards[i];
         if (card.icon != null) {
            float iconLeft = card.iconRight ? card.left + card.width - 5.0F - 10.0F : card.left + 5.0F;
            this.drawIcon(card.icon, iconLeft, card.top + 5.0F, 10);
         }

         if (card.label != null) {
            float width = this.measureTextWidth(card.label, TEXT_SCALE);
            float height = this.measureTextHeight(card.label, TEXT_SCALE);
            float labelLeft = card.labelOnLeft ? card.left + 5.0F : card.left + card.width - 5.0F - width;
            this.drawTextLine(card.label, labelLeft, card.top + (STATUS_HEIGHT - height) / 2.0F, TEXT_SCALE, 255);
         }
      }
      JelloBounceText.endBatch();
   }

   private void updatePlayerState(long now) {
      int selectedSlot = mc.thePlayer.inventory.currentItem;
      if (selectedSlot < 0 || selectedSlot > 8) {
         selectedSlot = 0;
      }

      if (this.lastTrackedSlot == -1) {
         this.lastTrackedSlot = selectedSlot;
      } else if (this.lastTrackedSlot != selectedSlot) {
         this.lastTrackedSlot = selectedSlot;
         ItemStack stack = mc.thePlayer.inventory.getCurrentItem();
         if (stack != null) {
            this.itemNameText = stack.getDisplayName();
            this.itemNameStartNanos = now;
         }
      }
   }

   private void updateMaxAbsorption(float absorption) {
      if (absorption <= 0.0F) {
         this.maxAbsorption = 0.0F;
      }
      if (absorption > this.maxAbsorption) {
         this.maxAbsorption = absorption;
      }
   }

   private void updateBars(
      long now,
      float absorption,
      boolean showArmor,
      boolean showAir,
      boolean showAbsorption,
      boolean showVitals,
      boolean showExperience
   ) {
      if (showArmor) {
         this.armorBar.update(clamp01(mc.thePlayer.getTotalArmorValue() / 20.0F) * STATUS_CARD_WIDTH, now, BAR_TRANSITION_MS);
      } else {
         this.armorBar.reset();
      }

      if (showAir) {
         this.airBar.update(clamp01(mc.thePlayer.getAir() / (float)MAX_AIR) * STATUS_CARD_WIDTH, now, BAR_TRANSITION_MS);
      } else {
         this.airBar.reset();
      }

      if (showAbsorption) {
         float ratio = this.maxAbsorption > 0.0F ? absorption / this.maxAbsorption : 0.0F;
         this.absorptionBar.update(clamp01(ratio) * STATUS_CARD_WIDTH, now, BAR_TRANSITION_MS);
      } else {
         this.absorptionBar.reset();
      }

      if (showVitals) {
         float maxHealth = Math.max(1.0F, mc.thePlayer.getMaxHealth());
         this.healthBar.update(clamp01(mc.thePlayer.getCurrentHealth() / maxHealth) * STATUS_CARD_WIDTH, now, BAR_TRANSITION_MS);
         this.foodBar.update(clamp01(mc.thePlayer.getFoodStats().getFoodLevel() / 20.0F) * STATUS_CARD_WIDTH, now, BAR_TRANSITION_MS);
      } else {
         this.healthBar.reset();
         this.foodBar.reset();
      }

      if (showExperience) {
         this.experienceBar.update(clamp01(mc.thePlayer.experience) * HOTBAR_WIDTH, now, BAR_TRANSITION_MS);
      } else {
         this.experienceBar.reset();
      }
   }

   private void buildCards(
      Hotbar hotbar, float hotbarLeft, float statusTop, boolean showArmor, boolean showAir, boolean showAbsorption, boolean showVitals, boolean showExperience
   ) {
      this.cardCount = 0;
      float cursor = statusTop;
      if (showArmor || showAir) {
         if (showArmor) {
            this.addCard(hotbarLeft, cursor, STATUS_CARD_WIDTH, hotbar.armorColor.getColorInt((byte)0), this.armorBar.current, ICON_SHIELD, false, null, false);
         }
         if (showAir) {
            this.addCard(hotbarLeft + STATUS_CARD_WIDTH + STATUS_COLUMN_GAP, cursor, STATUS_CARD_WIDTH, hotbar.airColor.getColorInt((byte)0), this.airBar.current, null, true, null, false);
         }
         cursor += STATUS_HEIGHT + STATUS_GAP;
      }

      if (showAbsorption) {
         this.addCard(hotbarLeft, cursor, STATUS_CARD_WIDTH, hotbar.absorptionColor.getColorInt((byte)0), this.absorptionBar.current, ICON_HEART2, false, null, false);
         cursor += STATUS_HEIGHT + STATUS_GAP;
      }

      if (showVitals) {
         this.addCard(hotbarLeft, cursor, STATUS_CARD_WIDTH, hotbar.healthColor.getColorInt((byte)0), this.healthBar.current, ICON_HEART, false, null, false);
         this.addCard(hotbarLeft + STATUS_CARD_WIDTH + STATUS_COLUMN_GAP, cursor, STATUS_CARD_WIDTH, hotbar.hungerColor.getColorInt((byte)0), this.foodBar.current, ICON_FOOD, true, null, false);
         cursor += STATUS_HEIGHT + STATUS_GAP;
      }

      if (showExperience) {
         this.addCard(hotbarLeft, cursor, HOTBAR_WIDTH, hotbar.experienceColor.getColorInt((byte)0), this.experienceBar.current, null, false, String.valueOf(mc.thePlayer.experienceLevel), false);
      }
   }

   private void addCard(
      float left, float top, float width, int color, float fillWidth, ResourceLocation icon, boolean iconRight, String label, boolean labelOnLeft
   ) {
      if (this.cardCount >= this.cards.length) {
         return;
      }

      StatusCard card = this.cards[this.cardCount++];
      card.left = left;
      card.top = top;
      card.width = width;
      card.color = color;
      card.fillWidth = fillWidth;
      card.icon = icon;
      card.iconRight = iconRight;
      card.label = label;
      card.labelOnLeft = labelOnLeft;
   }

   private float updateSlider(long now, float speed) {
      int selectedSlot = mc.thePlayer.inventory.currentItem;
      if (selectedSlot < 0 || selectedSlot > 8) {
         selectedSlot = 0;
      }

      float target = selectedSlot * SLOT_SIZE;
      if (!this.sliderInitialized) {
         this.sliderInitialized = true;
         this.sliderFrom = target;
         this.sliderTo = target;
         this.sliderCurrent = target;
         this.sliderStartNanos = now;
         return target;
      }

      float clampedSpeed = Math.max(1.0F, Math.min(10.0F, speed));
      float durationMs = SLIDER_TRANSITION_MS * (10.0F - clampedSpeed) / 9.0F;
      this.sliderCurrent = this.sampleSlider(now, durationMs);
      if (Math.abs(target - this.sliderTo) > 0.01F) {
         this.sliderFrom = this.sliderCurrent;
         this.sliderTo = target;
         this.sliderStartNanos = now;
         this.sliderCurrent = this.sliderFrom;
      }

      if (durationMs <= 0.01F) {
         this.sliderFrom = target;
         this.sliderTo = target;
         this.sliderCurrent = target;
      }

      return this.sliderCurrent;
   }

   private float sampleSlider(long now, float durationMs) {
      if (durationMs <= 0.01F) {
         return this.sliderTo;
      }

      float progress = clamp01((now - this.sliderStartNanos) / 1.0E6F / durationMs);
      return this.sliderFrom + (this.sliderTo - this.sliderFrom) * easeCss(progress);
   }

   private float updateAppearanceOffset(long now) {
      float progress = clamp01((now - this.appearanceStartNanos) / 1.0E6F / APPEARANCE_MS);
      float eased = progress >= 1.0F ? 1.0F : 1.0F - (float)Math.pow(2.0D, -10.0D * progress);
      return APPEARANCE_OFFSET * (1.0F - eased);
   }

   private void resetForPlayer() {
      this.lastTrackedSlot = -1;
      this.itemNameText = "";
      this.itemNameStartNanos = 0L;
      this.overlayText = "";
      this.overlayStartNanos = 0L;
      this.maxAbsorption = 0.0F;
      this.sliderInitialized = false;
      this.sliderCurrent = 0.0F;
      this.sliderFrom = 0.0F;
      this.sliderTo = 0.0F;
      this.resetBars();
   }

   private void resetBars() {
      this.armorBar.reset();
      this.airBar.reset();
      this.absorptionBar.reset();
      this.healthBar.reset();
      this.foodBar.reset();
      this.experienceBar.reset();
   }

   private void drawIcon(ResourceLocation icon, float x, float y, int size) {
      GlStateManager.enableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      mc.getTextureManager().bindTexture(icon);
      int oldMin = GL11.glGetTexParameteri(3553, 10241);
      int oldMag = GL11.glGetTexParameteri(3553, 10240);
      GL11.glTexParameteri(3553, 10241, 9729);
      GL11.glTexParameteri(3553, 10240, 9729);
      Gui.drawScaledCustomSizeModalRect(Math.round(x), Math.round(y), 0.0F, 0.0F, 64, 64, size, size, 64.0F, 64.0F);
      GL11.glTexParameteri(3553, 10241, oldMin);
      GL11.glTexParameteri(3553, 10240, oldMag);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private void drawTextLine(String text, float x, float y, float scale, int alpha) {
      if (text == null || text.isEmpty() || alpha <= 0) {
         return;
      }

      int clampedAlpha = Math.min(255, Math.max(0, alpha));
      JelloBounceText.draw(text, x, y, this.currentFont, 14.0F * scale, (clampedAlpha << 24) | 0xFFFFFF, this.currentFontShadow);
   }

   private float measureTextWidth(String text, float scale) {
      return JelloBounceText.width(text, this.currentFont, 14.0F * scale);
   }

   private float measureTextHeight(String text, float scale) {
      return JelloBounceText.height(text, this.currentFont, 14.0F * scale);
   }

   private void wrapText(String text, float maxWidth, float scale, List<String> output) {
      if (text == null || text.isEmpty()) {
         return;
      }

      int start = 0;
      while (start < text.length()) {
         int end = start + 1;
         int lastSpace = -1;
         while (end <= text.length()) {
            String candidate = text.substring(start, end);
            if (end > start + 1 && this.measureTextWidth(candidate, scale) > maxWidth) {
               break;
            }
            if (text.charAt(end - 1) == ' ') {
               lastSpace = end;
            }
            end++;
         }

         int cut = Math.min(text.length(), end - 1);
         if (cut < text.length() && lastSpace > start) {
            cut = lastSpace;
         }
         if (cut <= start) {
            cut = start + 1;
         }
         if (cut > start + 1 && text.charAt(cut - 1) == '\u00a7') {
            cut--;
         }

         output.add(text.substring(start, cut));
         start = cut;
         while (start < text.length() && text.charAt(start) == ' ') {
            start++;
         }
      }
   }

   private static float alphaFor(long startNanos, long now, float showMs, float fadeMs) {
      if (startNanos == 0L) {
         return 0.0F;
      }

      float elapsed = (now - startNanos) / 1.0E6F;
      if (elapsed < 0.0F) {
         return 0.0F;
      }
      if (elapsed < fadeMs) {
         return elapsed / fadeMs;
      }
      if (elapsed < showMs) {
         return 1.0F;
      }
      if (elapsed < showMs + fadeMs) {
         return 1.0F - (elapsed - showMs) / fadeMs;
      }
      return 0.0F;
   }

   private static float easeCss(float t) {
      t = clamp01(t);
      // CSS ease = cubic-bezier(0.25, 0.1, 0.25, 1.0)
      float low = 0.0F;
      float high = 1.0F;
      for (int i = 0; i < 12; i++) {
         float mid = (low + high) * 0.5F;
         float x = cubicBezierCoordinate(mid, 0.25F, 0.25F);
         if (x < t) {
            low = mid;
         } else {
            high = mid;
         }
      }

      return cubicBezierCoordinate((low + high) * 0.5F, 0.1F, 1.0F);
   }

   private static float cubicBezierCoordinate(float t, float p1, float p2) {
      float oneMinus = 1.0F - t;
      return 3.0F * oneMinus * oneMinus * t * p1 + 3.0F * oneMinus * t * t * p2 + t * t * t;
   }

   private static float clamp01(float value) {
      return Math.max(0.0F, Math.min(1.0F, value));
   }

   private static final class StatusCard {
      float left;
      float top;
      float width;
      int color;
      float fillWidth;
      ResourceLocation icon;
      boolean iconRight;
      String label;
      boolean labelOnLeft;
   }

   private static final class BarAnimation {
      float current;
      float from;
      float to;
      long startNanos;
      boolean initialized;

      void update(float target, long now, float durationMs) {
         if (!this.initialized) {
            this.initialized = true;
            this.current = target;
            this.from = target;
            this.to = target;
            this.startNanos = now;
            return;
         }

         float progress = clamp01((now - this.startNanos) / 1.0E6F / durationMs);
         this.current = this.from + (this.to - this.from) * easeCss(progress);
         if (Math.abs(target - this.to) > 0.01F) {
            this.from = this.current;
            this.to = target;
            this.startNanos = now;
            this.current = this.from;
         }
      }

      void reset() {
         this.initialized = false;
         this.current = 0.0F;
         this.from = 0.0F;
         this.to = 0.0F;
         this.startNanos = 0L;
      }
   }
}
