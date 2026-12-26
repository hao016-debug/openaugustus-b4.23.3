package net.augustus.config;

import net.augustus.settings.property.codec.JsonCodecRegistryHolder;
import net.augustus.settings.property.serializer.GsonConfigSerializerProvider;
import net.augustus.utils.UnaryFunction;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Arrays;
import java.util.List;
import net.augustus.modules.FeatureBase;

public class FeatureListJsonCodec implements FeatureConfigSerializer {
   private List features;

   @Override
   public boolean deserialize(JsonElement elem, boolean flag, UnaryFunction unaryFunction) {
      if (elem == null || !elem.isJsonObject()) {
         throw new ConfigSerializationException("Configuration payload is not a JSON object");
      }
      return this.deserializeFromObject(elem.getAsJsonObject(), flag, unaryFunction);
   }

   public void setFeatures2(FeatureBase[] featureBases) {
      this.features = Arrays.asList(featureBases);
   }

   public void setFeatures(List list) {
      this.features = list;
   }

   private static void deserializeFeature(JsonObject json, boolean flag, UnaryFunction unaryFunction, FeatureBase featureBase) {
      JsonElement elem = json.get(featureBase.getName());
      if (elem != null && elem.isJsonObject()) {
         JsonObject asJsonObject = elem.getAsJsonObject();
         featureBase.deserialize(JsonCodecRegistryHolder.GSON_SERIALIZER_PROVIDER, asJsonObject, flag, unaryFunction);
      }
   }

   public JsonObject serializeToObject(UnaryFunction unaryFunction) {
      if (this.features == null) {
         throw new ConfigSerializationException("Cannot serialize configuration: feature list is not initialized");
      }
      this.validateFeatureTree("serialization");
      try {
         JsonObject json;
         if (this.features.size() == 1) {
            json = ((FeatureBase)this.features.get(0)).serialize(JsonCodecRegistryHolder.GSON_SERIALIZER_PROVIDER, (JsonObject)null, unaryFunction);
         } else {
            json = new JsonObject();
            this.features.forEach(obj2 -> serializeFeature(unaryFunction, json, (FeatureBase)obj2));
         }

         return json;
      } catch (ConfigSerializationException e) {
         throw e;
      } catch (RuntimeException e) {
         throw new ConfigSerializationException("Failed to serialize configuration features " + this.featureSummary(), e);
      }
   }

   public boolean deserializeFromObject(JsonObject json, boolean flag, UnaryFunction unaryFunction) {
      if (json == null) {
         throw new ConfigSerializationException("Cannot deserialize configuration from null");
      }
      if (this.features == null) {
         throw new ConfigSerializationException("Cannot deserialize configuration: feature list is not initialized");
      }
      try {
         if (this.features.size() == 1) {
            ((FeatureBase)this.features.get(0)).deserialize(JsonCodecRegistryHolder.GSON_SERIALIZER_PROVIDER, json, flag, unaryFunction);
         } else {
            this.features.forEach(obj -> deserializeFeature(json, flag, unaryFunction, (FeatureBase)obj));
         }

         return true;
      } catch (ConfigSerializationException e) {
         throw e;
      } catch (RuntimeException e) {
         throw new ConfigSerializationException("Failed to deserialize configuration features " + this.featureSummary(), e);
      }
   }

   private void validateFeatureTree(String operation) {
      for (Object value : this.features) {
         FeatureBase feature = (FeatureBase)value;
         java.util.List<String> issues = ConfigIntegrityValidator.validate(feature);
         if (!issues.isEmpty()) {
            throw new ConfigSerializationException("Configuration integrity check failed during " + operation + ": "
               + ConfigIntegrityValidator.format(issues));
         }
      }
   }

   private String featureSummary() {
      StringBuilder builder = new StringBuilder("[");
      if (this.features != null) {
         for (int i = 0; i < this.features.size(); i++) {
            if (i > 0) {
               builder.append(", ");
            }
            FeatureBase feature = (FeatureBase)this.features.get(i);
            builder.append(feature.getName() == null ? "<root>" : feature.getName());
         }
      }
      return builder.append(']').toString();
   }

   private static void serializeFeature(UnaryFunction unaryFunction, JsonObject json, FeatureBase featureBase) {
      JsonObject json2 = featureBase.serialize(JsonCodecRegistryHolder.GSON_SERIALIZER_PROVIDER, (JsonObject)null, unaryFunction);
      json.add(featureBase.getName(), json2);
   }

   public FeatureListJsonCodec(List list) {
      this.features = list;
   }

   public FeatureListJsonCodec(FeatureBase[] featureBases) {
      this.features = Arrays.asList(featureBases);
   }

   public FeatureListJsonCodec() {
   }

   @Override
   public JsonElement serialize(UnaryFunction unaryFunction) {
      return this.serializeToObject(unaryFunction);
   }




}
