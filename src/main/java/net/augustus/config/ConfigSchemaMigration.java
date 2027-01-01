package net.augustus.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

public final class ConfigSchemaMigration {
   private static final Map<String, Map<String, String>> SETTING_RENAMES = new HashMap<>();

   static {
      renameSetting("KillAura", "TimerRangeV2Fix", "TimerRangeFix");
   }

   private ConfigSchemaMigration() {
   }

   private static void renameSetting(String moduleName, String oldName, String newName) {
      SETTING_RENAMES.computeIfAbsent(moduleName, ignored -> new HashMap<>()).put(oldName, newName);
   }

   public static boolean migrate(JsonObject root) {
      JsonObject modules = root;
      JsonElement configuration = root.get("Configuration");
      if (configuration != null && configuration.isJsonObject()) {
         modules = configuration.getAsJsonObject();
      }

      boolean changed = false;
      changed |= migrateLegacyHudModule(modules);
      for (Map.Entry<String, Map<String, String>> moduleEntry : SETTING_RENAMES.entrySet()) {
         JsonElement moduleElement = modules.get(moduleEntry.getKey());
         if (moduleElement == null || !moduleElement.isJsonObject()) {
            continue;
         }

         JsonObject module = moduleElement.getAsJsonObject();
         for (Map.Entry<String, String> rename : moduleEntry.getValue().entrySet()) {
            JsonElement legacyValue = module.get(rename.getKey());
            if (legacyValue != null) {
               if (!module.has(rename.getValue())) {
                  module.add(rename.getValue(), legacyValue.deepCopy());
               }

               module.remove(rename.getKey());
               changed = true;
            }
         }
      }

      changed |= migrateLegacyOldNotification(modules);

      return changed;
   }

   /** Moves the old image/watermark HUD node to ImageHUD while freeing HUD for the container. */
   private static boolean migrateLegacyHudModule(JsonObject modules) {
      JsonElement legacyElement = modules.get("HUD");
      if (legacyElement == null || !legacyElement.isJsonObject()) {
         return false;
      }

      JsonObject legacy = legacyElement.getAsJsonObject();
      if (!looksLikeImageHud(legacy)) {
         return false;
      }

      JsonElement existingElement = modules.get("ImageHUD");
      JsonObject target;
      if (existingElement != null && existingElement.isJsonObject()) {
         target = existingElement.getAsJsonObject();
         for (Map.Entry<String, JsonElement> entry : legacy.entrySet()) {
            if (!target.has(entry.getKey())) {
               target.add(entry.getKey(), entry.getValue().deepCopy());
            }
         }
      } else {
         modules.add("ImageHUD", legacy.deepCopy());
      }
      modules.remove("HUD");
      return true;
   }

   private static boolean looksLikeImageHud(JsonObject module) {
      return module.has("Mode")
         || module.has("CustomImage")
         || module.has("NewFontSize")
         || module.has("RoundedBackGround")
         || module.has("BackGround");
   }

   /**
    * OldNotification is now the Old style of Notifications. Keep its saved Basic
    * layout values when upgrading both automatic settings and named configurations.
    */
   private static boolean migrateLegacyOldNotification(JsonObject modules) {
      JsonElement legacyElement = modules.get("OldNotification");
      if (legacyElement == null || !legacyElement.isJsonObject()) {
         return false;
      }

      JsonObject legacy = legacyElement.getAsJsonObject();
      boolean changed = false;
      JsonObject target;
      JsonElement targetElement = modules.get("Notifications");
      if (targetElement != null && targetElement.isJsonObject()) {
         target = targetElement.getAsJsonObject();
      } else {
         target = new JsonObject();
         modules.add("Notifications", target);
         changed = true;
      }

      String[] sharedNames = new String[]{"Side", "Y", "AnimationTime", "AnimationDuration", "Color"};
      for (String name : sharedNames) {
         JsonElement value = legacy.get(name);
         if (value != null && !target.has(name)) {
            target.add(name, value.deepCopy());
            changed = true;
         }
      }

      if (!target.has("Style") && legacy.has("M_T") && legacy.get("M_T").isJsonObject()
         && legacy.getAsJsonObject("M_T").has("B")
         && legacy.getAsJsonObject("M_T").get("B").getAsBoolean()) {
         JsonObject style = new JsonObject();
         style.addProperty("S", "Old");
         target.add("Style", style);
         changed = true;
      }

      return changed;
   }
}
