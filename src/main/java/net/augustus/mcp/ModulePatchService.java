package net.augustus.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.augustus.settings.Setting;

/** Generates revision-checked plans and applies each plan as a rollback-capable transaction. */
public final class ModulePatchService {
   private static final long PLAN_TTL_MS = 300000L;
   private static final int MAX_PLANS = 100;
   private static final Object LOCK = new Object();
   private static final LinkedHashMap<String, Plan> PLANS = new LinkedHashMap<>();

   private static final class Change {
      final String settingId;
      final String type;
      final JsonElement value;
      final JsonElement oldValue;

      Change(String settingId, String type, JsonElement value, JsonElement oldValue) {
         this.settingId = settingId;
         this.type = type;
         this.value = value;
         this.oldValue = oldValue;
      }
   }

   private static final class Plan {
      final String id = UUID.randomUUID().toString();
      final String moduleId;
      final String baseStateRevision;
      final List<Change> changes;
      final long createdAt = System.currentTimeMillis();

      Plan(String moduleId, String baseStateRevision, List<Change> changes) {
         this.moduleId = moduleId;
         this.baseStateRevision = baseStateRevision;
         this.changes = changes;
      }
   }

   private ModulePatchService() {
   }

   public static JsonObject plan(
      String moduleId, String baseRevision, String scope, JsonArray requestedChanges
   ) {
      try {
         if (scope == null || scope.isEmpty()) {
            scope = "patch";
         }
         if (!scope.equals("patch") && !scope.equals("all_supported")) {
            throw new McpException("INVALID_SCOPE", "scope must be patch or all_supported");
         }
         ModuleSchemaService.Snapshot snapshot = ModuleSchemaService.snapshot(moduleId);
         if (baseRevision != null && !baseRevision.isEmpty() && !baseRevision.equals(snapshot.stateRevision)) {
            throw new McpException("STALE_REVISION", "base_revision does not match current state_revision " + snapshot.stateRevision);
         }

         List<Change> valid = new ArrayList<>();
         JsonArray invalid = new JsonArray();
         JsonArray unsupported = new JsonArray();
         Set<String> supplied = new HashSet<>();
         if (requestedChanges == null) {
            requestedChanges = new JsonArray();
         }
         for (JsonElement element : requestedChanges) {
            JsonObject item = element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
            String settingId = string(item, "setting_id", string(item, "id", ""));
            String type = string(item, "type", "");
            Setting setting = snapshot.settings.get(settingId);
            if (setting == null) {
               invalid.add(issue(settingId, "SETTING_NOT_FOUND", "Unknown setting_id"));
               continue;
            }
            if (!supplied.add(settingId)) {
               invalid.add(issue(settingId, "DUPLICATE_CHANGE", "A setting may appear only once"));
               continue;
            }
            String actualType = SettingAdapterRegistry.typeOf(setting);
            if (!SettingAdapterRegistry.isWritable(setting)) {
               unsupported.add(issue(settingId, actualType, "No writable adapter for this setting"));
               continue;
            }
            try {
               JsonElement normalized = SettingAdapterRegistry.validate(setting, type, item.get("value"));
               valid.add(new Change(settingId, actualType, normalized, SettingAdapterRegistry.read(setting)));
            } catch (McpException e) {
               invalid.add(issue(settingId, e.getCode(), e.getMessage()));
            }
         }

         if (scope.equals("all_supported")) {
            for (Map.Entry<String, Setting> entry : snapshot.settings.entrySet()) {
               Setting setting = entry.getValue();
               if (SettingAdapterRegistry.isWritable(setting) && !supplied.contains(entry.getKey())) {
                  invalid.add(issue(entry.getKey(), "MISSING_REQUIRED_SETTING", "all_supported requires every writable setting"));
               }
            }
         }

         JsonObject response = new JsonObject();
         response.addProperty("ok", true);
         response.addProperty("module_id", snapshot.module.getName());
         response.addProperty("scope", scope);
         response.addProperty("schema_revision", snapshot.schemaRevision);
         response.addProperty("state_revision", snapshot.stateRevision);
         response.add("invalid", invalid);
         response.add("unsupported", unsupported);
         JsonArray previews = new JsonArray();
         for (Change change : valid) {
            JsonObject preview = new JsonObject();
            preview.addProperty("setting_id", change.settingId);
            preview.addProperty("type", change.type);
            preview.add("old_value", change.oldValue);
            preview.add("new_value", change.value);
            previews.add(preview);
         }
         response.add("changes", previews);
         boolean ready = invalid.size() == 0 && (scope.equals("patch") || unsupported.size() == 0);
         response.addProperty("ready", ready);
         if (ready) {
            synchronized (LOCK) {
               prunePlans();
               Plan plan = new Plan(snapshot.module.getName(), snapshot.stateRevision, valid);
               PLANS.put(plan.id, plan);
               response.addProperty("plan_id", plan.id);
               response.addProperty("expires_in_ms", PLAN_TTL_MS);
            }
         } else {
            response.add("plan_id", null);
         }
         return response;
      } catch (McpException e) {
         return error(e);
      }
   }

   public static JsonObject commit(String planId) {
      try {
         Plan plan;
         synchronized (LOCK) {
            prunePlans();
            plan = PLANS.get(planId);
            if (plan == null) {
               throw new McpException("PLAN_NOT_FOUND", "Unknown or expired plan_id");
            }
         }
         ModuleSchemaService.Snapshot snapshot = ModuleSchemaService.snapshot(plan.moduleId);
         if (!snapshot.stateRevision.equals(plan.baseStateRevision)) {
            synchronized (LOCK) {
               PLANS.remove(planId);
            }
            throw new McpException("STALE_REVISION", "Module changed after plan creation");
         }

         List<Change> ordered = new ArrayList<>(plan.changes);
         Collections.sort(ordered, new Comparator<Change>() {
            @Override
            public int compare(Change left, Change right) {
               int leftPriority = left.type.equals("mode") ? 0 : 1;
               int rightPriority = right.type.equals("mode") ? 0 : 1;
               return leftPriority == rightPriority ? left.settingId.compareTo(right.settingId) : leftPriority - rightPriority;
            }
         });

         for (Change change : ordered) {
            Setting setting = snapshot.settings.get(change.settingId);
            if (setting == null || !SettingAdapterRegistry.read(setting).equals(change.oldValue)) {
               synchronized (LOCK) {
                  PLANS.remove(planId);
               }
               throw new McpException("STALE_VALUE", "Setting changed after plan creation: " + change.settingId);
            }
            SettingAdapterRegistry.validate(setting, change.type, change.value);
         }

         synchronized (LOCK) {
            if (PLANS.remove(planId) == null) {
               throw new McpException("PLAN_NOT_FOUND", "Plan was already committed or expired");
            }
         }
         List<Change> applied = new ArrayList<>();
         try {
            for (Change change : ordered) {
               Setting setting = snapshot.settings.get(change.settingId);
               SettingAdapterRegistry.apply(setting, change.value);
               applied.add(change);
            }
         } catch (RuntimeException failure) {
            JsonArray rollbackErrors = new JsonArray();
            for (int i = applied.size() - 1; i >= 0; i--) {
               Change change = applied.get(i);
               try {
                  SettingAdapterRegistry.apply(snapshot.settings.get(change.settingId), change.oldValue);
               } catch (RuntimeException rollbackFailure) {
                  rollbackErrors.add(issue(change.settingId, "ROLLBACK_FAILED", rollbackFailure.getMessage()));
               }
            }
            JsonObject result = error(new McpException("APPLY_FAILED", failure.getMessage(), failure));
            result.add("rollback_errors", rollbackErrors);
            result.addProperty("rolled_back", rollbackErrors.size() == 0);
            return result;
         }

         ModuleSchemaService.Snapshot after = ModuleSchemaService.snapshot(plan.moduleId);
         JsonObject result = new JsonObject();
         result.addProperty("ok", true);
         result.addProperty("plan_id", plan.id);
         result.addProperty("module_id", plan.moduleId);
         result.addProperty("applied", ordered.size());
         result.addProperty("state_revision_before", plan.baseStateRevision);
         result.addProperty("state_revision_after", after.stateRevision);
         JsonArray changes = new JsonArray();
         for (Change change : ordered) {
            JsonObject item = new JsonObject();
            item.addProperty("setting_id", change.settingId);
            item.add("old_value", change.oldValue);
            item.add("new_value", SettingAdapterRegistry.read(after.settings.get(change.settingId)));
            changes.add(item);
         }
         result.add("changes", changes);
         return result;
      } catch (McpException e) {
         return error(e);
      }
   }

   private static void prunePlans() {
      long cutoff = System.currentTimeMillis() - PLAN_TTL_MS;
      Iterator<Map.Entry<String, Plan>> iterator = PLANS.entrySet().iterator();
      while (iterator.hasNext()) {
         if (iterator.next().getValue().createdAt < cutoff) {
            iterator.remove();
         }
      }
      while (PLANS.size() > MAX_PLANS) {
         String oldest = PLANS.keySet().iterator().next();
         PLANS.remove(oldest);
      }
   }

   private static JsonObject issue(String settingId, String code, String message) {
      JsonObject issue = new JsonObject();
      issue.addProperty("setting_id", settingId);
      issue.addProperty("code", code);
      issue.addProperty("message", message);
      return issue;
   }

   private static JsonObject error(McpException error) {
      JsonObject result = new JsonObject();
      result.addProperty("ok", false);
      result.addProperty("error", error.getCode());
      result.addProperty("message", error.getMessage());
      return result;
   }

   private static String string(JsonObject object, String key, String fallback) {
      JsonElement value = object.get(key);
      return value != null && value.isJsonPrimitive() ? value.getAsString() : fallback;
   }
}
