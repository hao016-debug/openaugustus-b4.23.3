package net.augustus.render.optimization;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

public final class SkyColorCache {
   private static final float ANGLE_STEP = 1.0F / 2048.0F;
   private static World cachedWorld;
   private static Vec3 cachedColor;
   private static long cachedPosition = Long.MIN_VALUE;
   private static int cachedAngle = Integer.MIN_VALUE;
   private static int cachedWeather = Integer.MIN_VALUE;
   private static int cachedLightning = Integer.MIN_VALUE;

   private SkyColorCache() {
   }

   public static Vec3 get(World world, Entity entity, float celestialAngle, float rainStrength, float thunderStrength, int lightning) {
      if (!RenderOptimizationState.isCacheSkyColorEnabled()) {
         return null;
      }

      long position = positionKey(entity);
      int angle = (int)(celestialAngle / ANGLE_STEP);
      int weather = Float.floatToRawIntBits(rainStrength) * 31 + Float.floatToRawIntBits(thunderStrength);
      if (world == cachedWorld
         && cachedColor != null
         && position == cachedPosition
         && angle == cachedAngle
         && weather == cachedWeather
         && lightning == cachedLightning) {
         return cachedColor;
      }

      cachedWorld = world;
      cachedPosition = position;
      cachedAngle = angle;
      cachedWeather = weather;
      cachedLightning = lightning;
      cachedColor = null;
      return null;
   }

   public static Vec3 put(World world, Entity entity, float celestialAngle, float rainStrength, float thunderStrength, int lightning, Vec3 color) {
      if (RenderOptimizationState.isCacheSkyColorEnabled()) {
         cachedWorld = world;
         cachedPosition = positionKey(entity);
         cachedAngle = (int)(celestialAngle / ANGLE_STEP);
         cachedWeather = Float.floatToRawIntBits(rainStrength) * 31 + Float.floatToRawIntBits(thunderStrength);
         cachedLightning = lightning;
         cachedColor = color;
      }
      return color;
   }

   public static void reset() {
      cachedWorld = null;
      cachedColor = null;
      cachedPosition = Long.MIN_VALUE;
      cachedAngle = Integer.MIN_VALUE;
      cachedWeather = Integer.MIN_VALUE;
      cachedLightning = Integer.MIN_VALUE;
   }

   private static long positionKey(Entity entity) {
      long x = MathHelper.floor_double(entity.posX) & 0x3FFFFFFL;
      long y = MathHelper.floor_double(entity.posY) & 0xFFFL;
      long z = MathHelper.floor_double(entity.posZ) & 0x3FFFFFFL;
      return x << 38 | y << 26 | z;
   }
}
