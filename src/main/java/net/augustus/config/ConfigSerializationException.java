package net.augustus.config;

/**
 * Raised when a configuration tree cannot be serialized or deserialized
 * safely. Callers must abort the save/load instead of writing a partial
 * snapshot or silently telling the user that the operation succeeded.
 */
public class ConfigSerializationException extends RuntimeException {
   public ConfigSerializationException(String message) {
      super(message);
   }

   public ConfigSerializationException(String message, Throwable cause) {
      super(message, cause);
   }
}
