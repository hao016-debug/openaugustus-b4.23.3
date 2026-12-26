package net.augustus.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.concurrent.Callable;
import net.augustus.Augustus;
import net.augustus.modules.Module;

public final class ModuleControlService {
   private static final long MAIN_THREAD_TIMEOUT_MS = 5000L;

   private ModuleControlService() {
   }

   public static JsonObject listModules(final String category, final String query) {
      return call(new Callable<JsonObject>() {
         @Override
         public JsonObject call() {
            return ModuleSchemaService.listModules(category, query);
         }
      });
   }

   public static JsonObject getModuleSchema(final String moduleId) {
      return call(new Callable<JsonObject>() {
         @Override
         public JsonObject call() {
            return ModuleSchemaService.snapshot(moduleId).schema;
         }
      });
   }

   public static JsonObject planModulePatch(
      final String moduleId, final String baseRevision, final String scope, final JsonArray changes
   ) {
      return call(new Callable<JsonObject>() {
         @Override
         public JsonObject call() {
            return ModulePatchService.plan(moduleId, baseRevision, scope, changes);
         }
      });
   }

   public static JsonObject commitModulePatch(final String planId) {
      return call(new Callable<JsonObject>() {
         @Override
         public JsonObject call() {
            return ModulePatchService.commit(planId);
         }
      });
   }

   public static JsonObject setModuleEnabled(final String moduleId, final boolean enabled) {
      return call(new Callable<JsonObject>() {
         @Override
         public JsonObject call() {
            Module module = ModuleSchemaService.requireModule(moduleId);
            boolean oldValue = module.isToggled();
            if (oldValue != enabled) {
               module.setToggled(enabled);
            }
            JsonObject result = new JsonObject();
            result.addProperty("ok", true);
            result.addProperty("module_id", module.getName());
            result.addProperty("old_value", oldValue);
            result.addProperty("new_value", module.isToggled());
            return result;
         }
      });
   }

   public static JsonObject saveSettings() {
      return call(new Callable<JsonObject>() {
         @Override
         public JsonObject call() {
            boolean saved = Augustus.getInstance().getConfigManager().moduleSettingsConfig.save();
            JsonObject result = new JsonObject();
            result.addProperty("ok", saved);
            if (!saved) {
               result.addProperty("error", "SAVE_FAILED");
               result.addProperty("message", "Automatic Modules_Settings.json could not be saved");
            } else {
               result.addProperty("file", "augustus/settings/Modules_Settings.json");
            }
            return result;
         }
      });
   }

   private static JsonObject call(Callable<JsonObject> task) {
      return MinecraftExecutor.call(task, MAIN_THREAD_TIMEOUT_MS);
   }
}
