package net.augustus.render.optimization;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.culling.ClippingHelperImpl;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.entity.Entity;

public final class ParticleCulling {
   private static final double PARTICLE_MARGIN = 0.5D;

   private ParticleCulling() {
   }

   public static Frustum createFrustum(Entity camera, float partialTicks) {
      if (!RenderOptimizationState.isParticleCullingEnabled()) {
         return null;
      }

      Frustum frustum = new Frustum(ClippingHelperImpl.getInstance());
      frustum.setPosition(
         camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * (double)partialTicks,
         camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * (double)partialTicks,
         camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * (double)partialTicks
      );
      return frustum;
   }

   public static boolean isVisible(Frustum frustum, EntityFX particle) {
      return frustum == null
         || frustum.isBoxInFrustum(
            particle.posX - PARTICLE_MARGIN,
            particle.posY - PARTICLE_MARGIN,
            particle.posZ - PARTICLE_MARGIN,
            particle.posX + PARTICLE_MARGIN,
            particle.posY + PARTICLE_MARGIN,
            particle.posZ + PARTICLE_MARGIN
         );
   }
}
