package net.augustus.modules.render;

import java.awt.Color;
import java.util.List;
import net.augustus.Augustus;
import net.augustus.ClientManagers;
import net.augustus.events.listeners.RenderListener;
import net.augustus.font.FontManager;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.render.RenderUtil;
import net.augustus.render.JelloBounceText;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.MultiOptionSetting;
import net.augustus.settings.StringValue;
import net.augustus.settings.options.NotificationCategoryOption;
import net.augustus.ui.notifications.HudNotification;
import net.augustus.ui.notifications.NotificationLevel;
import net.augustus.ui.notifications.NotificationManager;
import net.augustus.ui.notifications.neo.NeoPalette;
import net.augustus.ui.notifications.neo.NeoTypeface;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.render.ShaderRenderPass;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Unified notifications with Default, Old, Classic, LiquidWave and JelloBounce styles. */
public class Notifications extends Module implements RenderListener {
   private static final float NEO_HEIGHT = 34.0F;
   private static final float NEO_GAP = 5.0F;
   private static final float NEO_RADIUS = 12.0F;
   private static final float NEO_MARGIN = 10.0F;
   private static final float JELLO_MIN_WIDTH = 250.0F;
   private static final float JELLO_MAX_WIDTH = 360.0F;
   private static final float JELLO_HEIGHT = 54.0F;
   private static final float JELLO_GAP = 7.0F;
   private static final float JELLO_RADIUS = 12.0F;
   private static final float JELLO_ICON_SIZE = 40.0F;
   private static final float JELLO_TEXT_OFFSET = 61.0F;
   private static final float JELLO_ENTER_OFFSET = 50.0F;
   private static final String JELLO_FONT = "SFPro";
   private static final ResourceLocation JELLO_SUCCESS =
      new ResourceLocation("augustus", "hud/jello/notification-success.png");
   private static final ResourceLocation JELLO_ERROR =
      new ResourceLocation("augustus", "hud/jello/notification-error.png");
   private static final ResourceLocation JELLO_INFO =
      new ResourceLocation("augustus", "hud/jello/notification-info.png");
   private static final ResourceLocation JELLO_TOGGLE =
      new ResourceLocation("augustus", "hud/jello/notification-toggle.png");
   private static final String[] COLOR_MODES = new String[]{"Client color", "Notification type", "Fade", "Blank"};

   public final BooleanValue blur;
   public final BooleanValue shadow;
   public final BooleanValue avoidDuplications;
   public final StringValue style;
   public final MultiOptionSetting notificationTypes;

   // Original Notifications (Default) settings.
   public final StringValue position;
   public final DoubleValue duplicateTime;
   public final DoubleValue showDuration;
   public final DoubleValue speed;
   public final StringValue groupColorMode;
   public final StringValue progressColorMode;

   // OldNotification (Old) settings.
   public final StringValue oldSide;
   public final DoubleValue oldY;
   public final DoubleValue oldAnimationTime;
   public final DoubleValue oldAnimationDuration;
   public final ColorSetting oldColor;

   // NeoRaven (Classic / LiquidWave) settings.
   public final ColorSetting waveColor;
   public final DoubleValue scale;
   public final DoubleValue positionX;
   public final DoubleValue positionY;
   public final DoubleValue maxStack;
   public final BooleanValue progressBar;
   public final BooleanValue subtitle;

   private long lastFrame;

   public Notifications() {
      super("Notifications", "Benachrichtigungen", Color.WHITE, Categorys.RENDER);
      this.style = new StringValue(this, "Style", "Default",
         new String[]{"Default", "Old", "Classic", "LiquidWave", "JelloBounce"});
      this.blur = new BooleanValue(this, "Blur", true);
      this.shadow = (BooleanValue)new BooleanValue(this, "Shadow", true).withVisibility(() -> !this.isDefaultStyle());
      this.avoidDuplications = (BooleanValue)new BooleanValue(this, "AvoidDuplications", true).withVisibility(this::isDefaultStyle);
      this.showDuration = new DoubleValue(this, "ShowDuration", 2.5, 0.0, 10.0, 1).visibleWhen(() -> !this.isOldStyle());
      this.notificationTypes = new MultiOptionSetting(this, "NotificationTypes", NotificationCategoryOption.values());

      this.position = (StringValue)new StringValue(this, "Position", "Bottom right",
         new String[]{"Top right", "Top left", "Bottom right", "Bottom left"}).withVisibility(this::isDefaultStyle);
      this.duplicateTime = new DoubleValue(this, "DuplicateTime", 0.2, 0.0, 1.0, 1).visibleWhen(this::isDefaultStyle);
      this.speed = new DoubleValue(this, "Speed", 5.0, 1.0, 10.0, 0).visibleWhen(this::isDefaultStyle);
      this.groupColorMode = (StringValue)new StringValue(this, "GroupColorMode", "Blank", COLOR_MODES).withVisibility(this::isDefaultStyle);
      this.progressColorMode = (StringValue)new StringValue(this, "ProgressColorMode", "Notification type", COLOR_MODES).withVisibility(this::isDefaultStyle);

      this.oldSide = (StringValue)new StringValue(this, "Side", "Right", new String[]{"Left", "Right"}).withVisibility(this::isOldStyle);
      this.oldY = new DoubleValue(this, "Y", 100.0, 0.0, 100.0, 2).visibleWhen(this::isOldStyle);
      this.oldAnimationTime = new DoubleValue(this, "AnimationTime", 400.0, 0.0, 1000.0, 0).visibleWhen(this::isOldStyle);
      this.oldAnimationDuration = new DoubleValue(this, "AnimationDuration", 2000.0, 0.0, 5000.0, 0).visibleWhen(this::isOldStyle);
      this.oldColor = (ColorSetting)new ColorSetting(this, "Color", Augustus.getInstance().getClientColor()).withVisibility(this::isOldStyle);

      this.waveColor = (ColorSetting)new ColorSetting(this, "WaveColor", new Color(110, 138, 195, 255)).withVisibility(this::isLiquidWave);
      this.scale = new DoubleValue(this, "Scale", 0.85, 0.5, 2.0, 2).visibleWhen(this::isPositionedStyle);
      this.positionX = new DoubleValue(this, "PositionX", 82.0, 0.0, 100.0, 2).visibleWhen(this::isPositionedStyle);
      this.positionY = new DoubleValue(this, "PositionY", 8.0, 0.0, 100.0, 2).visibleWhen(this::isPositionedStyle);
      this.maxStack = new DoubleValue(this, "MaxStack", 5.0, 1.0, 10.0, 0).visibleWhen(this::isPositionedStyle);
      this.progressBar = (BooleanValue)new BooleanValue(this, "ProgressBar", true).withVisibility(this::isNeoStyle);
      this.subtitle = (BooleanValue)new BooleanValue(this, "Subtitle", true).withVisibility(this::isNeoStyle);
      this.setToggled(true, false);
   }

   private boolean isDefaultStyle() {
      return this.style != null && this.style.getSelectedValue().equals("Default");
   }

   private boolean isOldStyle() {
      return this.style != null && this.style.getSelectedValue().equals("Old");
   }

   private boolean isNeoStyle() {
      return this.style != null && (this.style.getSelectedValue().equals("Classic") || this.style.getSelectedValue().equals("LiquidWave"));
   }

   private boolean isJelloBounceStyle() {
      return this.style != null && this.style.getSelectedValue().equals("JelloBounce");
   }

   private boolean isPositionedStyle() {
      return this.isNeoStyle() || this.isJelloBounceStyle();
   }

   private boolean isLiquidWave() {
      return this.style != null && this.style.getSelectedValue().equals("LiquidWave");
   }

   public void onEnable() {
      this.lastFrame = 0L;
   }

   public void onDisable() {
   }

   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)32, 2147483647);
   }

   public void onRender(float partialTicks, ScaledResolution resolution) {
      this.renderNotifications(false);
      RenderUtil.resetGlColorState();
   }

   public void renderNotifications(boolean guiLayer) {
      if (NotificationManager.isEmpty()) {
         this.lastFrame = 0L;
         return;
      }
      ScaledResolution resolution = new ScaledResolution(mc);
      long now = System.nanoTime();
      float delta = this.lastFrame == 0L ? 16.0F : Math.min((now - this.lastFrame) / 1000000.0F, 100.0F);
      this.lastFrame = now;
      NotificationManager.updateNotifications(delta);
      List<HudNotification> drawn = NotificationManager.getNotifications();
      if (drawn.isEmpty()) {
         this.lastFrame = 0L;
         return;
      }

      boolean guiWasEnabled = BlurShadowManager.isGuiLayerEnabled();
      boolean enabledGuiHere = false;
      if (guiLayer && !guiWasEnabled) {
         BlurShadowManager.enableGuiLayer();
         enabledGuiHere = true;
      }

      this.beginUi();
      try {
         String selected = this.style.getSelectedValue();
         if (selected.equals("Default")) {
            for (int i = 0; i < drawn.size(); i++) {
               this.drawDefaultBackground(drawn.get(i), i, resolution, guiLayer);
            }
            if (guiLayer) {
               BlurShadowManager.flushRenderQueues(resolution, true);
            }
            for (int i = 0; i < drawn.size(); i++) {
               this.drawDefaultForeground(drawn.get(i), i, resolution);
            }
         } else if (selected.equals("Old")) {
            for (HudNotification entry : drawn) {
               this.drawOldBackground(entry, resolution, guiLayer);
            }
            if (guiLayer) {
               BlurShadowManager.flushRenderQueues(resolution, true);
            }
            for (HudNotification entry : drawn) {
               this.drawOldForeground(entry, resolution);
            }
         } else if (selected.equals("JelloBounce")) {
            this.drawJelloStyle(drawn, resolution, guiLayer);
         } else {
            this.drawNeoStyle(drawn, resolution, guiLayer, selected.equals("LiquidWave"));
         }
      } finally {
         this.endUi();
         if (guiLayer && enabledGuiHere) {
            BlurShadowManager.disableGuiLayer();
         }
      }
   }

   private boolean useBlur() {
      return this.blur.getValue() && ClientManagers.moduleManager.blur.isToggled() && BlurShadowManager.isShadersCompatible();
   }

   private boolean useShadow(boolean guiLayer) {
      return !this.isDefaultStyle() && !guiLayer && this.shadow.getValue() && ClientManagers.moduleManager.shadow.isToggled()
         && BlurShadowManager.isShadersCompatible();
   }

   // ------------------------------------------------------------------ //
   // Default style (original Notifications)
   // ------------------------------------------------------------------ //

   private DefaultGeometry defaultGeometry(HudNotification entry, int index, ScaledResolution resolution) {
      FontRenderer font = mc.fontRendererObj;
      String title = entry.getTitle();
      String description = entry.getDescription() == null ? "" : entry.getDescription();
      int width = Math.max(font.getStringWidth(title), font.getStringWidth(description)) + 3;
      int selected = this.position.getSelectedIndex();
      long time = (long)entry.getAgeMs();
      double speed = this.speed.getValue();
      long slideOutStart = 750L + (long)(this.showDuration.getValue() * 1000.0);
      double offset;
      if (time < 750L) {
         offset = Math.tanh((double)time / 750.0 * speed) * width;
      } else if (time > slideOutStart) {
         offset = Math.tanh(speed - (double)(time - slideOutStart) / 750.0 * speed) * width;
      } else {
         offset = width;
      }
      float x = selected != 1 && selected != 3 ? (float)(resolution.getScaledWidth() - width) - (float)(3.0 + offset - width) : (float)(3.0 + offset - width);
      float y = selected < 2 ? (float)(3 + index * 28) : (float)(resolution.getScaledHeight() - 25) - (float)(3 + index * 28);
      return new DefaultGeometry(x, y, width);
   }

   private void drawDefaultBackground(HudNotification entry, int index, ScaledResolution resolution, boolean guiLayer) {
      DefaultGeometry geometry = this.defaultGeometry(entry, index, resolution);
      GlStateManager.pushMatrix();
      GlStateManager.translate(geometry.x, geometry.y, 0.0F);
      BlurShadowManager.enableOneShotPass(this.useBlur(), this.useShadow(guiLayer));
      BlurShadowManager.submitRenderTask(false, pass -> {
         int color = pass == ShaderRenderPass.NONE ? 0x80000000 : 0xFF000000;
         RenderUtil.drawRect3(0, 0, geometry.width, 25, color);
      });
      GlStateManager.popMatrix();
   }

   private void drawDefaultForeground(HudNotification entry, int index, ScaledResolution resolution) {
      DefaultGeometry geometry = this.defaultGeometry(entry, index, resolution);
      GlStateManager.pushMatrix();
      GlStateManager.translate(geometry.x, geometry.y, 0.0F);
      if (entry.getStackCount() <= 0) {
         long total = 750L + (long)(entry.getHold()) + 750L;
         float fraction = total <= 0L ? 0.0F : Math.max(0.0F, Math.min(1.0F, entry.getAgeMs() / total));
         int color = this.resolveNotificationColor(entry, this.progressColorMode.getSelectedValue());
         RenderUtil.drawRect(0.0, 23.0, geometry.width * fraction, 25.0, color);
      }
      FontRenderer font = mc.fontRendererObj;
      font.drawStringWithShadow(entry.getTitle(), 2.0F, 2.0F, this.resolveNotificationColor(entry, this.groupColorMode.getSelectedValue()));
      if (entry.getDescription() != null) {
         font.drawStringWithShadow(entry.getDescription(), 2.0F, 4 + font.FONT_HEIGHT, -1);
      }
      if (entry.getStackCount() > 0) {
         String stack = "x" + (entry.getStackCount() + 1);
         font.drawStringWithShadow(stack, geometry.width - 2 - font.getStringWidth(stack), 2.0F, -1);
      }
      GlStateManager.popMatrix();
   }

   public int resolveNotificationColor(HudNotification notification, String mode) {
      switch (mode) {
         case "Client color":
            return Augustus.getInstance().getClientColor();
         case "Notification type":
            return notification.getLevel().getColor().getRGB();
         case "Fade":
            long total = 1500L + (long)notification.getHold();
            float fraction = total <= 0L ? 0.0F : Math.max(0.0F, Math.min(1.0F, notification.getAgeMs() / total));
            return ColorUtil.blendColors(Color.RED, Color.GREEN, (double)(1.0F - fraction));
         default:
            return Color.GRAY.getRGB();
      }
   }

   // ------------------------------------------------------------------ //
   // Old style (OldNotification Basic)
   // ------------------------------------------------------------------ //

   private OldGeometry oldGeometry(HudNotification entry, ScaledResolution resolution) {
      String title = entry.getPlainTitle();
      String description = entry.getPlainDescription();
      String status;
      boolean positive;
      if (description == null || description.isEmpty()) {
         status = "";
         positive = true;
      } else if (description.equalsIgnoreCase("enabled") || description.equalsIgnoreCase("toggled")) {
         status = "toggled";
         positive = true;
      } else if (description.equalsIgnoreCase("disabled")) {
         status = "toggled";
         positive = false;
      } else {
         status = description;
         positive = entry.getLevel() == NotificationLevel.SUCCESS;
      }
      String full = status.isEmpty() ? title : title + " " + status;
      int width = (int)FontManager.esp32.getStringWidth(full) + 10;
      int height = 60;
      boolean right = this.oldSide.getSelectedValue().equalsIgnoreCase("Right");
      int targetX = right ? mc.getFramebuffer().framebufferWidth - width : 0;
      int targetY = (int)((double)(mc.getFramebuffer().framebufferHeight - height) * (this.oldY.getValue() / 100.0));
      int startX = targetX > mc.getFramebuffer().framebufferWidth / 2 ? mc.getFramebuffer().framebufferWidth : -width;
      int display = Math.max(0, (int)Math.round(this.oldAnimationDuration.getValue()));
      int slide = Math.max(0, Math.min((int)Math.round(this.oldAnimationTime.getValue()), display / 2));
      long age = (long)entry.getAgeMs();
      int currentX;
      if (slide <= 0) {
         currentX = targetX;
      } else {
         long clampedIn = Math.max(0L, Math.min(age, slide));
         long clampedOut = Math.max((long)(display - slide), Math.min(age, display));
         int distance = targetX - startX;
         if (age <= slide) {
            currentX = (int)((double)startX + (double)distance / (double)slide * (double)clampedIn);
         } else if (age >= (long)(display - slide)) {
            currentX = (int)((double)(startX + distance) - (double)distance / (double)slide * (double)(clampedOut - (long)(display - slide)));
         } else {
            currentX = targetX;
         }
      }
      return new OldGeometry(title, status, positive, currentX, targetY, startX, width, height);
   }

   private void drawOldBackground(HudNotification entry, ScaledResolution resolution, boolean guiLayer) {
      OldGeometry geometry = this.oldGeometry(entry, resolution);
      int accent = this.oldColor.getColorInt((byte)0);
      int mask = NeoPalette.withAlpha(accent, 255);
      GlStateManager.pushMatrix();
      GL11.glScaled(1.0 / (double)resolution.getScaleFactor(), 1.0 / (double)resolution.getScaleFactor(), 1.0);
      BlurShadowManager.enableOneShotPass(this.useBlur(), this.useShadow(guiLayer));
      BlurShadowManager.submitRenderTask(false, pass -> {
         int color = pass == ShaderRenderPass.NONE ? accent : mask;
         if (geometry.startX < 0) {
            RenderUtil.drawRoundedRect((float)geometry.x, (float)geometry.y, (float)(geometry.x + geometry.width),
               (float)(geometry.y + geometry.height), 8.0F, 1, false, true, false, true, color);
         } else {
            RenderUtil.drawRoundedRect((float)geometry.x, (float)geometry.y, (float)(geometry.x + geometry.width),
               (float)(geometry.y + geometry.height), 8.0F, 1, true, false, true, false, color);
         }
      });
      GlStateManager.popMatrix();
   }

   private void drawOldForeground(HudNotification entry, ScaledResolution resolution) {
      OldGeometry geometry = this.oldGeometry(entry, resolution);
      GlStateManager.pushMatrix();
      GL11.glScaled(1.0 / (double)resolution.getScaleFactor(), 1.0 / (double)resolution.getScaleFactor(), 1.0);
      String full = geometry.status.isEmpty() ? geometry.title : geometry.title + " " + geometry.status;
      int textY = (int)((float)(geometry.y + geometry.height / 2) - FontManager.esp32.getFontHeight() / 2.0F);
      int textX = (int)((float)(geometry.x + geometry.width / 2) - FontManager.esp32.getStringWidth(full) / 2.0F);
      FontManager.esp32.drawString(geometry.title, (double)textX, (double)textY, Color.WHITE.getRGB(), false);
      if (!geometry.status.isEmpty()) {
         int statusX = textX + (int)FontManager.esp32.getStringWidth(geometry.title + " ");
         int statusColor = geometry.positive ? Color.GREEN.getRGB() : Color.RED.getRGB();
         FontManager.esp32.drawString(geometry.status, (double)statusX, (double)textY, statusColor, false);
      }
      GlStateManager.popMatrix();
   }

   // ------------------------------------------------------------------ //
   // JelloBounce style
   // ------------------------------------------------------------------ //

   private void drawJelloStyle(List<HudNotification> drawn, ScaledResolution resolution, boolean guiLayer) {
      float widest = JELLO_MIN_WIDTH;
      for (HudNotification entry : drawn) {
         widest = Math.max(widest, this.jelloCardWidth(entry));
      }
      float totalHeight = drawn.size() * JELLO_HEIGHT + Math.max(0, drawn.size() - 1) * JELLO_GAP;
      float screenWidth = resolution.getScaledWidth();
      float screenHeight = resolution.getScaledHeight();
      float chosenScale = Math.min((float)this.scale.getValue(), Math.min(
         Math.max(1.0F, screenWidth - 20.0F) / widest,
         Math.max(1.0F, screenHeight - 20.0F) / totalHeight
      ));
      chosenScale = Math.max(0.1F, chosenScale);
      float originX = 10.0F + Math.max(0.0F, screenWidth - widest * chosenScale - 20.0F)
         * NeoPalette.clamp((float)this.positionX.getValue(), 0.0F, 100.0F) / 100.0F;
      float originY = 10.0F + Math.max(0.0F, screenHeight - totalHeight * chosenScale - 20.0F)
         * NeoPalette.clamp((float)this.positionY.getValue(), 0.0F, 100.0F) / 100.0F;

      for (int i = 0; i < drawn.size(); i++) {
         HudNotification entry = drawn.get(drawn.size() - 1 - i);
         float top = originY + i * (JELLO_HEIGHT + JELLO_GAP) * chosenScale;
         this.drawJelloBackground(entry, originX, top, chosenScale, this.jelloCardWidth(entry), guiLayer);
      }
      if (guiLayer) {
         BlurShadowManager.flushRenderQueues(resolution, true);
      }
      for (int i = 0; i < drawn.size(); i++) {
         HudNotification entry = drawn.get(drawn.size() - 1 - i);
         float top = originY + i * (JELLO_HEIGHT + JELLO_GAP) * chosenScale;
         this.drawJelloForeground(entry, originX, top, chosenScale, this.jelloCardWidth(entry));
      }
   }

   private float jelloCardWidth(HudNotification entry) {
      String title = entry.getPlainTitle();
      String message = entry.getPlainDescription();
      float textWidth = JelloBounceText.width(title, JELLO_FONT, 16.0F);
      if (message != null && !message.isEmpty()) {
         textWidth = Math.max(textWidth, JelloBounceText.width(message, JELLO_FONT, 14.0F));
      }
      return NeoPalette.clamp(JELLO_TEXT_OFFSET + textWidth, JELLO_MIN_WIDTH, JELLO_MAX_WIDTH);
   }

   private void drawJelloBackground(HudNotification entry, float originX, float originY,
                                    float chosenScale, float width, boolean guiLayer) {
      float show = NeoPalette.clamp(entry.getShow(), 0.0F, 1.0F);
      if (show <= 0.001F) {
         return;
      }
      final int normal = NeoPalette.withAlpha(0xFF000000, 0.45F * show);
      final int mask = 0xFF000000;
      float slide = -(1.0F - show) * JELLO_ENTER_OFFSET * chosenScale;
      GlStateManager.pushMatrix();
      GlStateManager.translate(originX + slide, originY, 0.0F);
      GlStateManager.scale(chosenScale, chosenScale, 1.0F);
      BlurShadowManager.enableOneShotPass(this.useBlur(), this.useShadow(guiLayer));
      BlurShadowManager.submitRenderTask(false, renderPass -> {
         int color = renderPass == ShaderRenderPass.NONE ? normal : mask;
         RenderUtil.drawRoundedRect(0.0F, 0.0F, width, JELLO_HEIGHT, JELLO_RADIUS, 1, color);
      });
      GlStateManager.popMatrix();
   }

   private void drawJelloForeground(HudNotification entry, float originX, float originY,
                                    float chosenScale, float width) {
      float show = NeoPalette.clamp(entry.getShow(), 0.0F, 1.0F);
      if (show <= 0.001F) {
         return;
      }
      float slice = -(1.0F - show) * JELLO_ENTER_OFFSET * chosenScale;
      float textWidth = Math.max(0.0F, width - JELLO_TEXT_OFFSET);
      String title = this.fitJelloText(entry.getPlainTitle(), 16.0F, textWidth);
      String message = entry.getPlainDescription();
      message = message == null || message.isEmpty() ? "" : this.fitJelloText(message, 14.0F, textWidth);
      GlStateManager.pushMatrix();
      GlStateManager.translate(originX + slice, originY, 0.0F);
      GlStateManager.scale(chosenScale, chosenScale, 1.0F);
      this.drawJelloIcon(entry, show);
      JelloBounceText.beginBatch();
      JelloBounceText.draw(title, 54.0F, 7.0F, JELLO_FONT, 16.0F,
         NeoPalette.withAlpha(0xFFFFFFFF, show), true);
      if (!message.isEmpty()) {
         JelloBounceText.draw(message, 54.0F, 25.0F, JELLO_FONT, 14.0F,
            NeoPalette.withAlpha(0xFFCBD1E3, show), true);
      }
      JelloBounceText.endBatch();
      GlStateManager.popMatrix();
   }

   private void drawJelloIcon(HudNotification entry, float alpha) {
      String message = entry.getPlainDescription();
      boolean enabled = message != null && (message.equalsIgnoreCase("enabled") || message.equalsIgnoreCase("toggled"));
      boolean disabled = message != null && message.equalsIgnoreCase("disabled");
      float iconLeft = 7.0F;
      float iconTop = 7.0F;
      if (enabled || disabled) {
         this.drawJelloTexture(JELLO_TOGGLE, iconLeft + 11.0F, iconTop + 15.0F, 18, 10, 72, 40, alpha);
         float knobCenterX = iconLeft + JELLO_ICON_SIZE * (enabled ? 0.62F : 0.38F);
         float knobCenterY = iconTop + JELLO_ICON_SIZE / 2.0F;
         RenderUtil.drawRoundedRect(knobCenterX - 5.0F, knobCenterY - 5.0F,
            knobCenterX + 5.0F, knobCenterY + 5.0F, 5.0F, 1,
            NeoPalette.withAlpha(0xFFFFFFFF, alpha));
         return;
      }

      if (entry.getLevel() == NotificationLevel.SUCCESS) {
         this.drawJelloTexture(JELLO_SUCCESS, iconLeft + 11.5F, iconTop + 14.0F, 17, 12, 68, 48, alpha);
      } else if (entry.getLevel() == NotificationLevel.ERROR) {
         this.drawJelloTexture(JELLO_ERROR, iconLeft + 13.0F, iconTop + 14.0F, 14, 12, 56, 48, alpha);
      } else {
         this.drawJelloTexture(JELLO_INFO, iconLeft + 16.5F, iconTop + 11.5F, 7, 17, 28, 68, alpha);
      }
   }

   private void drawJelloTexture(ResourceLocation texture, float x, float y, int destinationWidth,
                                 int destinationHeight, int sourceWidth, int sourceHeight, float alpha) {
      GlStateManager.enableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.color(1.0F, 1.0F, 1.0F, alpha);
      mc.getTextureManager().bindTexture(texture);
      int oldMin = GL11.glGetTexParameteri(3553, 10241);
      int oldMag = GL11.glGetTexParameteri(3553, 10240);
      GL11.glTexParameteri(3553, 10241, 9729);
      GL11.glTexParameteri(3553, 10240, 9729);
      Gui.drawScaledCustomSizeModalRect(Math.round(x), Math.round(y), 0.0F, 0.0F, sourceWidth, sourceHeight,
         destinationWidth, destinationHeight, (float)sourceWidth, (float)sourceHeight);
      GL11.glTexParameteri(3553, 10241, oldMin);
      GL11.glTexParameteri(3553, 10240, oldMag);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private String fitJelloText(String text, float fontSize, float maxWidth) {
      if (text == null || JelloBounceText.width(text, JELLO_FONT, fontSize) <= maxWidth) {
         return text == null ? "" : text;
      }
      String suffix = "...";
      int low = 0;
      int high = text.length();
      while (low < high) {
         int middle = (low + high + 1) >>> 1;
         String candidate = text.substring(0, middle) + suffix;
         if (JelloBounceText.width(candidate, JELLO_FONT, fontSize) <= maxWidth) {
            low = middle;
         } else {
            high = middle - 1;
         }
      }
      return text.substring(0, Math.max(0, low)) + suffix;
   }

   // ------------------------------------------------------------------ //
   // NeoRaven Classic / LiquidWave styles
   // ------------------------------------------------------------------ //

   private void drawNeoStyle(List<HudNotification> drawn, ScaledResolution resolution, boolean guiLayer, boolean wave) {
      float width = 130.0F;
      for (HudNotification entry : drawn) {
         String title = entry.getPlainTitle();
         String description = entry.getPlainDescription();
         float textWidth = NeoTypeface.TITLE.width(title);
         if (this.subtitle.getValue() && description != null) {
            textWidth = Math.max(textWidth, (wave ? NeoTypeface.WAVE_SUBTITLE : NeoTypeface.SUBTITLE).width(description));
         }
         width = Math.max(width, 45.0F + textWidth);
      }
      width = Math.min(width, 240.0F);
      float height = drawn.size() * NEO_HEIGHT + Math.max(0, drawn.size() - 1) * NEO_GAP;
      float chosenScale = Math.min((float)this.scale.getValue(), Math.min(
         Math.max(1, resolution.getScaledWidth() - 20) / width,
         Math.max(1, resolution.getScaledHeight() - 20) / height
      ));
      float renderedWidth = width * chosenScale;
      float renderedHeight = height * chosenScale;
      float x = NEO_MARGIN + Math.max(0.0F, resolution.getScaledWidth() - renderedWidth - 20.0F)
         * NeoPalette.clamp((float)this.positionX.getValue(), 0.0F, 100.0F) / 100.0F;
      float y = NEO_MARGIN + Math.max(0.0F, resolution.getScaledHeight() - renderedHeight - 20.0F)
         * NeoPalette.clamp((float)this.positionY.getValue(), 0.0F, 100.0F) / 100.0F;
      boolean bottom = this.positionY.getValue() > 50.0F;
      for (int i = 0; i < drawn.size(); i++) {
         int index = bottom ? drawn.size() - 1 - i : i;
         this.drawNeoBackground(drawn.get(i), x, y, chosenScale, width, index * (NEO_HEIGHT + NEO_GAP), wave, guiLayer);
      }
      if (guiLayer) {
         BlurShadowManager.flushRenderQueues(resolution, true);
      }
      for (int i = 0; i < drawn.size(); i++) {
         int index = bottom ? drawn.size() - 1 - i : i;
         this.drawNeoForeground(drawn.get(i), x, y, chosenScale, width, index * (NEO_HEIGHT + NEO_GAP), wave);
      }
   }

   private void drawNeoBackground(HudNotification entry, float originX, float originY, float chosenScale, float width,
                                 float top, boolean wave, boolean guiLayer) {
      float show = NeoPalette.clamp(entry.getShow(), 0.0F, 1.0F);
      if (show <= 0.001F) {
         return;
      }
      float radius = wave ? Math.min(width, NEO_HEIGHT) / 2.0F : NEO_RADIUS;
      int surface = NeoPalette.SURFACE_CONTAINER_HIGH;
      final int normalBackground = NeoPalette.withAlpha(surface, (this.useBlur() ? 0.84F : 1.0F) * show);
      final int maskBackground = NeoPalette.withAlpha(surface, 255);
      GlStateManager.pushMatrix();
      GlStateManager.translate(originX + (1.0F - show) * 14.0F, originY + top, 0.0F);
      GlStateManager.scale(chosenScale, chosenScale, 1.0F);
      BlurShadowManager.enableOneShotPass(this.useBlur(), this.useShadow(guiLayer));
      BlurShadowManager.submitRenderTask(false, renderPass -> {
         int color = renderPass == ShaderRenderPass.NONE ? normalBackground : maskBackground;
         RenderUtil.drawRoundedRect(0.0F, 0.0F, width, NEO_HEIGHT, radius, 1, color);
      });
      GlStateManager.popMatrix();
   }

   private void drawNeoForeground(HudNotification entry, float originX, float originY, float chosenScale, float width,
                                  float top, boolean wave) {
      float show = NeoPalette.clamp(entry.getShow(), 0.0F, 1.0F);
      if (show <= 0.001F) {
         return;
      }
      int accent = entry.getAccent() == null ? entry.getLevel().getNeoColor() : entry.getAccent();
      float progress = entry.getHold() <= 0.0F ? 0.0F
         : NeoPalette.clamp(entry.getRemaining() / entry.getHold(), 0.0F, 1.0F);
      GlStateManager.pushMatrix();
      GlStateManager.translate(originX + (1.0F - show) * 14.0F, originY + top, 0.0F);
      GlStateManager.scale(chosenScale, chosenScale, 1.0F);
      if (wave) {
         float fillWidth = width * progress;
         if (fillWidth > 0.5F) {
            int fill = NeoPalette.mix(NeoPalette.SURFACE_CONTAINER_HIGH, this.waveColor.getColorInt((byte)0), 0.58F);
            float fillX = width - fillWidth;
            float fillRadius = Math.min(NEO_HEIGHT / 2.0F, fillWidth / 2.0F);
            RenderUtil.drawRoundedRect(fillX, 0.0F, width, NEO_HEIGHT, fillRadius, 1, NeoPalette.withAlpha(fill, show));
         }
      }
      NeoTypeface.drawIcon(entry.getLevel().getIcon(), 18.0F, 17.0F, 16.0F, NeoPalette.withAlpha(accent, show));
      String plainTitle = entry.getPlainTitle();
      String plainDescription = entry.getPlainDescription();
      boolean hasSubtitle = this.subtitle.getValue() && plainDescription != null;
      String title = NeoTypeface.TITLE.truncate(plainTitle, width - 45.0F);
      NeoTypeface.TITLE.draw(title, 35.0F, hasSubtitle ? 11.5F : 17.0F, NeoPalette.withAlpha(NeoPalette.ON_SURFACE, show));
      if (hasSubtitle) {
         NeoTypeface.Style font = wave ? NeoTypeface.WAVE_SUBTITLE : NeoTypeface.SUBTITLE;
         String message = font.truncate(plainDescription, width - 45.0F);
         font.draw(message, 35.0F, wave ? 23.0F : 21.5F, NeoPalette.withAlpha(NeoPalette.ON_SURFACE_VARIANT, show));
      }
      if (!wave && this.progressBar.getValue() && entry.getHold() > 0.0F) {
         RenderUtil.drawRoundedRect(10.0F, 29.0F, 10.0F + (width - 20.0F) * progress, 31.0F, 1.0F, 1,
            NeoPalette.withAlpha(accent, 0.85F * show));
      }
      GlStateManager.popMatrix();
   }

   private void beginUi() {
      GlStateManager.disableLighting();
      GlStateManager.disableFog();
      GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
      GlStateManager.enableTexture2D();
      GlStateManager.disableTexture2D();
      GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
      GL11.glTexEnvi(8960, 8704, 8448);
      GlStateManager.disableBlend();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.disableAlpha();
      GlStateManager.disableDepth();
      GlStateManager.shadeModel(7425);
   }

   private void endUi() {
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GlStateManager.resetColor();
      GlStateManager.shadeModel(7424);
      GlStateManager.disableTexture2D();
      GlStateManager.enableTexture2D();
      GlStateManager.disableDepth();
      GlStateManager.enableDepth();
      GlStateManager.depthMask(true);
      GlStateManager.depthFunc(515);
      GlStateManager.disableAlpha();
      GlStateManager.enableAlpha();
      GlStateManager.alphaFunc(516, 0.1F);
      GlStateManager.disableBlend();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
   }

   private static final class DefaultGeometry {
      final float x;
      final float y;
      final int width;

      DefaultGeometry(float x, float y, int width) {
         this.x = x;
         this.y = y;
         this.width = width;
      }
   }

   private static final class OldGeometry {
      final String title;
      final String status;
      final boolean positive;
      final int x;
      final int y;
      final int startX;
      final int width;
      final int height;

      OldGeometry(String title, String status, boolean positive, int x, int y, int startX, int width, int height) {
         this.title = title;
         this.status = status;
         this.positive = positive;
         this.x = x;
         this.y = y;
         this.startX = startX;
         this.width = width;
         this.height = height;
      }
   }
}
