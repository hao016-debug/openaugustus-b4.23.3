package net.augustus.ui.notifications;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.augustus.Augustus;
import net.augustus.modules.render.Notifications;
import net.augustus.ui.notifications.neo.NeoText;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketThreadUtil;

public class NotificationManager {
   private static final List<HudNotification> ACTIVE_NOTIFICATIONS = new CopyOnWriteArrayList<HudNotification>();

   public static List<HudNotification> getNotifications() {
      return ACTIVE_NOTIFICATIONS;
   }

   public static boolean isEmpty() {
      return ACTIVE_NOTIFICATIONS.isEmpty();
   }

   public static void updateNotifications(float deltaMs) {
      Notifications module = Augustus.getInstance().getModuleManager().notifications;
      if (module == null) {
         return;
      }
      String style = module.style.getSelectedValue();
      float duplicateMs = (float)module.duplicateTime.getValue() * 1000.0F;
      float oldDisplay = (float)module.oldAnimationDuration.getValue();
      for (HudNotification notification : ACTIVE_NOTIFICATIONS) {
         notification.advance(deltaMs, style, duplicateMs);
         if (notification.isExpired(style, oldDisplay)) {
            ACTIVE_NOTIFICATIONS.remove(notification);
         }
      }
      if (isStackLimitedStyle(style)) {
         int maximum = Math.max(1, (int)Math.round(module.maxStack.getValue()));
         while (ACTIVE_NOTIFICATIONS.size() > maximum) {
            ACTIVE_NOTIFICATIONS.remove(0);
         }
      }
   }

   public static void pushNotification(String title, String description, NotificationLevel level) {
      if (!Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
         PacketThreadUtil.runOnMainThreadImmediate(() -> addOrRefresh(title, description, level));
      } else {
         addOrRefresh(title, description, level);
      }
   }

   private static void addOrRefresh(String title, String description, NotificationLevel level) {
      Notifications module = Augustus.getInstance().getModuleManager().notifications;
      if (module == null) {
         return;
      }
      String cleanTitle = title == null ? "Notification" : title;
      String cleanDescription = description;
      if ("Default".equals(module.style.getSelectedValue()) && module.avoidDuplications.getValue()) {
         for (HudNotification notification : ACTIVE_NOTIFICATIONS) {
            if (notification.getTitle().equals(cleanTitle)
               && (notification.getDescription() == null
                  ? cleanDescription == null
                  : notification.getDescription().equals(cleanDescription))) {
               notification.refresh();
               return;
            }
         }
      }
      float hold = (float)module.showDuration.getValue() * 1000.0F;
      ACTIVE_NOTIFICATIONS.add(new HudNotification(cleanTitle, cleanDescription, level, null, hold));
      int maximum = Math.max(1, (int)Math.round(module.maxStack.getValue()));
      if (isStackLimitedStyle(module.style.getSelectedValue())) {
         while (ACTIVE_NOTIFICATIONS.size() > maximum) {
            ACTIVE_NOTIFICATIONS.remove(0);
         }
      }
   }

   private static boolean isStackLimitedStyle(String style) {
      return "Classic".equals(style) || "LiquidWave".equals(style) || "JelloBounce".equals(style);
   }
}
