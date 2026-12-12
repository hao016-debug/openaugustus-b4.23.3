package net.augustus.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

public final class ConfigSchemaMigration {
   private static final Map<String, Map<String, String>> SETTING_RENAMES = new HashMap<>();
   private static final Map<String, Map<String, Boolean>> BOOLEAN_OVERRIDES = new HashMap<>();

   static {
      renameSetting("KillAura", "TimerRangeV2Fix", "TimerRangeFix");
      forceBoolean("Particles", "M_C", true);
      forceBoolean("PointerESP", "M_C", true);
   }

   private ConfigSchemaMigration() {
   }

   private static void renameSetting(String moduleName, String oldName, String newName) {
      SETTING_RENAMES.computeIfAbsent(moduleName, ignored -> new HashMap<>()).put(oldName, newName);
   }

   private static void forceBoolean(String moduleName, String settingName, boolean value) {
      BOOLEAN_OVERRIDES.computeIfAbsent(moduleName, ignored -> new HashMap<>()).put(settingName, value);
   }

   public static boolean migrate(JsonObject root) {
      JsonObject modules = root;
      JsonElement configuration = root.get("Configuration");
      if (configuration != null && configuration.isJsonObject()) {
         modules = configuration.getAsJsonObject();
      }

      boolean changed = false;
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

      for (Map.Entry<String, Map<String, Boolean>> moduleEntry : BOOLEAN_OVERRIDES.entrySet()) {
         JsonElement moduleElement = modules.get(moduleEntry.getKey());
         if (moduleElement == null || !moduleElement.isJsonObject()) {
            continue;
         }

         JsonObject module = moduleElement.getAsJsonObject();
         for (Map.Entry<String, Boolean> override : moduleEntry.getValue().entrySet()) {
            JsonElement current = module.get(override.getKey());
            if (current == null || !current.isJsonPrimitive() || current.getAsBoolean() != override.getValue()) {
               module.addProperty(override.getKey(), override.getValue());
               changed = true;
            }
         }
      }

      return changed;
   }
}
