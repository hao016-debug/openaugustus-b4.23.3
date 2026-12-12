package net.augustus.modules.modes.targethud;

import java.awt.Color;
import java.util.function.BiFunction;
import net.augustus.Augustus;
import net.augustus.font.FontManager;
import net.augustus.modules.render.TargetHud;
import net.augustus.render.RenderUtil;
import net.augustus.render.StencilUtil;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.SettingGroup;
import net.augustus.settings.StringValue;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.render.ShaderRenderPass;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

public class TenacityTargetHudMode extends AbstractTargetHudMode {
   private static final String[] STYLES = new String[]{
      "Tenacity", "Old Tenacity", "Rise", "Exhibition", "Auto-Dox", "Akrien", "Astolfo", "Novoline"
   };
   private final StringValue style;
   private final ColorSetting accentColor;
   private final ColorSetting textColor;
   private AbstractClientPlayer renderedTarget;

   public TenacityTargetHudMode(TargetHud targetHud, SettingGroup group) {
      super(targetHud, group, "Tenacity", true);
      this.style = new StringValue(targetHud, this.getName() + "Style", "Tenacity", STYLES, group);
      this.style.setDisplayName("Style");
      this.style.withVisibility(this::isSelected);
      this.accentColor = new ColorSetting(targetHud, this.getName() + "AccentColor", new Color(42, 145, 222), group);
      this.accentColor.setDisplayName("AccentColor");
      this.accentColor.withVisibility(this::isSelected);
      this.textColor = new ColorSetting(targetHud, this.getName() + "TextColor", new Color(255, 255, 255), group);
      this.textColor.setDisplayName("TextColor");
      this.textColor.withVisibility(this::isSelected);
   }

   @Override
   public double getScale() {
      return Math.max(1.5, super.getScale());
   }

   public static BiFunction factory() {
      return (module, group) -> new TenacityTargetHudMode((TargetHud)module, (SettingGroup)group);
   }

   @Override
   public int getHalfWidth() {
      switch (this.style.getSelectedValue()) {
         case "Old Tenacity":
            return 73;
         case "Rise":
         case "Exhibition":
            return 76;
         case "Auto-Dox":
            return 90;
         case "Akrien":
            return 62;
         case "Astolfo":
            return 63;
         case "Novoline":
            return 65;
         default:
            return 78;
      }
   }

   @Override
   public int getHalfHeight() {
      switch (this.style.getSelectedValue()) {
         case "Old Tenacity":
            return 19;
         case "Exhibition":
            return 23;
         case "Auto-Dox":
            return 40;
         case "Novoline":
            return 17;
         default:
            return 25;
      }
   }

   @Override
   public void drawHudContent(AbstractClientPlayer player, NetworkPlayerInfo playerInfo, ScaledResolution sr) {
      this.updateHealthAnimation(player, this.getPlayerHealth(player));
      BlurShadowSettings settings = ((TargetHud)this.parentModule).blurShadowSettings;
      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(true, pass -> this.drawBackground(player, pass));
      this.drawContent(player, playerInfo);
   }

   private void drawBackground(AbstractClientPlayer player, ShaderRenderPass pass) {
      BlurShadowSettings settings = ((TargetHud)this.parentModule).blurShadowSettings;
      int width = this.getHalfWidth() * 2;
      int height = this.getHalfHeight() * 2;
      String selected = this.style.getSelectedValue();
      int accent = settings.resolvePassColor(pass, this.accentColor.getColorInt((byte)0));
      int background;

      if (selected.equals("Auto-Dox")) {
         background = settings.resolvePassColor(pass, new Color(212, 203, 178, 235).getRGB());
         RenderUtil.drawRoundedRect(-this.getHalfWidth(), -this.getHalfHeight(), this.getHalfWidth(), this.getHalfHeight(), 3.0F, 1, background);
         return;
      }

      if (selected.equals("Exhibition")) {
         int darkest = settings.resolvePassColor(pass, new Color(10, 10, 10, 245).getRGB());
         int middle = settings.resolvePassColor(pass, new Color(22, 22, 22, 245).getRGB());
         int light = settings.resolvePassColor(pass, new Color(44, 44, 44, 245).getRGB());
         RenderUtil.drawRoundedRect(-this.getHalfWidth() - 3, -this.getHalfHeight() - 3, this.getHalfWidth() + 3, this.getHalfHeight() + 3, 2.0F, 1, darkest);
         RenderUtil.drawRoundedRect(-this.getHalfWidth() - 1, -this.getHalfHeight() - 1, this.getHalfWidth() + 1, this.getHalfHeight() + 1, 1.0F, 1, light);
         RenderUtil.drawRoundedRect(-this.getHalfWidth(), -this.getHalfHeight(), this.getHalfWidth(), this.getHalfHeight(), 1.0F, 1, middle);
         return;
      }

      if (selected.equals("Tenacity") || selected.equals("Astolfo") || selected.equals("Rise")) {
         background = settings.resolvePassColor(pass, ColorUtil.withAlpha(accent, selected.equals("Rise") ? 120 : 170));
      } else if (selected.equals("Akrien")) {
         background = settings.resolvePassColor(pass, new Color(0, 0, 0, 105).getRGB());
      } else if (selected.equals("Novoline")) {
         RenderUtil.drawRoundedRect(-this.getHalfWidth(), -this.getHalfHeight(), this.getHalfWidth(), this.getHalfHeight(), 1.0F, 1,
            settings.resolvePassColor(pass, new Color(29, 29, 29, 245).getRGB()));
         background = settings.resolvePassColor(pass, new Color(40, 40, 40, 245).getRGB());
         RenderUtil.drawRoundedRect(-this.getHalfWidth() + 1, -this.getHalfHeight() + 1,
            this.getHalfWidth() - 1, this.getHalfHeight() - 1, 1.0F, 1, background);
         return;
      } else {
         background = settings.resolvePassColor(pass, new Color(20, 18, 18, 100).getRGB());
      }

      RenderUtil.drawRoundedRect(-this.getHalfWidth(), -this.getHalfHeight(), this.getHalfWidth(), this.getHalfHeight(),
         selected.equals("Old Tenacity") ? 4.0F : 6.0F, 1, background);
   }

   private void drawContent(AbstractClientPlayer player, NetworkPlayerInfo info) {
      this.renderedTarget = player;
      switch (this.style.getSelectedValue()) {
         case "Old Tenacity":
            this.drawOldTenacity(player, info);
            break;
         case "Rise":
            this.drawRise(player, info);
            break;
         case "Exhibition":
            this.drawExhibition(player, info);
            break;
         case "Auto-Dox":
            this.drawAutoDox(player, info);
            break;
         case "Akrien":
            this.drawAkrien(player, info);
            break;
         case "Astolfo":
            this.drawAstolfo(player, info);
            break;
         case "Novoline":
            this.drawNovoline(player, info);
            break;
         default:
            this.drawTenacity(player, info);
      }
   }

   private void drawTenacity(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int accent = this.accentColor.getColorInt((byte)0);
      int text = this.textColor.getColorInt((byte)0);
      int width = this.getHalfWidth() * 2;
      this.drawCircularHead(info.getLocationSkin(), player, -this.getHalfWidth() + 10, -19, 38);
      this.drawCenteredName(player, 10, -10, text);
      int healthWidth = width - 68;
      this.drawHealthBar(-this.getHalfWidth() + 58, 2, healthWidth, 4, accent, new Color(0, 0, 0, 80).getRGB());
      String value = String.format("%.0f%% - %.0fm", this.getHealthPercent(player) * 100.0F, player.getDistanceToEntity(mc.thePlayer));
      this.drawCenteredSmallText(value, 10, 10, text);
   }

   private void drawOldTenacity(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int accent = this.accentColor.getColorInt((byte)0);
      int text = this.textColor.getColorInt((byte)0);
      int width = this.getHalfWidth() * 2;
      this.drawPlayerHead(info.getLocationSkin(), player, this.isUpsideDownPlayer(player), -this.getHalfWidth() + 3, -16, 31);
      FontManager.rubikBold32.drawString(player.getName(), -this.getHalfWidth() + 39, -14, text);
      float health = this.getHealthPercent(player);
      int healthWidth = width - 44;
      this.drawHealthBar(-this.getHalfWidth() + 39, this.getHalfHeight() - 12, healthWidth, 3, accent, new Color(0, 0, 0, 110).getRGB());
      this.drawSmallText((int)(health * 100.0F) + "%", -this.getHalfWidth() + 39 + Math.max(1, (int)(healthWidth * health)) - 15,
         this.getHalfHeight() - 21, text);
   }

   private void drawRise(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int accent = this.accentColor.getColorInt((byte)0);
      int text = this.textColor.getColorInt((byte)0);
      int width = this.getHalfWidth() * 2;
      int headOffset = (int)(Math.min(8, player.hurtTime * 0.35F));
      this.drawPlayerHead(info.getLocationSkin(), player, this.isUpsideDownPlayer(player),
         -this.getHalfWidth() + 5 + headOffset / 2, -20 + headOffset / 2, 30 - headOffset);
      FontManager.rubikBold32.drawString("Name: " + player.getName(), -this.getHalfWidth() + 40, -14, text);
      this.drawSmallText("Distance: " + String.format("%.1f", player.getDistanceToEntity(mc.thePlayer)) + "  Hurt: " + player.hurtTime,
         -this.getHalfWidth() + 40, -1, text);
      float health = this.getHealthPercent(player);
      this.drawHealthBar(-this.getHalfWidth() + 5, this.getHalfHeight() - 10, width - 28, 5, accent, new Color(0, 0, 0, 110).getRGB());
      this.drawSmallText(String.format("%.1f", player.getCurrentHealth() + player.getAbsorptionAmount()),
         -this.getHalfWidth() + 7 + (int)((width - 28) * health), this.getHalfHeight() - 21, text);
   }

   private void drawExhibition(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int text = this.textColor.getColorInt((byte)0);
      int width = this.getHalfWidth() * 2;
      int size = this.getHalfHeight() * 2 - 6;
      this.drawPlayerHead(info.getLocationSkin(), player, this.isUpsideDownPlayer(player), -this.getHalfWidth() + 3, -this.getHalfHeight() + 3, size);
      FontManager.rubikBold32.drawString(player.getName(), -this.getHalfWidth() + 8 + size, -17, text);
      float health = this.getHealthPercent(player);
      int barX = -this.getHalfWidth() + 8 + size;
      int barWidth = width - (size + 12);
      this.drawHealthBar(barX, -8, barWidth, 5, this.getHealthColor(health), new Color(10, 10, 10, 255).getRGB());
      for (int i = 1; i < 11; i++) {
         int x = barX + (int)((float)barWidth / 11.0F * (float)i);
         Gui.drawRect(x, -8, x + 1, -3, new Color(10, 10, 10, 255).getRGB());
      }
      this.drawSmallText(
         "HP: " + String.format("%.1f", player.getCurrentHealth() + player.getAbsorptionAmount())
            + " | Dist: " + String.format("%.1f", player.getDistanceToEntity(mc.thePlayer)),
         barX, 2, text
      );
      this.drawEquipment(player, barX + 26, 9, 2);
   }

   private void drawAutoDox(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int blue = new Color(40, 40, 160).getRGB();
      int red = new Color(220, 75, 60).getRGB();
      int black = new Color(40, 40, 80).getRGB();
      int license = player.getUniqueID().hashCode() & 0x7FFFFFFF;
      Gui.drawRect(-this.getHalfWidth() + 5, -this.getHalfHeight() + 5, -this.getHalfWidth() + 50, this.getHalfHeight() - 15,
         new Color(152, 210, 224).getRGB());
      this.drawPlayerHead(info.getLocationSkin(), player, this.isUpsideDownPlayer(player), -this.getHalfWidth() + 8, -26, 39);
      this.drawSmallText("USA  DRIVER LICENSE", -this.getHalfWidth() + 56, -this.getHalfHeight() + 5, blue);
      this.drawSmallText("DL " + String.format("%08d", license), -this.getHalfWidth() + 56, -18, red);
      this.drawSmallText("EXP " + String.format("%04d/%02d/%02d", 2026 + license % 4, 1 + license % 12, 1 + license % 27),
         -this.getHalfWidth() + 56, -8, red);
      this.drawSmallText("FN " + player.getName(), -this.getHalfWidth() + 56, 2, black);
      this.drawSmallText("DOB " + String.format("%02d/%02d/%04d", 1 + (license >> 4) % 12, 1 + (license >> 8) % 27,
         1980 + (license >> 12) % 25), -this.getHalfWidth() + 56, 12, black);
      this.drawHealthBar(-this.getHalfWidth() + 5, this.getHalfHeight() - 9, this.getHalfWidth() * 2 - 10, 5,
         blue, new Color(40, 40, 80, 130).getRGB());
   }

   private void drawAkrien(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int text = this.textColor.getColorInt((byte)0);
      int width = this.getHalfWidth() * 2;
      this.drawPlayerHead(info.getLocationSkin(), player, this.isUpsideDownPlayer(player), -this.getHalfWidth() + 3, -17, 28);
      FontManager.rubikBold32.drawString(player.getName(), -this.getHalfWidth() + 31, -16, text);
      this.drawSmallText("Health: " + String.format("%.1f", player.getCurrentHealth()), -this.getHalfWidth() + 31, -5, text);
      this.drawSmallText("Distance: " + String.format("%.1fm", player.getDistanceToEntity(mc.thePlayer)), -this.getHalfWidth() + 31, 4, text);
      float health = this.getHealthPercent(player);
      this.drawHealthBar(-this.getHalfWidth() + 3, this.getHalfHeight() - 9, width - 8, 3,
         0xFF8EFFC1, new Color(0, 0, 0, 80).getRGB());
      float armor = MathHelper.clamp_float(player.getTotalArmorValue() / 20.0F, 0.0F, 1.0F);
      this.drawHealthBar(-this.getHalfWidth() + 3, this.getHalfHeight() - 4, width - 8, 3,
         0xFF39D5FF, new Color(0, 0, 0, 80).getRGB());
   }

   private void drawAstolfo(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int accent = this.accentColor.getColorInt((byte)0);
      int width = this.getHalfWidth() * 2;
      RenderUtil.setGlColor(Color.WHITE.getRGB());
      GuiInventory.drawEntityOnScreen(-this.getHalfWidth() + 17, this.getHalfHeight() - 5, 18,
         player.rotationYaw, player.rotationPitch, player);
      mc.fontRendererObj.drawStringWithShadow(player.getName(), -this.getHalfWidth() + 34, -21, Color.WHITE.getRGB());
      this.drawSmallText(String.format("%.1f \u2764", player.getCurrentHealth()), -this.getHalfWidth() + 34, -10, accent);
      float health = this.getHealthPercent(player);
      this.drawHealthBar(-this.getHalfWidth() + 34, this.getHalfHeight() - 12, width - 38, 7, accent, new Color(0, 0, 0, 120).getRGB());
   }

   private void drawNovoline(AbstractClientPlayer player, NetworkPlayerInfo info) {
      int accent = this.accentColor.getColorInt((byte)0);
      int text = this.textColor.getColorInt((byte)0);
      this.drawPlayerHead(info.getLocationSkin(), player, this.isUpsideDownPlayer(player), -this.getHalfWidth() + 4, -14, 28);
      FontManager.rubikBold32.drawString(player.getName(), -this.getHalfWidth() + 34, -12, text);
      this.drawHealthBar(-this.getHalfWidth() + 34, 2, this.getHalfWidth() * 2 - 47, 10, accent, new Color(39, 30, 29).getRGB());
      this.drawCenteredSmallText((int)(this.getHealthPercent(player) * 100.0F) + "%", 10, 4, text);
   }

   private void drawHealthBar(int x, int y, int width, int height, int color, int background) {
      float health = this.getHealthPercent(this.renderedTarget);
      this.healthAnimation.setBounds(0.0F, 0.0F, width * health, 0.0F);
      int animated = Math.max(0, Math.round(this.healthAnimation.updateX()));
      Gui.drawRect(x, y, x + width, y + height, background);
      Gui.drawRect(x, y, x + Math.min(width, animated), y + height, color);
   }

   private float getHealthPercent(AbstractClientPlayer player) {
      if (player == null) {
         return 0.0F;
      }

      float max = player.getMaxHealth() + player.getAbsorptionAmount();
      return max <= 0.0F ? 0.0F : MathHelper.clamp_float((player.getCurrentHealth() + player.getAbsorptionAmount()) / max, 0.0F, 1.0F);
   }

   private int getHealthColor(float health) {
      if (health > 0.5F) {
         return ColorUtil.lerpRgb(new Color(255, 255, 10).getRGB(), new Color(10, 255, 10).getRGB(), (health - 0.5F) / 0.5F);
      }
      return ColorUtil.lerpRgb(new Color(255, 10, 10).getRGB(), new Color(255, 255, 10).getRGB(), health * 2.0F);
   }

   private void drawCircularHead(ResourceLocation skin, AbstractClientPlayer player, int x, int y, int size) {
      StencilUtil.initStencilToWrite();
      StencilUtil.beginStencilWrite();
      RenderUtil.drawRoundedRect2(x, y, x + size, y + size, size / 2.0F, 1, Color.WHITE);
      StencilUtil.readStencilBuffer(1);
      this.drawPlayerHead(skin, player, this.isUpsideDownPlayer(player), x, y, size);
      StencilUtil.uninitStencilBuffer();
   }

   private void drawCenteredName(AbstractClientPlayer player, int xOffset, int y, int color) {
      int width = (int)FontManager.rubikBold32.getStringWidth(player.getName());
      FontManager.rubikBold32.drawString(player.getName(), xOffset - width / 2, y, color);
   }

   private void drawCenteredSmallText(String text, int xOffset, int y, int color) {
      int width = mc.fontRendererObj.getStringWidth(text);
      this.drawSmallText(text, xOffset - width / 2, y, color);
   }

   private void drawSmallText(String text, int x, int y, int color) {
      GlStateManager.pushMatrix();
      GlStateManager.scale(1.25F, 1.25F, 1.0F);
      mc.fontRendererObj.drawStringWithShadow(text, x / 1.25F, y / 1.25F, color);
      GlStateManager.popMatrix();
   }

   private void drawEquipment(AbstractClientPlayer player, int x, int y, int scale) {
      GlStateManager.pushMatrix();
      GlStateManager.scale((float)scale, (float)scale, 1.0F);
      RenderHelper.enableGUIStandardItemLighting();
      int itemX = x / scale;
      int itemY = y / scale;
      for (int i = 3; i >= 0; i--) {
         ItemStack armor = player.getCurrentArmor(i);
         if (armor != null) {
            RenderUtil.renderItemIntoGuiElevated(armor, itemX, itemY, false);
         }
         itemX += 9;
      }
      if (player.getHeldItem() != null) {
         RenderUtil.renderItemIntoGuiElevated(player.getHeldItem(), itemX, itemY, false);
      }
      RenderHelper.disableStandardItemLighting();
      GlStateManager.popMatrix();
   }
}
