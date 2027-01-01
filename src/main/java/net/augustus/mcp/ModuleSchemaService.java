package net.augustus.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.augustus.Augustus;
import net.augustus.modules.Module;
import net.augustus.modules.ModuleRegistry;
import net.augustus.settings.Setting;
import net.augustus.settings.SettingGroup;

public final class ModuleSchemaService {
   public static final class Snapshot {
      public final Module module;
      public final JsonObject schema;
      public final Map<String, Setting> settings;
      public final String schemaRevision;
      public final String stateRevision;

      Snapshot(Module module, JsonObject schema, Map<String, Setting> settings, String schemaRevision, String stateRevision) {
         this.module = module;
         this.schema = schema;
         this.settings = settings;
         this.schemaRevision = schemaRevision;
         this.stateRevision = stateRevision;
      }
   }

   private ModuleSchemaService() {
   }

   public static JsonObject listModules(String category, String query) {
      ModuleRegistry registry = Augustus.getInstance().getModuleRegistry();
      JsonArray items = new JsonArray();
      String wantedCategory = category == null || category.isEmpty() ? "ALL" : category.toUpperCase(Locale.ROOT);
      String wantedQuery = query == null ? "" : query.toLowerCase(Locale.ROOT);
      for (Object value : registry.getModules()) {
         Module module = (Module)value;
         String moduleCategory = module.getCategorys().name();
         if (!wantedCategory.equals("ALL") && !moduleCategory.equals(wantedCategory)) {
            continue;
         }
         String searchable = (module.getName() + " " + module.getName2() + " " + moduleCategory).toLowerCase(Locale.ROOT);
         if (!wantedQuery.isEmpty() && !searchable.contains(wantedQuery)) {
            continue;
         }
         JsonObject item = new JsonObject();
         item.addProperty("module_id", module.getName());
         item.addProperty("label", module.getName2());
         item.addProperty("category", moduleCategory);
         item.addProperty("enabled", module.isToggled());
         item.addProperty("hidden", module.isHiddenInGui());
         items.add(item);
      }
      JsonObject result = new JsonObject();
      result.addProperty("ok", true);
      result.add("items", items);
      return result;
   }

   public static Module requireModule(String moduleId) {
      Module module = Augustus.getInstance().getModuleManager().getModuleByName(moduleId);
      if (module == null) {
         throw new McpException("MODULE_NOT_FOUND", "Unknown module_id: " + moduleId);
      }
      return module;
   }

   public static Snapshot snapshot(String moduleId) {
      Module module = requireModule(moduleId);
      LinkedHashMap<String, Setting> settings = new LinkedHashMap<>();
      JsonArray items = new JsonArray();
      int[] coverage = new int[3]; // total, supported, unsupported
      collect(module, module.getSettings(), module.getName(), settings, items, coverage);

      JsonObject schema = new JsonObject();
      schema.addProperty("ok", true);
      schema.addProperty("module_id", module.getName());
      schema.addProperty("label", module.getName2());
      schema.addProperty("category", module.getCategorys().name());
      schema.addProperty("description", module.getDescription());
      schema.addProperty("enabled", module.isToggled());
      schema.add("module_state", moduleState(module));
      JsonObject coverageJson = new JsonObject();
      coverageJson.addProperty("total", coverage[0]);
      coverageJson.addProperty("supported", coverage[1]);
      coverageJson.addProperty("unsupported", coverage[2]);
      schema.add("coverage", coverageJson);
      schema.add("settings", items);

      String schemaRevision = digest(schemaStructure(items));
      String stateRevision = digest(stateMaterial(module, items));
      schema.addProperty("schema_revision", schemaRevision);
      schema.addProperty("state_revision", stateRevision);
      return new Snapshot(module, schema, settings, schemaRevision, stateRevision);
   }

   private static JsonObject moduleState(Module module) {
      JsonObject state = new JsonObject();
      state.addProperty("enabled", module.isToggled());
      state.addProperty("key_code", module.getKeyCode());
      state.addProperty("load_from_config", module.isLoadFromConfig());
      return state;
   }

   private static void collect(
      Module module, List<?> children, String prefix, Map<String, Setting> settings,
      JsonArray items, int[] coverage
   ) {
      for (Object value : children) {
         if (!(value instanceof Setting)) {
            continue;
         }
         Setting setting = (Setting)value;
         String id = prefix + "/" + setting.getName();
         if (settings.containsKey(id)) {
            throw new McpException("DUPLICATE_SETTING_ID", "Duplicate setting path: " + id);
         }
         settings.put(id, setting);
         String type = SettingAdapterRegistry.typeOf(setting);
         JsonObject item = new JsonObject();
         item.addProperty("id", id);
         item.addProperty("setting_id", id);
         item.addProperty("key", setting.getName());
         item.addProperty("label", setting.getDisplayName());
         item.addProperty("type", type);
         item.add("value", SettingAdapterRegistry.read(setting));
         item.addProperty("writable", SettingAdapterRegistry.isWritable(setting));
         item.addProperty("visible_now", setting.isVisible());
         item.addProperty("description", setting.getDescription());
         item.addProperty("visual_only", setting.isVisualOnly());
         SettingAdapterRegistry.describe(setting, item);
         items.add(item);

         if (!type.equals("group") && !type.equals("action")) {
            coverage[0]++;
            if (type.startsWith("unsupported:") || !SettingAdapterRegistry.isWritable(setting)) {
               coverage[2]++;
            } else {
               coverage[1]++;
            }
         }
         if (setting instanceof SettingGroup) {
            SettingGroup group = (SettingGroup)setting;
            if (!group.isModuleBranch()) {
               collect(module, group.getChildren(), id, settings, items, coverage);
            }
         }
      }
   }

   private static JsonArray schemaStructure(JsonArray items) {
      JsonArray structure = new JsonArray();
      for (JsonElement element : items) {
         JsonObject item = element.getAsJsonObject();
         JsonObject key = new JsonObject();
         key.addProperty("id", item.get("id").getAsString());
         key.addProperty("type", item.get("type").getAsString());
         key.addProperty("writable", item.get("writable").getAsBoolean());
         if (item.has("options")) {
            key.add("options", item.get("options"));
         }
         structure.add(key);
      }
      return structure;
   }

   private static JsonObject stateMaterial(Module module, JsonArray items) {
      JsonObject state = new JsonObject();
      state.addProperty("enabled", module.isToggled());
      JsonArray values = new JsonArray();
      for (JsonElement element : items) {
         JsonObject item = element.getAsJsonObject();
         if (item.get("type").getAsString().equals("group")) {
            continue;
         }
         JsonObject pair = new JsonObject();
         pair.addProperty("id", item.get("id").getAsString());
         pair.add("value", item.get("value"));
         values.add(pair);
      }
      state.add("values", values);
      return state;
   }

   private static String digest(JsonElement element) {
      try {
         MessageDigest digest = MessageDigest.getInstance("SHA-256");
         byte[] hash = digest.digest(element.toString().getBytes(StandardCharsets.UTF_8));
         StringBuilder builder = new StringBuilder();
         for (int i = 0; i < 12; i++) {
            builder.append(String.format("%02x", hash[i] & 255));
         }
         return builder.toString();
      } catch (Exception e) {
         throw new McpException("INTERNAL_ERROR", "Unable to hash module revision", e);
      }
   }
}
