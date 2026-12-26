package net.augustus.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.augustus.modules.FeatureBase;
import net.augustus.modules.Module;
import net.augustus.settings.property.ConfigProperty;

/**
 * Read-only validation for the real ConfigProperty tree. It never renames or
 * removes duplicate entries; callers decide whether to report or block a save.
 */
public final class ConfigIntegrityValidator {
   private ConfigIntegrityValidator() {
   }

   public static List<String> validate(FeatureBase root) {
      if (root == null) {
         return Collections.singletonList("Configuration root is null");
      }
      ArrayList<String> issues = new ArrayList<>();
      validateNode(root, featureName(root), new IdentityHashMap<>(), issues);
      return issues;
   }

   public static List<String> validate(FeatureBase root, List<Module> registeredModules) {
      ArrayList<String> issues = new ArrayList<>(validate(root));
      if (root == null) {
         return issues;
      }

      Map<String, Module> registryNames = new HashMap<>();
      if (registeredModules != null) {
         for (Module module : registeredModules) {
            if (module == null || isBlank(module.getName())) {
               issues.add("Module registry contains a null or unnamed module");
               continue;
            }
            String key = normalizeModuleName(module.getName());
            Module duplicate = registryNames.put(key, module);
            if (duplicate != null && duplicate != module) {
               issues.add("Module registry contains duplicate internal name '" + module.getName() + "'");
            }
         }
      }

      Map<String, Integer> rootModuleCounts = new HashMap<>();
      for (Object value : root.getProperties()) {
         if (value instanceof Module) {
            Module module = (Module)value;
            String key = normalizeModuleName(module.getName());
            rootModuleCounts.put(key, count(rootModuleCounts, key) + 1);
         }
      }

      for (Map.Entry<String, Module> entry : registryNames.entrySet()) {
         int occurrences = count(rootModuleCounts, entry.getKey());
         if (occurrences != 1) {
            issues.add("Registered module '" + entry.getValue().getName() + "' appears " + occurrences + " times in the configuration root");
         }
      }
      for (Map.Entry<String, Integer> entry : rootModuleCounts.entrySet()) {
         if (!registryNames.containsKey(entry.getKey())) {
            issues.add("Configuration root contains unregistered module '" + entry.getKey() + "'");
         }
      }
      return issues;
   }

   /**
    * Save-blocking validation. Tree ambiguity is always fatal. Registry-only
    * runtime modules that already exist in the serialization root are reported
    * by validate(...) at startup but do not prevent safe automatic snapshots.
    */
   public static List<String> validateForSave(FeatureBase root, List<Module> registeredModules) {
      ArrayList<String> issues = new ArrayList<>(validate(root));
      if (root == null) {
         return issues;
      }
      Map<String, Module> registryNames = new HashMap<>();
      if (registeredModules != null) {
         for (Module module : registeredModules) {
            if (module == null || isBlank(module.getName())) {
               issues.add("Module registry contains a null or unnamed module");
               continue;
            }
            String key = normalizeModuleName(module.getName());
            Module duplicate = registryNames.put(key, module);
            if (duplicate != null && duplicate != module) {
               issues.add("Module registry contains duplicate internal name '" + module.getName() + "'");
            }
         }
      }
      Map<String, Integer> rootModuleCounts = new HashMap<>();
      for (Object value : root.getProperties()) {
         if (value instanceof Module) {
            String key = normalizeModuleName(((Module)value).getName());
            rootModuleCounts.put(key, count(rootModuleCounts, key) + 1);
         }
      }
      for (Map.Entry<String, Module> entry : registryNames.entrySet()) {
         int occurrences = count(rootModuleCounts, entry.getKey());
         if (occurrences != 1) {
            issues.add("Registered module '" + entry.getValue().getName()
               + "' appears " + occurrences + " times in the configuration root");
         }
      }
      return issues;
   }

   public static void requireValid(FeatureBase root, List<Module> modules, String operation) {
      List<String> issues = validateForSave(root, modules);
      if (!issues.isEmpty()) {
         throw new ConfigSerializationException("Configuration integrity check failed during " + operation + ": "
            + format(issues));
      }
   }

   public static String format(List<String> issues) {
      StringBuilder builder = new StringBuilder();
      int shown = Math.min(issues.size(), 8);
      for (int i = 0; i < shown; i++) {
         if (i > 0) {
            builder.append("; ");
         }
         builder.append(issues.get(i));
      }
      if (issues.size() > shown) {
         builder.append("; ... ").append(issues.size() - shown).append(" more");
      }
      return builder.toString();
   }

   private static void validateNode(
      FeatureBase node, String path, IdentityHashMap<FeatureBase, Boolean> ancestors, List<String> issues
   ) {
      if (ancestors.put(node, Boolean.TRUE) != null) {
         issues.add("Configuration cycle at '" + path + "'");
         return;
      }

      HashMap<String, ConfigProperty> siblings = new HashMap<>();
      for (Object value : node.getProperties()) {
         if (!(value instanceof ConfigProperty)) {
            issues.add("Unsupported property object at '" + path + "'");
            continue;
         }
         ConfigProperty property = (ConfigProperty)value;
         String name = property.getName();
         if (isBlank(name)) {
            issues.add("Property without a stable internal name under '" + path + "'");
            continue;
         }
         ConfigProperty previous = siblings.put(name, property);
         if (previous != null) {
            issues.add("Duplicate property '" + name + "' under '" + path + "'");
         }
         if (property instanceof FeatureBase) {
            validateNode((FeatureBase)property, path + "." + name, ancestors, issues);
         }
      }
      ancestors.remove(node);
   }

   private static int count(Map<String, Integer> counts, String key) {
      Integer value = counts.get(key);
      return value == null ? 0 : value;
   }

   private static String featureName(FeatureBase feature) {
      return isBlank(feature.getName()) ? "<configuration>" : feature.getName();
   }

   private static String normalizeModuleName(String name) {
      return name.toLowerCase(Locale.ROOT);
   }

   private static boolean isBlank(String value) {
      return value == null || value.trim().isEmpty();
   }
}
