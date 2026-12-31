package net.augustus.modules.modes.targethud;

import java.awt.Color;
import java.util.function.BiFunction;
import net.augustus.modules.render.TargetHud;
import net.augustus.render.JelloBounceText;
import net.augustus.render.RenderUtil;
import net.augustus.render.StencilUtil;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.settings.SettingGroup;
import net.augustus.utils.animation.AnimationUtil;
import net.augustus.utils.animation.EasingType;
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

/**
 * JelloBounce TargetHUD style ported from
 * CCBlueX/LiquidBounce-Theme-JelloBounce (TargetHud.svelte / HealthProgress.svelte).
 */
public class JelloBounceTargetHudMode extends AbstractTargetHudMode {
   private static final float CARD_LEFT = -125.0F;
   private static final float CARD_RIGHT = 125.0F;
   private static final float CARD_TOP = -39.5F;
   private static final float CARD_BOTTOM = 39.5F;
   private static final float CARD_RADIUS = 12.0F;
   private static final float AVATAR_LEFT = -115.0F;
   private static final float AVATAR_TOP = -30.0F;
   private static final float AVATAR_SIZE = 60.0F;
   private static final float AVATAR_RADIUS = 10.0F;
   private static final float NAME_LEFT = -47.0F;
   private static final float NAME_TOP = -30.5F;
   private static final float NAME_MAX_WIDTH = 158.0F;
   private static final float HEART_LEFT = -45.0F;
   private static final float HEART_TOP = -5.0F;
   private static final int HEART_WIDTH = 16;
   private static final int HEART_HEIGHT = 15;
   private static final float HEALTH_LEFT = -27.0F;
   private static final float HEALTH_TOP = -9.0F;
   private static final float WL_RIGHT = 109.0F;
   private static final float WL_TOP = -5.0F;
   private static final float BAR_LEFT = -45.32F;
   private static final float BAR_TOP = 19.75F;
   private static final float BAR_WIDTH = 156.0F;
   private static final float BAR_HEIGHT = 10.75F;
   private static final float BAR_RADIUS = 5.375F;
   private static final int CARD_COLOR = 0x73000000;
   private static final int TRACK_COLOR = 0x33000000;
   private static final int HEALTH_COLOR = 0xFFC8C8C8;
   private static final int HEALTH_GAIN_COLOR = 0xFF969696;
   private static final int HEALTH_LOSE_COLOR = 0xFF646464;
   private static final int WINNING_COLOR = 0xFF5BDA5B;
   private static final int LOSING_COLOR = 0xFF9B1B1B;
   private static final int DRAW_COLOR = 0xFFE2B563;
   private static final ResourceLocation HEART_ICON = new ResourceLocation("augustus", "hud/jello/target-icon-health.png");

   private final AnimationUtil fastBar = new AnimationUtil(0.0F, 0.0F, 0.0F, 0.0F);
   private final AnimationUtil slowBar = new AnimationUtil(0.0F, 0.0F, 0.0F, 0.0F);
   private int barTargetId = -1;
   private float barTargetWidth;
   private boolean barInitialized;

   public JelloBounceTargetHudMode(TargetHud targetHud, SettingGroup doubleValue) {
      super(targetHud, doubleValue, "JelloBounce", true);
   }

   public static BiFunction factory() {
      return (obj, obj2) -> new JelloBounceTargetHudMode((TargetHud)obj, (SettingGroup)obj2);
   }

   @Override
   public int getHalfWidth() {
      return 125;
   }

   @Override
   public int getHalfHeight() {
      return 40;
   }

   @Override
   public void onEnable() {
      super.onEnable();
      this.resetHealthBars();
   }

   @Override
   public void onDisable() {
      super.onDisable();
      this.resetHealthBars();
   }

   @Override
   public void drawHudContent(AbstractClientPlayer clientPlayer, NetworkPlayerInfo networkPlayerInfo, ScaledResolution sr) {
      boolean upsideDown = this.isUpsideDownPlayer(clientPlayer);
      BlurShadowSettings settings = ((TargetHud)this.parentModule).blurShadowSettings;
      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(false, pass -> this.renderPass(clientPlayer, networkPlayerInfo, upsideDown, pass, settings));
   }

   private void renderPass(
      AbstractClientPlayer clientPlayer, NetworkPlayerInfo networkPlayerInfo, boolean upsideDown, ShaderRenderPass pass, BlurShadowSettings settings
   ) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int background = maskPass ? settings.resolvePassColor(pass, Color.black.getRGB()) : settings.resolvePassColor(ShaderRenderPass.NONE, CARD_COLOR);
      RenderUtil.drawRoundedRect(CARD_LEFT, CARD_TOP, CARD_RIGHT, CARD_BOTTOM, CARD_RADIUS, 1, background);
      if (pass != ShaderRenderPass.NONE) {
         return;
      }

      this.renderAvatar(clientPlayer, networkPlayerInfo, upsideDown);
      this.renderText(clientPlayer);
      this.renderHealthBar(clientPlayer);
   }

   private void renderAvatar(AbstractClientPlayer clientPlayer, NetworkPlayerInfo networkPlayerInfo, boolean upsideDown) {
      StencilUtil.initStencilToWrite();
      StencilUtil.beginStencilWrite();
      RenderUtil.drawRoundedRectGl(
         AVATAR_LEFT,
         AVATAR_TOP,
         AVATAR_LEFT + AVATAR_SIZE,
         AVATAR_TOP + AVATAR_SIZE,
         AVATAR_RADIUS,
         1,
         true,
         true,
         true,
         true,
         Color.white.getRGB()
      );
      StencilUtil.readStencilBuffer(1);
      GlStateManager.resetColor();
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      this.drawPlayerHead(networkPlayerInfo.getLocationSkin(), clientPlayer, upsideDown, (int)AVATAR_LEFT, (int)AVATAR_TOP, (int)AVATAR_SIZE);
      StencilUtil.uninitStencilBuffer();

      if (clientPlayer.hurtTime > 0) {
         int alpha = Math.min(110, 12 * clientPlayer.hurtTime);
         RenderUtil.drawRoundedRect(
            AVATAR_LEFT,
            AVATAR_TOP,
            AVATAR_LEFT + AVATAR_SIZE,
            AVATAR_TOP + AVATAR_SIZE,
            AVATAR_RADIUS,
            1,
            (alpha << 24) | 0xFF0000
         );
      }
   }

   private void renderText(AbstractClientPlayer clientPlayer) {
      String fontName = ((TargetHud)this.parentModule).font.getSelectedValue();
      boolean shadow = ((TargetHud)this.parentModule).fontShadow.getValue();
      String name = clientPlayer.getGameProfile().getName();
      name = this.ellipsize(name, fontName, 20.0F, NAME_MAX_WIDTH);
      JelloBounceText.beginBatch();
      JelloBounceText.draw(name, NAME_LEFT, NAME_TOP, fontName, 20.0F, 0xFFFFFFFF, shadow);

      this.drawHeartIcon();

      float actualHealth = this.getPlayerHealth(clientPlayer);
      float absorption = clientPlayer.getAbsorptionAmount();
      float targetTotal = actualHealth + absorption;
      String healthText = String.valueOf((int)Math.floor(targetTotal));
      JelloBounceText.draw(healthText, HEALTH_LEFT, HEALTH_TOP, fontName, 20.0F, HEALTH_COLOR, shadow);

      float ownTotal = mc.thePlayer == null ? 0.0F : mc.thePlayer.getCurrentHealth() + mc.thePlayer.getAbsorptionAmount();
      String status;
      int statusColor;
      if (ownTotal > targetTotal) {
         status = "Winning";
         statusColor = WINNING_COLOR;
      } else if (ownTotal < targetTotal) {
         status = "Losing";
         statusColor = LOSING_COLOR;
      } else {
         status = "Draw";
         statusColor = DRAW_COLOR;
      }

      float statusWidth = JelloBounceText.width(status, fontName, 15.0F);
      JelloBounceText.draw(status, WL_RIGHT - statusWidth, WL_TOP, fontName, 15.0F, statusColor, shadow);
      JelloBounceText.endBatch();
   }

   private void drawHeartIcon() {
      GlStateManager.enableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
      mc.getTextureManager().bindTexture(HEART_ICON);
      int oldMin = GL11.glGetTexParameteri(3553, 10241);
      int oldMag = GL11.glGetTexParameteri(3553, 10240);
      GL11.glTexParameteri(3553, 10241, 9729);
      GL11.glTexParameteri(3553, 10240, 9729);
      Gui.drawScaledCustomSizeModalRect(
         Math.round(HEART_LEFT), Math.round(HEART_TOP), 0.0F, 0.0F, 64, 64, HEART_WIDTH, HEART_HEIGHT, 64.0F, 64.0F
      );
      GL11.glTexParameteri(3553, 10241, oldMin);
      GL11.glTexParameteri(3553, 10240, oldMag);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private void renderHealthBar(AbstractClientPlayer clientPlayer) {
      float actualHealth = this.getPlayerHealth(clientPlayer);
      float absorption = clientPlayer.getAbsorptionAmount();
      float total = actualHealth + absorption;
      float max = Math.max(0.01F, clientPlayer.getMaxHealth() + absorption);
      float targetWidth = MathHelper.clamp_float(total / max, 0.0F, 1.0F) * BAR_WIDTH;

      if (!this.barInitialized || this.barTargetId != clientPlayer.getEntityId()) {
         this.resetHealthBars();
         this.barInitialized = true;
         this.barTargetId = clientPlayer.getEntityId();
         this.barTargetWidth = targetWidth;
         this.fastBar.setBounds(targetWidth, 0.0F, targetWidth, 0.0F);
         this.slowBar.setBounds(targetWidth, 0.0F, targetWidth, 0.0F);
         this.fastBar.start(1, EasingType.easeOutCubic, 1, true);
         this.slowBar.start(1, EasingType.easeOutCubic, 1, true);
      }

      float fastNow = this.fastBar.updateX();
      float slowNow = this.slowBar.updateX();
      if (Math.abs(targetWidth - this.barTargetWidth) > 0.01F) {
         this.fastBar.setBounds(fastNow, 0.0F, targetWidth, 0.0F);
         this.fastBar.start(300, EasingType.easeOutCubic, 1, false);
         this.slowBar.setBounds(slowNow, 0.0F, targetWidth, 0.0F);
         this.slowBar.start(600, EasingType.easeOutCubic, 1, false);
         this.barTargetWidth = targetWidth;
      }

      float fastWidth = MathHelper.clamp_float(this.fastBar.updateX(), 0.0F, BAR_WIDTH);
      float slowWidth = MathHelper.clamp_float(this.slowBar.updateX(), 0.0F, BAR_WIDTH);
      RenderUtil.drawRoundedRect(BAR_LEFT, BAR_TOP, BAR_LEFT + BAR_WIDTH, BAR_TOP + BAR_HEIGHT, BAR_RADIUS, 1, TRACK_COLOR);
      if (targetWidth > 0.01F) {
         RenderUtil.drawRoundedRect(BAR_LEFT, BAR_TOP, BAR_LEFT + targetWidth, BAR_TOP + BAR_HEIGHT, BAR_RADIUS, 1, HEALTH_GAIN_COLOR);
      }
      if (slowWidth > 0.01F) {
         RenderUtil.drawRoundedRect(BAR_LEFT, BAR_TOP, BAR_LEFT + slowWidth, BAR_TOP + BAR_HEIGHT, BAR_RADIUS, 1, HEALTH_LOSE_COLOR);
      }
      if (fastWidth > 0.01F) {
         RenderUtil.drawRoundedRect(BAR_LEFT, BAR_TOP, BAR_LEFT + fastWidth, BAR_TOP + BAR_HEIGHT, BAR_RADIUS, 1, HEALTH_COLOR);
      }
   }

   private String ellipsize(String text, String fontName, float fontSize, float maxWidth) {
      if (text == null || JelloBounceText.width(text, fontName, fontSize) <= maxWidth) {
         return text == null ? "" : text;
      }

      String suffix = "...";
      int end = text.length();
      while (end > 0) {
         String candidate = text.substring(0, end) + suffix;
         if (JelloBounceText.width(candidate, fontName, fontSize) <= maxWidth) {
            return candidate;
         }
         end--;
      }
      return suffix;
   }

   private void resetHealthBars() {
      this.barTargetId = -1;
      this.barTargetWidth = 0.0F;
      this.barInitialized = false;
      this.fastBar.setBounds(0.0F, 0.0F, 0.0F, 0.0F);
      this.slowBar.setBounds(0.0F, 0.0F, 0.0F, 0.0F);
   }
}
