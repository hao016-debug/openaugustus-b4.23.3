package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.events.listeners.RenderListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.render.RenderUtil;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.Setting;
import net.augustus.settings.StringValue;
import net.augustus.settings.TargetSelectionSettings;
import net.augustus.utils.combat.TargetFilterPresets;
import net.augustus.utils.render.ColorUtil;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.lwjgl.opengl.GL11;

public class PointerESP extends Module implements RenderListener {
   private final StringValue dimension;
   private final StringValue mode;
   private final DoubleValue lineWidth;
   private final ColorSetting color;
   private final BooleanValue damageColor;
   private final ColorSetting damageColorValue;
   private final BooleanValue smoothDamageColor;
   private final BooleanValue distanceAlpha;
   private final DoubleValue distance;
   private final DoubleValue alphaMin;
   private final DoubleValue arrowSize;
   private final DoubleValue angleSize;
   private final DoubleValue radius;
   private final TargetSelectionSettings entities;

   public PointerESP() {
      super("PointerESP", "RichtungsESP", new Color(255, 179, 72), Categorys.RENDER);
      this.dimension = new StringValue(this, "Dimension", "2D", new String[]{"2D", "3D"});
      this.mode = new StringValue(this, "Mode", "Solid", new String[]{"Solid", "Line", "LoopLine"});
      this.lineWidth = new DoubleValue(this, "LineWidth", 4.0, 1.0, 10.0, 1)
         .visibleWhen(() -> !this.mode.getSelectedValue().equals("Solid"));
      this.color = new ColorSetting(this, "Color", new Color(255, 179, 72, 255));
      this.damageColor = new BooleanValue(this, "DamageColor", true);
      this.damageColorValue = (ColorSetting)new ColorSetting(this, "DamageColorValue", new Color(255, 0, 0, 255))
         .withDisplayName("DamageColor")
         .withVisibility(() -> this.damageColor.getValue());
      this.smoothDamageColor = (BooleanValue)new BooleanValue(this, "SmoothDamageColor", false)
         .withVisibility(() -> this.damageColor.getValue());
      this.distanceAlpha = new BooleanValue(this, "DistanceAlpha", true);
      this.distance = (DoubleValue)new DoubleValue(this, "Distance", 70.0, 1.0, 128.0, 0)
         .visibleWhen(() -> this.distanceAlpha.getValue());
      this.alphaMin = (DoubleValue)new DoubleValue(this, "AlphaMin", 100.0, 0.0, 255.0, 0)
         .visibleWhen(() -> this.distanceAlpha.getValue());
      this.arrowSize = new DoubleValue(this, "ArrowSize", 10.0, 1.0, 30.0, 0);
      this.angleSize = new DoubleValue(this, "AngleSize", 50.0, 10.0, 90.0, 0);
      this.radius = new DoubleValue(this, "Radius", 70.0, 10.0, 100.0, 0);
      this.entities = new TargetSelectionSettings(this, TargetFilterPresets.createRenderFilter()).withTargetsDisplayName("Entities");
      this.enableConfigPersistence();
   }

   private void enableConfigPersistence() {
      this.setLoadFromConfig(true);
      for (Object value : this.getSettings()) {
         ((Setting)value).setVisualOnly(false);
      }
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)32);
   }

   @Override
   public void onRender(float partialTicks, ScaledResolution scaledResolution) {
      if (!this.dimension.getSelectedValue().equals("2D") || mc.thePlayer == null || mc.theWorld == null) {
         return;
      }
      RenderUtil.begin3DRender();
      try {
         GlStateManager.pushMatrix();
         GlStateManager.translate((float)scaledResolution.getScaledWidth() / 2.0F, (float)scaledResolution.getScaledHeight() / 2.0F, 0.0F);
         this.drawPointers(partialTicks);
         GlStateManager.popMatrix();
      } finally {
         RenderUtil.end3DRender();
      }
   }

   @Override
   public void onRender(float partialTicks) {
      if (!this.dimension.getSelectedValue().equals("3D") || mc.thePlayer == null || mc.theWorld == null) {
         return;
      }
      RenderUtil.begin3DRender();
      try {
         GlStateManager.pushMatrix();
         GlStateManager.scale(0.01F, 0.01F, 0.01F);
         GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
         GlStateManager.rotate(180.0F + mc.thePlayer.rotationYaw, 0.0F, 0.0F, 1.0F);
         this.drawPointers(partialTicks);
         GlStateManager.popMatrix();
      } finally {
         RenderUtil.end3DRender();
      }
   }

   private void drawPointers(float partialTicks) {
      boolean lineMode = !this.mode.getSelectedValue().equals("Solid");
      if (lineMode) {
         GL11.glLineWidth((float)this.lineWidth.getValue());
      }
      try {
         double playerPosX = mc.thePlayer.posX + (mc.thePlayer.posX - mc.thePlayer.lastTickPosX) * (double)partialTicks;
         double playerPosZ = mc.thePlayer.posZ + (mc.thePlayer.posZ - mc.thePlayer.lastTickPosZ) * (double)partialTicks;
         double yaw = Math.toRadians((double)mc.thePlayer.rotationYaw);
         double cos = Math.cos(yaw);
         double sin = Math.sin(yaw);
         for (Object value : mc.theWorld.loadedEntityList) {
            Entity entity = (Entity)value;
            if (!(entity instanceof EntityLivingBase) || !this.entities.getTargetFilter().matches(entity)) {
               continue;
            }
            EntityLivingBase living = (EntityLivingBase)entity;
            double entityPosX = living.posX + (living.posX - living.lastTickPosX) * (double)partialTicks;
            double entityPosZ = living.posZ + (living.posZ - living.lastTickPosZ) * (double)partialTicks;
            double offsetX = (entityPosX - playerPosX) * 0.2;
            double offsetZ = (entityPosZ - playerPosZ) * 0.2;
            double rotatedY = -(offsetZ * cos - offsetX * sin);
            double rotatedX = -(offsetX * cos + offsetZ * sin);
            float angle = (float)Math.toDegrees(Math.atan2(rotatedY, rotatedX)) + 90.0F;
            double horizontalDistance = Math.sqrt(
               (playerPosX - entityPosX) * (playerPosX - entityPosX) + (playerPosZ - entityPosZ) * (playerPosZ - entityPosZ)
            );
            int baseColor = this.color.getColorInt(0);
            int renderColor = this.getEntityColor(living, baseColor, partialTicks);
            int alpha = this.getAlpha(baseColor, horizontalDistance);
            RenderUtil.setGlColorWithAlpha(renderColor, (float)alpha / 255.0F);
            GlStateManager.pushMatrix();
            GlStateManager.rotate(angle, 0.0F, 0.0F, 1.0F);
            this.drawArrow();
            GlStateManager.popMatrix();
         }
      } finally {
         if (lineMode) {
            GL11.glLineWidth(1.0F);
         }
      }
   }

   private int getEntityColor(EntityLivingBase entity, int baseColor, float partialTicks) {
      if (entity.hurtTime <= 0 || !this.damageColor.getValue()) {
         return baseColor;
      }
      int damagedColor = this.damageColorValue.getColorInt(0);
      if (!this.smoothDamageColor.getValue()) {
         return damagedColor;
      }
      float hurtPercent = ((float)entity.hurtTime - partialTicks) / 10.0F;
      float mix = Math.abs(hurtPercent - 0.5F) * 2.0F;
      return ColorUtil.lerpRgba(damagedColor, baseColor, mix);
   }

   private int getAlpha(int baseColor, double horizontalDistance) {
      int baseAlpha = ColorUtil.getAlpha(baseColor);
      if (!this.distanceAlpha.getValue()) {
         return baseAlpha;
      }
      double ratio = Math.min(1.0, horizontalDistance / Math.max(1.0, this.distance.getValue()));
      int alpha = (int)((double)baseAlpha - ratio * ((double)baseAlpha - this.alphaMin.getValue()));
      return Math.max(0, Math.min(255, alpha));
   }

   private void drawArrow() {
      double halfAngle = Math.toRadians(this.angleSize.getValue() / 2.0);
      double arrowRadius = -this.radius.getValue();
      double size = this.arrowSize.getValue();
      if (this.mode.getSelectedValue().equals("Solid")) {
         GL11.glBegin(GL11.GL_TRIANGLES);
         GL11.glVertex2f(0.0F, (float)arrowRadius);
         GL11.glVertex2d(Math.sin(-halfAngle) * size, arrowRadius + Math.cos(-halfAngle) * size);
         GL11.glVertex2d(Math.sin(halfAngle) * size, arrowRadius + Math.cos(halfAngle) * size);
         GL11.glEnd();
      } else {
         GL11.glBegin(GL11.GL_LINE_STRIP);
         GL11.glVertex2d(Math.sin(-halfAngle) * size, arrowRadius + Math.cos(-halfAngle) * size);
         GL11.glVertex2f(0.0F, (float)arrowRadius);
         GL11.glVertex2d(Math.sin(halfAngle) * size, arrowRadius + Math.cos(halfAngle) * size);
         if (this.mode.getSelectedValue().equals("LoopLine")) {
            GL11.glVertex2d(Math.sin(-halfAngle) * size, arrowRadius + Math.cos(-halfAngle) * size);
         }
         GL11.glEnd();
      }
   }
}
