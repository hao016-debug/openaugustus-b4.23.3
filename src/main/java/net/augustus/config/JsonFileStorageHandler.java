package net.augustus.config;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.function.Supplier;
import net.augustus.utils.UnaryFunction;

public class JsonFileStorageHandler {
   private final UnaryFunction encoder;
   private final UnaryFunction decoder;

   public void ensureParentDirectory(File file) {
      Path parent = file.toPath().toAbsolutePath().getParent();
      if (parent == null) {
         return;
      }
      try {
         Files.createDirectories(parent);
      } catch (IOException e) {
         throw new ConfigStorageException("Unable to create configuration directory " + parent, e);
      }
   }

   public JsonElement read(File file, Gson gson, Class clazz, Supplier supplier) {
      JsonElement elem;
      try {
         this.ensureParentDirectory(file);
         byte[] bytes = Files.readAllBytes(file.toPath());
         String json;
         if (this.decoder != null) {
            Object decoded = this.decoder.apply(bytes);
            if (decoded == null) {
               throw new ConfigSerializationException("Configuration decoder returned null for " + file);
            }
            json = (String)decoded;
         } else {
            json = new String(bytes, StandardCharsets.UTF_8);
         }
         elem = (JsonElement)gson.fromJson(json, clazz);
         if (elem == null) {
            throw new ConfigSerializationException("Configuration file parsed to an empty document: " + file);
         }
      } catch (Exception e) {
         if (!(e instanceof NoSuchFileException) && file.exists()) {
            this.preserveCorruptFile(file, e);
         }
         elem = supplier != null ? (JsonElement)supplier.get() : null;
      }

      if (supplier != null && this.isEmpty(elem)) {
         elem = (JsonElement)supplier.get();
      }
      return elem;
   }

   public JsonElement read(File file, Gson gson, Class clazz) {
      return this.read(file, gson, clazz, null);
   }

   private void preserveCorruptFile(File file, Exception error) {
      Path source = file.toPath();
      Path preserved = source.resolveSibling(
         file.getName() + ".corrupt-" + System.currentTimeMillis() + ".bak"
      );
      try {
         Files.copy(source, preserved, StandardCopyOption.COPY_ATTRIBUTES);
      } catch (IOException copyError) {
         System.err.println("[Config] Failed to preserve unreadable configuration " + source
            + ": " + copyError.getMessage());
      }
      System.err.println("[Config] Failed to read " + source + ": " + error.getMessage()
         + "; preserved copy: " + preserved);
   }

   public JsonFileStorageHandler() {
      this.encoder = null;
      this.decoder = null;
   }

   public boolean isEmpty(JsonElement elem) {
      if (elem == null) {
         return true;
      }
      if (elem instanceof JsonObject) {
         return ((JsonObject)elem).entrySet().isEmpty();
      }
      if (elem instanceof JsonArray) {
         return ((JsonArray)elem).isEmpty();
      }
      return false;
   }

   public JsonFileStorageHandler(UnaryFunction unaryFunction, UnaryFunction unaryFunction2) {
      this.encoder = unaryFunction;
      this.decoder = unaryFunction2;
   }

   public void write(File file, JsonElement elem, Gson gson) {
      if (elem == null) {
         throw new ConfigStorageException("Refusing to write a null configuration snapshot to " + file);
      }

      Path target = file.toPath().toAbsolutePath();
      Path parent = target.getParent();
      if (parent == null) {
         throw new ConfigStorageException("Configuration path has no parent directory: " + target);
      }

      byte[] bytes;
      try {
         String json = gson.toJson(elem);
         bytes = this.encoder != null
            ? (byte[])this.encoder.apply(json)
            : json.getBytes(StandardCharsets.UTF_8);
         if (bytes == null) {
            throw new ConfigSerializationException("Configuration encoder returned null for " + target);
         }
         Files.createDirectories(parent);
      } catch (Exception e) {
         throw new ConfigStorageException("Unable to encode configuration " + target, e);
      }

      try {
         Files.write(
            target, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE
         );
      } catch (IOException e) {
         throw new ConfigStorageException("Unable to overwrite configuration " + target, e);
      }
   }
}
