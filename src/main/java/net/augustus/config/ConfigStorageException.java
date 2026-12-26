package net.augustus.config;

/**
 * Signals that an atomic configuration write could not be completed.
 */
public class ConfigStorageException extends RuntimeException {
   public ConfigStorageException(String message) {
      super(message);
   }

   public ConfigStorageException(String message, Throwable cause) {
      super(message, cause);
   }
}
