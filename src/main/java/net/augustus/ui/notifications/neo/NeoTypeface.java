package net.augustus.ui.notifications.neo;

import net.minecraft.client.renderer.GlStateManager;

/** Material type styles and icon glyphs used by NeoRaven's notification cards. */
public final class NeoTypeface {
   private static final String ROOT = "/assets/augustus/fonts/";
   private static TtfFont medium9;
   private static TtfFont fallback;
   private static TtfFont icons;
   public static final Style TITLE = new Style(11.0F, 14.0F);
   public static final Style SUBTITLE = new Style(8.0F, 10.0F);
   public static final Style WAVE_SUBTITLE = new Style(10.0F, 12.0F);

   private NeoTypeface() {
   }

   private static synchronized void ensureLoaded() {
      if (medium9 == null) {
         medium9 = TtfFont.load(ROOT + "googlesansflex_9pt-medium.ttf", 9.0F);
         fallback = TtfFont.load(ROOT + "misans-medium.ttf", 9.0F, 4.0F, 2048);
         icons = TtfFont.load(ROOT + "materialicons-regular.ttf", 16.0F);
      }
   }

   private static TtfFont medium() {
      ensureLoaded();
      return medium9;
   }

   private static TtfFont fallbackFont() {
      ensureLoaded();
      return fallback;
   }

   private static TtfFont iconFont() {
      ensureLoaded();
      return icons;
   }

   private static TtfFont runFont(TtfFont primary, char c) {
      if (c == ' ' || primary.has(c)) {
         return primary;
      }
      TtfFont cjk = fallbackFont();
      return cjk != null && cjk.has(c) ? cjk : primary;
   }

   public static void drawIcon(String codepoint, float centerX, float centerY, float size, int color) {
      TtfFont font = iconFont();
      float scale = size / font.size();
      float width = font.width(codepoint) * scale;
      GlStateManager.pushMatrix();
      GlStateManager.translate(centerX - width / 2.0F, centerY + scale, 0.0F);
      GlStateManager.scale(scale, scale, 1.0F);
      font.draw(codepoint, color);
      GlStateManager.popMatrix();
   }

   public static final class Style {
      private final float size;
      private final float lineHeight;

      private Style(float size, float lineHeight) {
         this.size = size;
         this.lineHeight = lineHeight;
      }

      private float scale() {
         return this.size / medium().size();
      }

      public float ascent() {
         return medium().ascent() * this.scale();
      }

      public float width(String text) {
         if (text == null || text.isEmpty()) {
            return 0.0F;
         }
         TtfFont primary = medium();
         float total = 0.0F;
         int i = 0;
         while (i < text.length()) {
            TtfFont run = runFont(primary, text.charAt(i));
            int j = i;
            while (j < text.length() && runFont(primary, text.charAt(j)) == run) {
               j++;
            }
            total += run.width(text.substring(i, j)) * (primary.size() / run.size());
            i = j;
         }
         return total * this.scale();
      }

      /** Draws with the same vertical-centre anchor as NeoRaven's UI.text. */
      public void draw(String text, float x, float y, int color) {
         if (text == null || text.isEmpty() || (color >>> 24) == 0) {
            return;
         }
         float baseline = y + this.ascent() / 2.0F - 7.0F * this.scale();
         GlStateManager.pushMatrix();
         GlStateManager.translate(x, baseline, 0.0F);
         float scale = this.scale();
         GlStateManager.scale(scale, scale, 1.0F);
         TtfFont primary = medium();
         float cursor = 0.0F;
         int i = 0;
         while (i < text.length()) {
            TtfFont run = runFont(primary, text.charAt(i));
            int j = i;
            while (j < text.length() && runFont(primary, text.charAt(j)) == run) {
               j++;
            }
            String part = text.substring(i, j);
            float relative = primary.size() / run.size();
            GlStateManager.pushMatrix();
            GlStateManager.translate(cursor, 0.0F, 0.0F);
            if (relative != 1.0F) {
               GlStateManager.scale(relative, relative, 1.0F);
            }
            run.draw(part, color, TtfFont.DRAW_BASELINE / relative);
            GlStateManager.popMatrix();
            cursor += run.width(part) * relative;
            i = j;
         }
         GlStateManager.popMatrix();
      }

      public String truncate(String text, float maxWidth) {
         if (text == null || text.isEmpty()) {
            return text;
         }
         if (this.width(text) <= maxWidth + 0.05F) {
            return text;
         }
         String ellipsis = "...";
         float budget = maxWidth - this.width(ellipsis);
         int low = 0;
         int high = text.length();
         while (low < high) {
            int mid = (low + high + 1) / 2;
            if (this.width(text.substring(0, mid)) <= budget) {
               low = mid;
            } else {
               high = mid - 1;
            }
         }
         return text.substring(0, low) + ellipsis;
      }
   }
}
