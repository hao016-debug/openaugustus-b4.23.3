package net.augustus.ui.notifications.neo;

/** Removes Minecraft formatting codes before the Material font measures/draws text. */
public final class NeoText {
   private NeoText() {
   }

   public static String strip(String text) {
      if (text == null || text.isEmpty()) {
         return "";
      }
      StringBuilder builder = null;
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c == '\u00a7') {
            if (builder == null) {
               builder = new StringBuilder(text.length());
               builder.append(text, 0, i);
            }
            i++;
            continue;
         }
         if (builder != null) {
            builder.append(c);
         }
      }
      return builder == null ? text.trim() : builder.toString().trim();
   }
}
