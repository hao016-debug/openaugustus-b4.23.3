package net.augustus.render;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.augustus.font.DynamicFontUtil;
import net.augustus.font.FontManager;
import net.augustus.settings.StringValue;
import net.augustus.utils.file.ClientFileUtil;

/**
 * Font selector bridge for JelloBounce-style modules. It reuses the same
 * built-in font names and custom-font folder convention as ArrayList/NameTags,
 * while keeping private DynamicFontUtil instances so font sizes of different
 * modules do not interfere with each other.
 */
public final class JelloBounceFont {
   public static final String MINECRAFT = "Minecraft";
   private static final Map<String, String> BUILTIN_RESOURCES = new LinkedHashMap<String, String>();
   private static final Map<String, DynamicFontUtil> RUNTIME_FONTS = new HashMap<String, DynamicFontUtil>();

   static {
      BUILTIN_RESOURCES.put(MINECRAFT, null);
      BUILTIN_RESOURCES.put("Verdana", "verdana.ttf");
      BUILTIN_RESOURCES.put("Arial", "arial.ttf");
      BUILTIN_RESOURCES.put("Roboto", "roboto.ttf");
      BUILTIN_RESOURCES.put("Comfortaa", "comfortaa.ttf");
      BUILTIN_RESOURCES.put("Esp", "esp.ttf");
      BUILTIN_RESOURCES.put("GoldBil", "goldbill-xsextrabold.ttf");
      BUILTIN_RESOURCES.put("Jello", "jello.ttf");
      BUILTIN_RESOURCES.put("ProductSans", "productsans.ttf");
      BUILTIN_RESOURCES.put("MuseoSans", "museosans.ttf");
      BUILTIN_RESOURCES.put("Borel", "borel.ttf");
      BUILTIN_RESOURCES.put("Rubik", "rubik.ttf");
      BUILTIN_RESOURCES.put("RubikBold", "rubik-bold.ttf");
      BUILTIN_RESOURCES.put("Tahoma", "tahoma.ttf");
      BUILTIN_RESOURCES.put("TahomaBold", "tahoma-bold.ttf");
      BUILTIN_RESOURCES.put("GoogleSans", "googlesansflex_9pt-medium.ttf");
      BUILTIN_RESOURCES.put("MiSans", "misans-medium.ttf");
      BUILTIN_RESOURCES.put("SFPro", "sfprodisplay-medium.ttf");
   }

   private JelloBounceFont() {
   }

   public static String[] builtInOptions() {
      return BUILTIN_RESOURCES.keySet().toArray(new String[0]);
   }

   public static void refreshOptions(StringValue setting) {
      if (setting == null) {
         return;
      }

      HashSet<String> options = new HashSet<String>(Arrays.asList(setting.getOptions()));
      options.addAll(BUILTIN_RESOURCES.keySet());
      options.addAll(FontManager.customDynamicFonts.keySet());
      List<String> sorted = new ArrayList<String>(options);
      Collections.sort(sorted);
      setting.setOptions(sorted.toArray(new String[0]));
   }

   public static DynamicFontUtil getDynamicFont(String fontName) {
      if (fontName == null || fontName.equals(MINECRAFT)) {
         return null;
      }

      if (RUNTIME_FONTS.containsKey(fontName)) {
         return RUNTIME_FONTS.get(fontName);
      }

      try {
         DynamicFontUtil font = null;
         String resource = BUILTIN_RESOURCES.get(fontName);
         if (resource != null) {
            font = new DynamicFontUtil("jello-" + fontName, resource, 28, 1);
         } else {
            File file = FontManager.customFontFiles.get(fontName);
            if (file != null) {
               font = new DynamicFontUtil("jello-custom-" + fontName, file, 28, 1);
            }
         }

         if (font != null) {
            RUNTIME_FONTS.put(fontName, font);
         }
         return font;
      } catch (Throwable ignored) {
         return null;
      }
   }

   public static void openFolder() {
      ClientFileUtil.openFolder(FontManager.CLIENT_DATA_DIR + File.separator + "fonts");
   }
}
