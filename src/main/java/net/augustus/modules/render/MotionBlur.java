package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.events.listeners.TickListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.minecraft.client.shader.Shader;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

public class MotionBlur extends Module implements TickListener {
   public final StringValue mode;
   public final DoubleValue frameMultiplier;
   public final DoubleValue amount;
   private boolean clearAccumulator;
   private boolean shaderOwned;
   private long lastAccumErrorCheck;

   public MotionBlur() {
      super("MotionBlur", "BewegungsUnschärfe", new Color(50, 168, 151), Categorys.RENDER);
      this.mode = (StringValue)new StringValue(this, "Mode", "Default", new String[]{"Default", "Accum"})
         .withChangeListener(this::onModeChanged);
      this.frameMultiplier = (DoubleValue)new DoubleValue(this, "Frame Multiplier", 50.0, 0.0, 100.0, 1)
         .visibleWhen(() -> this.isDefaultMode());
      this.amount = (DoubleValue)new DoubleValue(this, "Amount", 0.5, 0.1, 0.9, 2)
         .visibleWhen(() -> this.isAccumMode());
   }

   @Override
   public void onEnable() {
      this.clearAccumulator = true;
      this.shaderOwned = false;
   }

   @Override
   public void onDisable() {
      this.releaseOwnedShader();
      this.clearAccumulator = true;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
   }

   @Override
   public void onTick() {
      if (!this.isDefaultMode()) {
         this.releaseOwnedShader();
         return;
      }
      try {
         if (mc.entityRenderer.getShaderGroup() == null) {
            mc.entityRenderer.loadShader(new ResourceLocation("minecraft", "shaders/post/motion_blur.json"));
            this.shaderOwned = true;
         }

         float uniform = (float)(1.0 - MathHelper.clamp_double(this.frameMultiplier.getValue() / 100.0, 0.0, 0.99));
         ((Shader)mc.entityRenderer.getShaderGroup().getListShaders().get(0))
            .getShaderManager()
            .getShaderUniform("Phosphor")
            .set(uniform, 0.0F, 0.0F);
      } catch (Exception ignored) {
      }
   }

   public void onUpdateDisplay() {
      if (!this.isToggled() || !this.isAccumMode() || mc.thePlayer == null) {
         return;
      }
      if (this.clearAccumulator) {
         GL11.glClearAccum(0.0F, 0.0F, 0.0F, 0.0F);
         GL11.glClear(512);
         this.clearAccumulator = false;
      }

      float factor = MathHelper.clamp_float((float)this.amount.getValue(), 0.1F, 0.9F);
      GL11.glAccum(259, factor);
      GL11.glAccum(256, 1.0F - factor);
      GL11.glAccum(258, 1.0F);

      long now = System.currentTimeMillis();
      if (now - this.lastAccumErrorCheck >= 1000L) {
         this.lastAccumErrorCheck = now;
         if (GL11.glGetError() == 1282) {
            this.setToggled(false, false);
         }
      }
   }

   private void onModeChanged() {
      this.clearAccumulator = true;
      if (this.isAccumMode()) {
         this.releaseOwnedShader();
      }
   }

   private void releaseOwnedShader() {
      if (this.shaderOwned) {
         mc.entityRenderer.stopUseShader();
         this.shaderOwned = false;
      }
   }

   private boolean isDefaultMode() {
      return this.mode.getSelectedValue().equals("Default");
   }

   private boolean isAccumMode() {
      return this.mode.getSelectedValue().equals("Accum");
   }
}
