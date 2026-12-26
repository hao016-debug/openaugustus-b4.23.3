package net.augustus.mcp;

public class McpException extends RuntimeException {
   private final String code;

   public McpException(String code, String message) {
      super(message);
      this.code = code;
   }

   public McpException(String code, String message, Throwable cause) {
      super(message, cause);
      this.code = code;
   }

   public String getCode() {
      return this.code;
   }
}
