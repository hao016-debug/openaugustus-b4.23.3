package net.augustus.font;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.awt.Font;
import java.awt.FontFormatException;
import java.io.File;
import java.io.IOException;

public class DynamicFontUtil extends CustomFontUtil {
   private File fontFile;
   private String resourcePath;
   private final Int2ObjectMap sizedFontCache;
   private int currentFontSize;
   private Font rawFont;

   public DynamicFontUtil(String str, String str2, int n) {
       super(str, FontManager.loadFontResource(str2, n));
      this.sizedFontCache = new Int2ObjectOpenHashMap();
      this.currentFontSize = this.awtFont.getSize();
      this.resourcePath = str2;
      this.preloadFontSizes();
   }

   public DynamicFontUtil(String str, File file, int n, int n2) {
       super(str, FontManager.loadFontFile(file, n), n2);
      this.sizedFontCache = new Int2ObjectOpenHashMap();
      this.currentFontSize = this.awtFont.getSize();
      this.fontFile = file;
   }

   private void preloadFontSizes() {
      Font font = this.getRawFont();
      if (font != null) {
         for (int i = 16; i < 80; i++) {
            this.sizedFontCache.put(i, new UnicodeFontRenderer(FontManager.deriveFontSize(font, i)));
         }
      }
   }

   private Font getRawFont() {
      if (this.rawFont == null) {
         try {
            this.rawFont = this.fontFile != null ? FontManager.loadRawFontFile(this.fontFile) : FontManager.loadRawFontResource(this.resourcePath);
         } catch (FontFormatException | IOException e) {
            e.printStackTrace();
         }
      }

      return this.rawFont;
   }

   public void setFontSize(int n) {
      if (n != this.currentFontSize) {
         UnicodeFontRenderer unicodeFontRenderer2 = (UnicodeFontRenderer)this.sizedFontCache.get(n);
         if (unicodeFontRenderer2 != null) {
            this.unicodeFontRenderer = unicodeFontRenderer2;
         } else {
            Font font = this.getRawFont() != null ? FontManager.deriveFontSize(this.rawFont, n) : null;
            if (font == null) {
               return;
            }

            if (this.scaleOverride == Integer.MAX_VALUE) {
               this.unicodeFontRenderer = new UnicodeFontRenderer(font);
            } else {
               this.unicodeFontRenderer = new UnicodeFontRenderer(font, (float)this.scaleOverride);
            }

            this.sizedFontCache.put(n, this.unicodeFontRenderer);
         }

         this.awtFont = this.unicodeFontRenderer.getAwtFont();
         String str = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqurstuvwxyz1234567890";
         this.fontHeight = (float)this.unicodeFontRenderer.getStringHeight(str);
         this.currentFontSize = this.awtFont.getSize();
      }
   }

   public DynamicFontUtil(String str, String str2, int n, int n2) {
       super(str, FontManager.loadFontResource(str2, n), n2);
      this.sizedFontCache = new Int2ObjectOpenHashMap();
      this.currentFontSize = this.awtFont.getSize();
      this.resourcePath = str2;
   }

}
