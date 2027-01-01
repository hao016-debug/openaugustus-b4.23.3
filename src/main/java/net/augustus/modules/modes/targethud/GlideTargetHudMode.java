package net.augustus.modules.modes.targethud;

import java.awt.Color;
import java.util.function.BiFunction;
import net.augustus.modules.render.TargetHud;
import net.augustus.render.JelloBounceText;
import net.augustus.render.RenderUtil;
import net.augustus.render.StencilUtil;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.settings.SettingGroup;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ShaderRenderPass;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Glide Client TargetInfo style recreated with OpenAugustus HUD primitives. */
public class GlideTargetHudMode extends AbstractTargetHudMode {
   private static final float CARD_LEFT = -123.0F;
   private static final float CARD_TOP = -40.0F;
   private static final float CARD_HEIGHT = 80.0F;
   private static final float CARD_RADIUS = 11.0F;
   private static final float AVATAR_LEFT = -114.0F;
   private static final float AVATAR_TOP = -31.0F;
   private static final float AVATAR_SIZE = 63.0F;
   private static final float AVATAR_RADIUS = 11.0F;
   private static final float NAME_LEFT = -43.0F;
   private static final float NAME_TOP = -26.0F;
   private static final float NAME_SIZE = 18.0F;
   private static final float HEALTH_ICON_LEFT = -31.0F;
   private static final float HEALTH_ICON_TOP = 6.0F;
   private static final float HEALTH_ARC_X = -24.0F;
   private static final float HEALTH_ARC_Y = 13.0F;
   private static final float ARMOR_ICON_LEFT = 10.0F;
   private static final float ARMOR_ARC_X = 18.0F;
   private static final float ARC_RADIUS = 16.0F;
   private static final float ARC_WIDTH = 3.0F;
   private static final int CARD_COLOR = 0x66000000;
   private static final int TEXT_COLOR = 0xE6FFFFFF;
   private static final ResourceLocation HEART_ICON = new ResourceLocation("augustus", "hud/jello/target-icon-health.png");
   private static final ResourceLocation SHIELD_ICON = new ResourceLocation("augustus", "hud/jello/icon-shield.png");

   private float smoothedHealth;
   private float smoothedArmor;
   private long lastAnimationNanos;

   public GlideTargetHudMode(TargetHud targetHud, SettingGroup group) {
      super(targetHud, group, "Glide", true);
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new GlideTargetHudMode((TargetHud)obj, (SettingGroup)obj2);
   }

   @Override
   public int getHalfWidth() {
      return 123;
   }

   @Override
   public int getHalfHeight() {
      return 40;
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.smoothedHealth = 0.0F;
      this.smoothedArmor = 0.0F;
      this.lastAnimationNanos = 0L;
   }

   @Override
   public void drawHudContent(AbstractClientPlayer clientPlayer, NetworkPlayerInfo networkPlayerInfo, ScaledResolution sr) {
      TargetHud module = (TargetHud)this.parentModule;
      String fontName = module.font.getSelectedValue();
      String name = clientPlayer.getGameProfile().getName();
      float nameWidth = JelloBounceText.width(name, fontName, NAME_SIZE);
      final float cardWidth = Math.max(245.0F, nameWidth + 84.0F);
      this.updateAnimations(clientPlayer);

      BlurShadowSettings settings = module.blurShadowSettings;
      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(
         false,
         pass -> this.renderPass(
            clientPlayer, networkPlayerInfo, pass, settings, name, fontName, module.fontShadow.getValue(), cardWidth
         )
      );
   }

   private void renderPass(
      AbstractClientPlayer clientPlayer, NetworkPlayerInfo networkPlayerInfo, ShaderRenderPass pass,
      BlurShadowSettings settings, String name, String fontName, boolean shadow, float cardWidth
   ) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int color = maskPass
         ? settings.resolvePassColor(pass, Color.black.getRGB())
         : settings.resolvePassColor(ShaderRenderPass.NONE, CARD_COLOR);
      RenderUtil.drawRoundedRect(CARD_LEFT, CARD_TOP, CARD_LEFT + cardWidth, CARD_TOP + CARD_HEIGHT, CARD_RADIUS, 1, color);
      if (pass != ShaderRenderPass.NONE) {
         return;
      }

      this.renderAvatar(clientPlayer, networkPlayerInfo);
      JelloBounceText.beginBatch();
      JelloBounceText.draw(name, NAME_LEFT, NAME_TOP, fontName, NAME_SIZE, TEXT_COLOR, shadow);
      JelloBounceText.endBatch();

      this.drawIcon(HEART_ICON, HEALTH_ICON_LEFT, HEALTH_ICON_TOP, 16.0F);
      this.drawIcon(SHIELD_ICON, ARMOR_ICON_LEFT, HEALTH_ICON_TOP, 16.0F);
      float scaledArcWidth = Math.max(1.0F, ARC_WIDTH * (float)this.getScale());
      RenderUtil.drawArc(HEALTH_ARC_X, HEALTH_ARC_Y, ARC_RADIUS, -90.0F, 270.0F, scaledArcWidth, 0x78FFFFFF);
      RenderUtil.drawArc(HEALTH_ARC_X, HEALTH_ARC_Y, ARC_RADIUS, -90.0F, -90.0F + 18.0F * this.smoothedHealth, scaledArcWidth, 0xE6FFFFFF);
      RenderUtil.drawArc(ARMOR_ARC_X, HEALTH_ARC_Y, ARC_RADIUS, -90.0F, 270.0F, scaledArcWidth, 0x78FFFFFF);
      RenderUtil.drawArc(ARMOR_ARC_X, HEALTH_ARC_Y, ARC_RADIUS, -90.0F, -90.0F + 18.0F * this.smoothedArmor, scaledArcWidth, 0xE6FFFFFF);
   }

   private void renderAvatar(AbstractClientPlayer clientPlayer, NetworkPlayerInfo networkPlayerInfo) {
      GlStateManager.resetColor();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      this.drawRoundedPlayerHead(
         networkPlayerInfo.getLocationSkin(), clientPlayer, this.isUpsideDownPlayer(clientPlayer),
         AVATAR_LEFT, AVATAR_TOP, AVATAR_SIZE, AVATAR_RADIUS
      );
   }

   private void drawIcon(ResourceLocation texture, float x, float y, float size) {
      GlStateManager.enableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      mc.getTextureManager().bindTexture(texture);
      int pixelSize = Math.max(1, Math.round(size));
      Gui.drawScaledCustomSizeModalRect(Math.round(x), Math.round(y), 0.0F, 0.0F, 64, 64, pixelSize, pixelSize, 64.0F, 64.0F);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private void updateAnimations(AbstractClientPlayer clientPlayer) {
      float targetHealth = MathHelper.clamp_float(this.getPlayerHealth(clientPlayer), 0.0F, 20.0F);
      float targetArmor = MathHelper.clamp_float((float)clientPlayer.getTotalArmorValue(), 0.0F, 20.0F);
      long now = System.nanoTime();
      if (this.lastAnimationNanos == 0L) {
         this.lastAnimationNanos = now;
         this.smoothedHealth = targetHealth;
         this.smoothedArmor = targetArmor;
         return;
      }
      float delta = MathHelper.clamp_float((float)((double)(now - this.lastAnimationNanos) / 1.0E9D), 0.0F, 0.1F);
      this.lastAnimationNanos = now;
      float blend = 1.0F - (float)Math.exp(-16.0D * (double)delta);
      this.smoothedHealth += (targetHealth - this.smoothedHealth) * blend;
      this.smoothedArmor += (targetArmor - this.smoothedArmor) * blend;
   }

}
