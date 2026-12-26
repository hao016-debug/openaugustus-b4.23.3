package net.augustus.ui.notifications;

import java.awt.Color;

public enum NotificationLevel {
   // Preserve the original Notifications colours for the shared levels.
   INFO(Color.GREEN, "\ue88e", 0xFFBAA0FF),
   SUCCESS(Color.GREEN, "\ue5ca", 0xFFE29BB2),
   WARNING(Color.YELLOW, "\ue002", 0xFFB5AACC),
   ERROR(Color.RED, "\ue001", 0xFFFFB3AA);

private final Color color;
private final String icon;
private final int neoColor;

   public Color getColor() {
      return this.color;
   }

   public String getIcon() {
      return this.icon;
   }

   public int getNeoColor() {
      return this.neoColor;
   }




   private NotificationLevel(Color color2, String str, int n) {
      this.color = color2;
      this.icon = str;
      this.neoColor = n;
   }


}
