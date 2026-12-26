package net.augustus.ui.notifications.neo;

/** Default dark Material 3 palette from NeoRaven's NotificationsModule. */
public final class NeoPalette {
   public static final int PRIMARY = 0xFFBAA0FF;
   public static final int SECONDARY = 0xFFB5AACC;
   public static final int TERTIARY = 0xFFE29BB2;
   public static final int ERROR = 0xFFFFB3AA;
   public static final int SURFACE = 0xFF121016;
   public static final int ON_SURFACE = 0xFFE6E1E7;
   public static final int ON_SURFACE_VARIANT = 0xFFCAC4CF;
   public static final int SURFACE_CONTAINER_HIGH = 0xFF252229;

   private NeoPalette() {
   }

   public static float clamp(float value, float min, float max) {
      return value < min ? min : (value > max ? max : value);
   }

   public static int withAlpha(int argb, float alpha) {
      int value = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
      return argb & 0x00FFFFFF | value << 24;
   }

   public static int withAlpha(int argb, int alpha) {
      int value = Math.max(0, Math.min(255, alpha));
      return argb & 0x00FFFFFF | value << 24;
   }

   public static int scaleAlpha(int argb, float factor) {
      return withAlpha(argb, Math.round((argb >>> 24) * clamp(factor, 0.0F, 1.0F)));
   }

   /** Linear-RGB colour mix matching NeoRaven's Material.mix. */
   public static int mix(int from, int to, float t) {
      float value = clamp(t, 0.0F, 1.0F);
      double[] a = linearRgb(from);
      double[] b = linearRgb(to);
      int r = srgbChannel(a[0] + (b[0] - a[0]) * value);
      int g = srgbChannel(a[1] + (b[1] - a[1]) * value);
      int bl = srgbChannel(a[2] + (b[2] - a[2]) * value);
      int al = Math.round((from >>> 24) + ((to >>> 24) - (from >>> 24)) * value);
      return withAlpha(r << 16 | g << 8 | bl, al);
   }

   private static double linearize(int channel) {
      double v = channel / 255.0;
      return v <= 0.040449936 ? v / 12.92 * 100.0 : Math.pow((v + 0.055) / 1.055, 2.4) * 100.0;
   }

   private static int srgbChannel(double linear) {
      double v = linear / 100.0;
      double srgb = v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 0.4166666666666667) - 0.055;
      return Math.max(0, Math.min(255, (int)Math.round(srgb * 255.0)));
   }

   private static double[] linearRgb(int argb) {
      double r = linearize(argb >> 16 & 0xFF);
      double g = linearize(argb >> 8 & 0xFF);
      double b = linearize(argb & 0xFF);
      return new double[]{
         0.41233895 * r + 0.35762064 * g + 0.18051042 * b,
         0.2126 * r + 0.7152 * g + 0.0722 * b,
         0.01932141 * r + 0.11916382 * g + 0.95034478 * b
      };
   }
}
