package net.augustus.modules.render;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.augustus.events.EventAttackEntity;
import net.augustus.events.EventLoadWorld;
import net.augustus.events.listeners.AttackEntityListener;
import net.augustus.events.listeners.LoadWorldListener;
import net.augustus.events.listeners.RenderListener;
import net.augustus.events.listeners.TickListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.render.RenderUtil;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.Setting;
import net.augustus.utils.render.ColorUtil;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockLiquid;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.BlockPos;
import org.lwjgl.opengl.GL11;

public class Particles extends Module implements AttackEntityListener, TickListener, RenderListener, LoadWorldListener {
   private static final int MAX_PARTICLES = 100;
   private final DoubleValue amount;
   private final BooleanValue physics;
   private final ColorSetting color;
   private final List<ParticlePoint> particles = new ArrayList<>();
   private EntityLivingBase target;

   public Particles() {
      super("Particles", "TrefferPartikel", new Color(255, 85, 170), Categorys.RENDER);
      this.amount = new DoubleValue(this, "Amount", 10.0, 1.0, 20.0, 0);
      this.physics = new BooleanValue(this, "Physics", true);
      this.color = new ColorSetting(this, "Color", new Color(255, 85, 170, 180)).withRainbowDefault(true);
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
      this.particles.clear();
      this.target = null;
   }

   @Override
   public void onDisable() {
      this.particles.clear();
      this.target = null;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)1);
      this.toggleEventSubscription((byte)40);
      this.toggleEventSubscription((byte)32);
      this.toggleEventSubscription((byte)17);
   }

   @Override
   public void onAttackEntity(EventAttackEntity event) {
      if (event.getTarget() instanceof EntityLivingBase) {
         this.target = (EntityLivingBase)event.getTarget();
      }
   }

   @Override
   public void onTick2() {
      if (this.target == null || mc.thePlayer == null || mc.theWorld == null) {
         return;
      }

      if (this.target.hurtTime >= 9 && mc.thePlayer.getDistance(this.target.posX, this.target.posY, this.target.posZ) < 10.0) {
         for (int i = 0; i < (int)this.amount.getValue(); i++) {
            if (this.particles.size() >= MAX_PARTICLES) {
               this.particles.remove(0);
            }

            this.particles.add(
               new ParticlePoint(
                  this.target.posX + (Math.random() - 0.5) * 0.5,
                  this.target.posY + Math.random() + 0.5,
                  this.target.posZ + (Math.random() - 0.5) * 0.5
               )
            );
         }

         this.target = null;
      }
   }

   @Override
   public void onLoadWorld(EventLoadWorld event) {
      this.particles.clear();
      this.target = null;
   }

   @Override
   public void onRender(float partialTicks) {
      if (this.particles.isEmpty() || mc.thePlayer == null || mc.theWorld == null) {
         return;
      }

      for (ParticlePoint particle : this.particles) {
         if (this.physics.getValue()) {
            particle.update();
         } else {
            particle.updateWithoutPhysics();
         }
      }

      Iterator<ParticlePoint> iterator = this.particles.iterator();
      while (iterator.hasNext()) {
         ParticlePoint particle = iterator.next();
         if (mc.thePlayer.getDistanceSq(particle.x, particle.y, particle.z) > 500.0) {
            iterator.remove();
         }
      }

      RenderUtil.begin3DRender();
      try {
         for (int i = 0; i < this.particles.size(); i++) {
            ParticlePoint particle = this.particles.get(i);
            double distance = mc.thePlayer.getDistance(particle.x, particle.y, particle.z);
            int segments = Math.min(350, 10 + (int)(distance * 4.0));
            int particleColor = this.color.getColorInt(i);
            GlStateManager.pushMatrix();
            GlStateManager.translate(
               particle.x - mc.getRenderManager().getRenderPosX(),
               particle.y - mc.getRenderManager().getRenderPosY(),
               particle.z - mc.getRenderManager().getRenderPosZ()
            );
            GlStateManager.scale(-0.04F, -0.04F, -0.04F);
            GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(
               mc.getRenderManager().playerViewX, mc.gameSettings.thirdPersonView == 2 ? -1.0F : 1.0F, 0.0F, 0.0F
            );
            RenderUtil.setGlColorWithAlpha(particleColor, ColorUtil.getAlphaFloat(particleColor));
            drawCircle(0.7F, segments);
            if (distance < 4.0) {
               RenderUtil.setGlColorWithAlpha(ColorUtil.withAlpha(particleColor, 50), 50.0F / 255.0F);
               drawCircle(1.4F, segments);
            }
            if (distance < 20.0) {
               RenderUtil.setGlColorWithAlpha(ColorUtil.withAlpha(particleColor, 30), 30.0F / 255.0F);
               drawCircle(2.3F, segments);
            }
            GlStateManager.popMatrix();
         }
      } finally {
         RenderUtil.end3DRender();
      }
   }

   private static void drawCircle(float radius, int segments) {
      GL11.glBegin(GL11.GL_TRIANGLE_FAN);
      GL11.glVertex2f(0.0F, 0.0F);
      for (int i = 0; i <= segments; i++) {
         double angle = (double)i * Math.PI * 2.0 / (double)segments;
         GL11.glVertex2f((float)Math.cos(angle) * radius, (float)Math.sin(angle) * radius);
      }
      GL11.glEnd();
   }

   private static final class ParticlePoint {
      private double x;
      private double y;
      private double z;
      private double motionX;
      private double motionY;
      private double motionZ;

      private ParticlePoint(double x, double y, double z) {
         this.x = x;
         this.y = y;
         this.z = z;
         this.motionX = (Math.random() * 2.5 - 1.25) * 0.04;
         this.motionY = (Math.random() * 0.5 - 0.2) * 0.04;
         this.motionZ = (Math.random() * 2.5 - 1.25) * 0.04;
      }

      private void update() {
         if (!isPassable(getBlock(this.x, this.y, this.z + this.motionZ))) {
            this.motionZ *= -0.8;
         }
         if (!isPassable(getBlock(this.x, this.y + this.motionY, this.z))) {
            this.motionX *= 0.99F;
            this.motionZ *= 0.99F;
            this.motionY *= -0.5;
         }
         if (!isPassable(getBlock(this.x + this.motionX, this.y, this.z))) {
            this.motionX *= -0.8;
         }
         this.updateWithoutPhysics();
      }

      private void updateWithoutPhysics() {
         this.x += this.motionX;
         this.y += this.motionY;
         this.z += this.motionZ;
         this.motionX *= 0.998F;
         this.motionY -= 0.000031;
         this.motionZ *= 0.998F;
      }

      private static Block getBlock(double x, double y, double z) {
         return mc.theWorld.getBlockState(new BlockPos(x, y, z)).getBlock();
      }

      private static boolean isPassable(Block block) {
         return block instanceof BlockAir || block instanceof BlockBush || block instanceof BlockLiquid;
      }
   }
}
