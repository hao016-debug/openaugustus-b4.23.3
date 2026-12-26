package net.augustus.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.EnumSettingOption;
import net.augustus.settings.ModeSetting;
import net.augustus.settings.MultiOptionSetting;
import net.augustus.settings.NamedOptionSetting;
import net.augustus.settings.RangeSetting;
import net.augustus.settings.SelectableOption;
import net.augustus.settings.Setting;
import net.augustus.settings.StringValue;

/** Type-aware adapters for the Setting tree used by both schemas and transactions. */
public final class SettingAdapterRegistry {
   private SettingAdapterRegistry() {
   }

   public static String typeOf(Setting setting) {
      if (setting instanceof ModeSetting) {
         return "mode";
      }
      if (setting instanceof BooleanValue) {
         return "boolean";
      }
      if (setting instanceof DoubleValue) {
         return "number";
      }
      if (setting instanceof RangeSetting) {
         return "range";
      }
      if (setting instanceof ColorSetting) {
         return "color";
      }
      if (setting instanceof MultiOptionSetting) {
         return "multi_option";
      }
      if (setting instanceof NamedOptionSetting) {
         return "named_option";
      }
      if (setting instanceof StringValue) {
         return "string";
      }
      String simple = setting.getClass().getSimpleName();
      if (simple.equals("SettingGroup")) {
         return "group";
      }
      if (simple.equals("ActionSetting")) {
         return "action";
      }
      return "unsupported:" + simple;
   }

   public static boolean isWritable(Setting setting) {
      String type = typeOf(setting);
      if (type.equals("string")) {
         String[] options = ((StringValue)setting).getOptions();
         return options != null && options.length > 0;
      }
      return !type.equals("group") && !type.equals("action") && !type.startsWith("unsupported:");
   }

   public static JsonElement read(Setting setting) {
      String type = typeOf(setting);
      if (type.equals("boolean")) {
         return new JsonPrimitive(((BooleanValue)setting).getValue());
      }
      if (type.equals("number")) {
         return number(((DoubleValue)setting).getValue());
      }
      if (type.equals("mode")) {
         return new JsonPrimitive(((ModeSetting)setting).getSelectedValue());
      }
      if (type.equals("string")) {
         return new JsonPrimitive(((StringValue)setting).getSelectedValue());
      }
      if (type.equals("range")) {
         RangeSetting range = (RangeSetting)setting;
         JsonObject value = new JsonObject();
         value.add("min", number(range.getMinValue()));
         value.add("max", number(range.getMaxValue()));
         return value;
      }
      if (type.equals("color")) {
         ColorSetting color = (ColorSetting)setting;
         Color value = color.getPrimaryColor();
         JsonObject result = new JsonObject();
         result.addProperty("argb", String.format("#%08X", value.getRGB()));
         result.addProperty("red", value.getRed());
         result.addProperty("green", value.getGreen());
         result.addProperty("blue", value.getBlue());
         result.addProperty("alpha", value.getAlpha());
         return result;
      }
      if (type.equals("multi_option")) {
         JsonArray selected = new JsonArray();
         for (SelectableOption option : ((MultiOptionSetting)setting).getOptions()) {
            if (option.isSelected()) {
               selected.add(new JsonPrimitive(option.getName()));
            }
         }
         return selected;
      }
      if (type.equals("named_option")) {
         EnumSettingOption selected = ((NamedOptionSetting)setting).getSelectedOption();
         return selected == null ? null : new JsonPrimitive(selected.getDisplayName());
      }
      if (type.equals("group") || type.equals("action")) {
         return JsonObject.class.cast(new JsonObject());
      }
      return new JsonObject();
   }

   public static void describe(Setting setting, JsonObject target) {
      String type = typeOf(setting);
      if (type.equals("number")) {
         DoubleValue value = (DoubleValue)setting;
         target.add("min", number(value.getMinValue()));
         target.add("max", number(value.getMaxValue()));
      } else if (type.equals("range")) {
         RangeSetting range = (RangeSetting)setting;
         target.add("min", number(range.min.getMinValue()));
         target.add("max", number(range.min.getMaxValue()));
         target.add("minimum_bound", number(range.min.getMinValue()));
         target.add("min_minimum", number(range.min.getMinValue()));
         target.add("min_maximum", number(range.min.getMaxValue()));
         target.add("max_minimum", number(range.max.getMinValue()));
         target.add("max_maximum", number(range.max.getMaxValue()));
      } else if (type.equals("mode") || type.equals("string")) {
         String[] options = ((StringValue)setting).getOptions();
         if (options != null && options.length > 0) {
            JsonArray array = new JsonArray();
            for (String option : options) {
               array.add(new JsonPrimitive(option));
            }
            target.add("options", array);
         }
      } else if (type.equals("multi_option")) {
         JsonArray options = new JsonArray();
         for (SelectableOption option : ((MultiOptionSetting)setting).getOptions()) {
            options.add(new JsonPrimitive(option.getName()));
         }
         target.add("options", options);
      } else if (type.equals("named_option")) {
         JsonArray options = new JsonArray();
         for (EnumSettingOption option : ((NamedOptionSetting)setting).getOptions()) {
            options.add(new JsonPrimitive(option.getDisplayName()));
         }
         target.add("options", options);
      }
   }

   public static JsonElement validate(Setting setting, String expectedType, JsonElement value) {
      String actualType = typeOf(setting);
      if (!actualType.equals(expectedType)) {
         throw new McpException("WRONG_TYPE", "Expected " + actualType + " but patch declared " + expectedType);
      }
      if (!isWritable(setting)) {
         throw new McpException("UNSUPPORTED_TYPE", "Setting " + setting.getName() + " of type " + actualType + " is read-only");
      }
      if (value == null) {
         throw new McpException("INVALID_VALUE", "Value is required");
      }
      if (actualType.equals("boolean")) {
         if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new McpException("WRONG_TYPE", "Value must be a JSON boolean");
         }
         return new JsonPrimitive(value.getAsBoolean());
      }
      if (actualType.equals("number")) {
         double number = finiteNumber(value);
         DoubleValue target = (DoubleValue)setting;
         if (number < target.getMinValue() || number > target.getMaxValue()) {
            throw new McpException("OUT_OF_RANGE", "Value must be between " + target.getMinValue() + " and " + target.getMaxValue());
         }
         return number(number);
      }
      if (actualType.equals("mode") || actualType.equals("string")) {
         if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new McpException("WRONG_TYPE", "Value must be a string");
         }
         String selected = value.getAsString();
         String[] options = ((StringValue)setting).getOptions();
         if (!Arrays.asList(options).contains(selected)) {
            throw new McpException("INVALID_OPTION", "Allowed options: " + Arrays.toString(options));
         }
         return new JsonPrimitive(selected);
      }
      if (actualType.equals("range")) {
         if (!value.isJsonObject()) {
            throw new McpException("WRONG_TYPE", "Range value must be {\"min\":number,\"max\":number}");
         }
         JsonObject object = value.getAsJsonObject();
         if (!object.has("min") || !object.has("max")) {
            throw new McpException("INVALID_VALUE", "Range requires min and max");
         }
         double minimum = finiteNumber(object.get("min"));
         double maximum = finiteNumber(object.get("max"));
         RangeSetting range = (RangeSetting)setting;
         if (minimum > maximum) {
            throw new McpException("OUT_OF_RANGE", "minimum must not exceed maximum");
         }
         if (minimum < range.min.getMinValue() || minimum > range.min.getMaxValue()
            || maximum < range.max.getMinValue() || maximum > range.max.getMaxValue()) {
            throw new McpException("OUT_OF_RANGE", "Range endpoints exceed their allowed bounds");
         }
         JsonObject normalized = new JsonObject();
         normalized.add("min", number(minimum));
         normalized.add("max", number(maximum));
         return normalized;
      }
      if (actualType.equals("color")) {
         int argb;
         try {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
               String text = value.getAsString();
               argb = (int)Long.parseLong(text.startsWith("#") ? text.substring(1) : text, 16);
            } else if (value.isJsonPrimitive()) {
               argb = (int)Long.parseLong(value.getAsString());
            } else if (value.isJsonObject() && value.getAsJsonObject().has("argb")) {
               String text = value.getAsJsonObject().get("argb").getAsString();
               argb = (int)Long.parseLong(text.startsWith("#") ? text.substring(1) : text, 16);
            } else {
               throw new IllegalArgumentException();
            }
         } catch (RuntimeException e) {
            throw new McpException("INVALID_VALUE", "Color must be #AARRGGBB or ARGB integer");
         }
         return new JsonPrimitive(String.format("#%08X", argb));
      }
      if (actualType.equals("multi_option")) {
         if (!value.isJsonArray()) {
            throw new McpException("WRONG_TYPE", "Multi option value must be an array of option names");
         }
         Set<String> allowed = new HashSet<>();
         for (SelectableOption option : ((MultiOptionSetting)setting).getOptions()) {
            allowed.add(option.getName());
         }
         Set<String> seen = new HashSet<>();
         JsonArray normalized = new JsonArray();
         for (JsonElement element : value.getAsJsonArray()) {
            String name = element.getAsString();
            if (!allowed.contains(name)) {
               throw new McpException("INVALID_OPTION", "Unknown option: " + name);
            }
            if (seen.add(name)) {
               normalized.add(name);
            }
         }
         return normalized;
      }
      if (actualType.equals("named_option")) {
         if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new McpException("WRONG_TYPE", "Named option value must be a display name");
         }
         String wanted = value.getAsString();
         for (EnumSettingOption option : ((NamedOptionSetting)setting).getOptions()) {
            if (option.getDisplayName().equals(wanted)) {
               return new JsonPrimitive(wanted);
            }
         }
         throw new McpException("INVALID_OPTION", "Unknown named option: " + wanted);
      }
      throw new McpException("UNSUPPORTED_TYPE", "No adapter for " + actualType);
   }

   public static void apply(Setting setting, JsonElement value) {
      String type = typeOf(setting);
      setting.beginMcpChange();
      boolean applied = false;
      try {
         if (type.equals("boolean")) {
            ((BooleanValue)setting).setValue(value.getAsBoolean());
         } else if (type.equals("number")) {
            ((DoubleValue)setting).setValue(value.getAsDouble());
         } else if (type.equals("mode")) {
            ((ModeSetting)setting).setSelectedValue(value.getAsString());
         } else if (type.equals("string")) {
            ((StringValue)setting).setSelectedValue(value.getAsString());
         } else if (type.equals("range")) {
            RangeSetting range = (RangeSetting)setting;
            double minimum = value.getAsJsonObject().get("min").getAsDouble();
            double maximum = value.getAsJsonObject().get("max").getAsDouble();
            if (minimum > range.getMaxValue()) {
               range.setMaxValue(maximum);
               range.setMinValue(minimum);
            } else {
               range.setMinValue(minimum);
               range.setMaxValue(maximum);
            }
         } else if (type.equals("color")) {
            String hex = value.getAsString();
            ((ColorSetting)setting).setPrimaryColor(new Color((int)Long.parseLong(hex.substring(1), 16), true));
         } else if (type.equals("multi_option")) {
            Set<String> selected = new HashSet<>();
            for (JsonElement element : value.getAsJsonArray()) {
               selected.add(element.getAsString());
            }
            for (SelectableOption option : ((MultiOptionSetting)setting).getOptions()) {
               option.setSelected(selected.contains(option.getName()));
            }
         } else if (type.equals("named_option")) {
            NamedOptionSetting named = (NamedOptionSetting)setting;
            for (EnumSettingOption option : named.getOptions()) {
               if (option.getDisplayName().equals(value.getAsString())) {
                  named.setSelectedOption(option);
                  break;
               }
            }
         } else {
            throw new McpException("UNSUPPORTED_TYPE", "Setting is not writable: " + type);
         }
         applied = true;
      } finally {
         if (applied) {
            setting.finishMcpChange();
         } else {
            setting.cancelMcpChange();
         }
      }
   }

   private static double finiteNumber(JsonElement value) {
      try {
         if (!value.isJsonPrimitive()) {
            throw new NumberFormatException();
         }
         double number = value.getAsDouble();
         if (Double.isNaN(number) || Double.isInfinite(number)) {
            throw new NumberFormatException();
         }
         return number;
      } catch (RuntimeException e) {
         throw new McpException("INVALID_NUMBER", "Value must be a finite number");
      }
   }

   private static JsonPrimitive number(double value) {
      return new JsonPrimitive(value);
   }
}
