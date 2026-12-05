package net.augustus.utils;

/**
 * Compatibility stub for the removed server-penalty guard.
 *
 * The original implementation swapped the RNG or disabled rotations when a
 * remote timestamp or chat command requested it. The offline client has no
 * remote authority, so the guard is permanently inactive.
 */
public final class AntiSamplerGuard {
   private AntiSamplerGuard() {
   }

   public static void clearAll() {
   }

   public static boolean isGuardActive(int level) {
      return false;
   }

   public static void activateGuard(int level) {
   }
}
