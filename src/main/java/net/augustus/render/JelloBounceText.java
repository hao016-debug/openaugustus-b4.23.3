package net.augustus.render;

import java.util.HashMap;
import java.util.Map;
import net.augustus.font.DynamicFontUtil;
import net.augustus.utils.interfaces.MC;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Shared text renderer for JelloBounce-style HUD elements.
 * Metrics are cached because AWT/Slick glyph layout is expensive to repeat every
 * frame (especially while a custom Unicode font is selected). Text is snapped
 * to integer design pixels and rendered with an optional vanilla-style 1px
 * drop shadow.
 */
public final class JelloBounceText implements MC {
   private static final int[] COLOR_CODES = new int[]{
      0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
      0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
   };
   private static final Map<String, Float> WIDTH_CACHE = new HashMap<String, Float>();
   private static final Map<String, Float> HEIGHT_CACHE = new HashMap<String, Float>();
   private static final Map<String, Boolean> DISPLAY_CACHE = new HashMap<String, Boolean>();

   private JelloBounceText() {
   }

   /**
    * Match ArrayList/NameTags rendering: set the text blend state once for the
    * whole text loop instead of toggling blendFuncSeparate around every string.
    */
   public static void beginBatch() {
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
   }

   public static void endBatch() {
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   public static float width(String text, String fontName, float fontSize) {
      if (text == null || text.isEmpty()) {
         return 0.0F;
      }

      int rawSize = rawSize(fontSize);
      String key = fontName + '|' + rawSize + '|' + text;
      Float cached = WIDTH_CACHE.get(key);
      if (cached != null) {
         return cached.floatValue();
      }

      float result;
      DynamicFontUtil font = JelloBounceFont.getDynamicFont(fontName);
      if (font != null && canRenderWithFont(text, font, fontName)) {
         font.setFontSize(rawSize);
         result = font.getStringWidth(stripFormattingCodes(text));
      } else {
         result = mc.fontRendererObj.getStringWidth(text) * minecraftScale(fontSize);
      }
      cachePut(WIDTH_CACHE, key, result);
      return result;
   }

   public static float height(String text, String fontName, float fontSize) {
      int rawSize = rawSize(fontSize);
      String key = fontName + '|' + rawSize + '|' + (text == null ? "" : text);
      Float cached = HEIGHT_CACHE.get(key);
      if (cached != null) {
         return cached.floatValue();
      }

      DynamicFontUtil font = JelloBounceFont.getDynamicFont(fontName);
      float result;
      if (font != null && canRenderWithFont(text, font, fontName)) {
         font.setFontSize(rawSize);
         result = font.getStringHeight("Ag");
      } else {
         result = mc.fontRendererObj.FONT_HEIGHT * minecraftScale(fontSize);
      }
      cachePut(HEIGHT_CACHE, key, result);
      return result;
   }

   public static void draw(String text, float x, float y, String fontName, float fontSize, int color, boolean shadow) {
      if (text == null || text.isEmpty()) {
         return;
      }

      float drawX = Math.round(x);
      float drawY = Math.round(y);
      DynamicFontUtil font = JelloBounceFont.getDynamicFont(fontName);
      if (font != null && canRenderWithFont(text, font, fontName)) {
         String plain = stripFormattingCodes(text);
         int resolvedColor = resolveColor(text, color);
         int rawSize = rawSize(fontSize);
         font.setFontSize(rawSize);
         if (needsExtraGlyphs(plain)) {
            font.ensureGlyphs(plain);
         }
         if (shadow) {
            font.drawString(plain, drawX + 1.0F, drawY + 1.0F, shadowColor(resolvedColor));
         }
         font.drawString(plain, drawX, drawY, resolvedColor);
      } else {
         int scale = minecraftScale(fontSize);
         GlStateManager.pushMatrix();
         GlStateManager.translate(drawX, drawY, 0.0F);
         GlStateManager.scale(scale, scale, 1.0F);
         mc.fontRendererObj.drawString(text, 0, 0, color, shadow);
         GlStateManager.popMatrix();
      }

   }

   private static int rawSize(float fontSize) {
      // Keep the requested visual size integral/even in raw AWT units so the
      // glyph texture is not resampled at a half-pixel scale (the cause of the
      // blurry Hotbar text).
      int visualSize = Math.max(8, Math.round(fontSize));
      return visualSize * 2;
   }

   private static int minecraftScale(float fontSize) {
      int fontHeight = Math.max(1, mc.fontRendererObj.FONT_HEIGHT);
      return Math.max(1, Math.round(fontSize / (float)fontHeight));
   }

   private static void cachePut(Map<String, Float> cache, String key, float value) {
      if (cache.size() > 4096) {
         cache.clear();
      }
      cache.put(key, Float.valueOf(value));
   }

   private static int shadowColor(int color) {
      return (color & 0xFF000000) | ((color & 0xFCFCFC) >> 2);
   }

   private static boolean canRenderWithFont(String text, DynamicFontUtil font, String fontName) {
      if (font.awtFont == null) {
         return false;
      }
      String key = fontName + '|' + text;
      Boolean cached = DISPLAY_CACHE.get(key);
      if (cached != null) {
         return cached.booleanValue();
      }
      String plain = stripFormattingCodes(text);
      boolean result = plain.isEmpty() || font.awtFont.canDisplayUpTo(plain) == -1;
      cachePutBoolean(DISPLAY_CACHE, key, result);
      return result;
   }

   private static boolean needsExtraGlyphs(String plain) {
      for (int i = 0; i < plain.length(); i++) {
         if (plain.charAt(i) > 8303) {
            return true;
         }
      }
      return false;
   }

   private static void cachePutBoolean(Map<String, Boolean> cache, String key, boolean value) {
      if (cache.size() > 4096) {
         cache.clear();
      }
      cache.put(key, Boolean.valueOf(value));
   }

   private static String stripFormattingCodes(String text) {
      if (text == null) {
         return "";
      }
      if (text.indexOf('\u00a7') < 0) {
         return text;
      }

      StringBuilder builder = new StringBuilder(text.length());
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c == '\u00a7' && i + 1 < text.length()) {
            i++;
            continue;
         }
         builder.append(c);
      }
      return builder.toString();
   }

   private static int resolveColor(String text, int defaultColor) {
      int rgb = defaultColor & 0xFFFFFF;
      int alpha = defaultColor & 0xFF000000;
      for (int i = 0; i < text.length() - 1; i++) {
         if (text.charAt(i) != '\u00a7') {
            continue;
         }

         char code = Character.toLowerCase(text.charAt(i + 1));
         if (code >= '0' && code <= '9') {
            rgb = COLOR_CODES[code - '0'];
         } else if (code >= 'a' && code <= 'f') {
            rgb = COLOR_CODES[10 + code - 'a'];
         } else if (code == 'r') {
            rgb = defaultColor & 0xFFFFFF;
         }
         i++;
      }
      return alpha | rgb;
   }
}
