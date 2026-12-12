package net.augustus.modules.render.helper;

import net.augustus.utils.interfaces.MC;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

public final class FallingPlayer implements MC {
   private double x;
   private double y;
   private double z;
   private double motionX;
   private double motionY;
   private double motionZ;
   private final float yaw;
   private float strafe;
   private float forward;
   private final float jumpMovementFactor;

   public FallingPlayer(EntityPlayer player) {
      this(
         player.posX,
         player.posY,
         player.posZ,
         player.motionX,
         player.motionY,
         player.motionZ,
         player.rotationYaw,
         player.moveStrafing,
         player.moveForward,
         player.jumpMovementFactor
      );
   }

   private FallingPlayer(
      double x,
      double y,
      double z,
      double motionX,
      double motionY,
      double motionZ,
      float yaw,
      float strafe,
      float forward,
      float jumpMovementFactor
   ) {
      this.x = x;
      this.y = y;
      this.z = z;
      this.motionX = motionX;
      this.motionY = motionY;
      this.motionZ = motionZ;
      this.yaw = yaw;
      this.strafe = strafe;
      this.forward = forward;
      this.jumpMovementFactor = jumpMovementFactor;
   }

   public BlockPos findCollision(int ticks) {
      if (mc.thePlayer == null || mc.theWorld == null) {
         return null;
      }

      for (int i = 0; i < ticks; i++) {
         Vec3 start = new Vec3(this.x, this.y, this.z);
         this.calculateForTick();
         Vec3 end = new Vec3(this.x, this.y, this.z);
         double halfWidth = (double)(mc.thePlayer.width / 2.0F);
         double halfHalfWidth = halfWidth / 2.0;

         BlockPos hit = this.rayTrace(start, end);
         if (hit == null) {
            hit = this.rayTrace(start.addVector(halfWidth, 0.0, halfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(-halfWidth, 0.0, halfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(halfWidth, 0.0, -halfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(-halfWidth, 0.0, -halfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(halfWidth, 0.0, halfHalfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(-halfWidth, 0.0, halfHalfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(halfHalfWidth, 0.0, halfWidth), end);
         }
         if (hit == null) {
            hit = this.rayTrace(start.addVector(halfHalfWidth, 0.0, -halfWidth), end);
         }

         if (hit != null) {
            return hit;
         }
      }

      return null;
   }

   private void calculateForTick() {
      float strafe = this.strafe * 0.98F;
      float forward = this.forward * 0.98F;
      float movement = strafe * strafe + forward * forward;

      if (movement >= 1.0E-4F) {
         movement = MathHelper.sqrt_float(movement);
         if (movement < 1.0F) {
            movement = 1.0F;
         }

         float fixedJumpFactor = this.jumpMovementFactor;
         if (mc.thePlayer.isSprinting()) {
            fixedJumpFactor *= 1.3F;
         }

         movement = fixedJumpFactor / movement;
         strafe *= movement;
         forward *= movement;
         float sin = MathHelper.sin(this.yaw * (float)Math.PI / 180.0F);
         float cos = MathHelper.cos(this.yaw * (float)Math.PI / 180.0F);
         this.motionX += (double)(strafe * cos - forward * sin);
         this.motionZ += (double)(forward * cos + strafe * sin);
      }

      this.motionY -= 0.08;
      this.motionY *= 0.98F;
      this.x += this.motionX;
      this.y += this.motionY;
      this.z += this.motionZ;
      this.motionX *= 0.91F;
      this.motionZ *= 0.91F;
   }

   private BlockPos rayTrace(Vec3 start, Vec3 end) {
      MovingObjectPosition result = mc.theWorld.rayTraceBlocks(
         start.xCoord,
         start.yCoord,
         start.zCoord,
         end.xCoord,
         end.yCoord,
         end.zCoord,
         true
      );
      return result != null && result.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK && result.sideHit == EnumFacing.UP
         ? result.getBlockPos()
         : null;
   }
}
