package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.modules.render.helper.FallingPlayer;
import net.augustus.events.EventLoadWorld;
import net.augustus.events.listeners.LoadWorldListener;
import net.augustus.events.listeners.RenderListener;
import net.augustus.events.listeners.TickListener;
import net.augustus.render.RenderUtil;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;
import org.lwjgl.opengl.GL11;

public class PrevFallPos extends Module implements TickListener, RenderListener, LoadWorldListener {
   private final StringValue mode;
   private final DoubleValue outlineWidth;
   private final DoubleValue fallDistance;
   private final ColorSetting color;
   private BlockPos fallPos;

   public PrevFallPos() {
       super("PrevFallPos", "VorherigeFallPosition", new Color(255, 255, 255), Categorys.RENDER);
      this.mode = new StringValue(this, "Mode", "Box", new String[]{"Box", "OtherBox", "Outline"});
      this.outlineWidth = new DoubleValue(this, "Outline-Width", 3.0, 0.5, 5.0, 1)
         .visibleWhen(() -> this.mode.getSelectedValue().equals("Outline"));
      this.fallDistance = new DoubleValue(this, "FallDist", 1.15, 0.0, 5.0, 2);
      this.color = new ColorSetting(this, "Color", new Color(255, 255, 255, 130));
   }

   @Override
   public void onEnable() {
      this.fallPos = null;
   }

   @Override
   public void onDisable() {
      this.fallPos = null;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
      this.toggleEventSubscription((byte)32);
      this.toggleEventSubscription((byte)17);
   }

   @Override
   public void onLoadWorld(EventLoadWorld event) {
      this.fallPos = null;
   }

   @Override
   public void onTick2() {
      if (mc.thePlayer == null || mc.theWorld == null || mc.thePlayer.onGround) {
         this.fallPos = null;
         return;
      }

      FallingPlayer fallingPlayer = new FallingPlayer(mc.thePlayer);
      BlockPos collision = fallingPlayer.findCollision(60);
      double collisionY = collision == null ? 0.0 : (double)collision.getY();
      this.fallPos = collision != null && Math.abs(collisionY - mc.thePlayer.posY) > this.fallDistance.getValue() + 1.0
         ? new BlockPos(collision)
         : null;
   }

   @Override
   public void onRender(float partialTicks) {
      if (this.fallPos == null || mc.thePlayer == null || mc.theWorld == null) {
         return;
      }

      Block block = mc.theWorld.getBlockState(this.fallPos).getBlock();
      double renderX = mc.getRenderManager().getRenderPosX();
      double renderY = mc.getRenderManager().getRenderPosY();
      double renderZ = mc.getRenderManager().getRenderPosZ();
      AxisAlignedBB box = block.getSelectedBoundingBox(mc.theWorld, this.fallPos)
         .expand(0.002, 0.002, 0.002)
         .offset(-renderX, -renderY, -renderZ);
      String selectedMode = this.mode.getSelectedValue();
      boolean renderFill = !selectedMode.equals("Outline");
      boolean renderOutline = !selectedMode.equals("OtherBox");
      int colorInt = this.color.getColorInt((byte)0);

      RenderUtil.begin3DRender();
      if (renderFill) {
         RenderUtil.setGlColor(colorInt);
         RenderUtil.drawFilledBox(box);
      }
      if (renderOutline) {
         GL11.glLineWidth((float)this.outlineWidth.getValue());
         RenderUtil.setGlColor(colorInt);
         RenderUtil.drawWireframeBox(box);
         GL11.glLineWidth(1.0F);
      }
      RenderUtil.end3DRender();
      RenderUtil.resetGlColorState();
   }
}
