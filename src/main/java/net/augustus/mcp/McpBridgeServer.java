package net.augustus.mcp;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import net.augustus.utils.file.ClientFileUtil;

/** Loopback-only authenticated JSON bridge. It never exposes reflection, files or shell execution. */
public final class McpBridgeServer {
   public static final int DEFAULT_PORT = 47621;
   // Full-module plans for large modules can legitimately exceed 64 KB.
   private static final int MAX_BODY_BYTES = 4 * 1024 * 1024;
   private static final int MAX_REQUESTS_PER_MINUTE = 120;
   private static final Gson GSON = new Gson();
   private static final Object START_LOCK = new Object();
   private static HttpServer server;
   private static ExecutorService executor;
   private static String token;
   private static int port;
   private static boolean writesEnabled;
   private static File stateFile;
   private static final ArrayDeque<Long> REQUEST_TIMES = new ArrayDeque<>();

   private McpBridgeServer() {
   }

   public static void start() {
      synchronized (START_LOCK) {
         if (server != null) {
            return;
         }
         try {
            File directory = new File(ClientFileUtil.WORKING_DIR, "augustus/mcp");
            if (!directory.exists() && !directory.mkdirs()) {
               throw new IOException("Unable to create " + directory);
            }
            Properties properties = loadProperties(new File(directory, "config.properties"));
            port = integerSetting("augustus.mcp.port", "OA_MCP_PORT", properties, "port", DEFAULT_PORT);
            writesEnabled = booleanSetting(
               "augustus.mcp.writesEnabled", "OA_MCP_WRITES_ENABLED", properties, "writes_enabled", false
            );
            token = randomToken();
            stateFile = new File(directory, "bridge.json");
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 16);
            executor = Executors.newFixedThreadPool(2, new ThreadFactory() {
               private final AtomicInteger sequence = new AtomicInteger();

               @Override
               public Thread newThread(Runnable runnable) {
                  Thread thread = new Thread(runnable, "Augustus-MCP-" + this.sequence.incrementAndGet());
                  thread.setDaemon(true);
                  return thread;
               }
            });
            server.setExecutor(executor);
            server.createContext("/", new BridgeHandler());
            server.start();
            writeStateFile();
            System.out.println("[MCP] Bridge listening on http://127.0.0.1:" + port
               + " (writes=" + writesEnabled + ", state=" + stateFile + ")");
         } catch (Exception e) {
            System.err.println("[MCP] Bridge failed to start: " + e.getMessage());
            stop();
         }
      }
   }

   public static void stop() {
      synchronized (START_LOCK) {
         writesEnabled = false;
         if (server != null) {
            server.stop(0);
            server = null;
         }
         if (executor != null) {
            executor.shutdownNow();
            executor = null;
         }
         if (stateFile != null) {
            try {
               Files.deleteIfExists(stateFile.toPath());
            } catch (IOException ignored) {
            }
            stateFile = null;
         }
      }
   }

   private static final class BridgeHandler implements HttpHandler {
      @Override
      public void handle(HttpExchange exchange) {
         try {
            if (!allowRequest()) {
               throw new McpException("RATE_LIMITED", "Too many bridge requests");
            }
            if (!authorized(exchange)) {
               JsonObject result = error("UNAUTHORIZED", "Missing or invalid bearer token");
               respond(exchange, 401, result);
               return;
            }
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
            JsonObject body = "POST".equals(method) ? readJsonBody(exchange) : new JsonObject();

            if (path.equals("/v1/health")) {
               requireMethod(method, "GET", path);
               requireOnly(query.keySet(), set(""));
               JsonObject health = new JsonObject();
               health.addProperty("ok", true);
               health.addProperty("service", "OpenAugustus MCP Bridge");
               health.addProperty("writes_enabled", writesEnabled);
               health.addProperty("version", 1);
               respond(exchange, 200, health);
            } else if (path.equals("/v1/modules")) {
               requireMethod(method, "GET", path);
               requireOnly(query.keySet(), set("category", "query"));
               respond(exchange, 200, ModuleControlService.listModules(value(query, "category", "ALL"), value(query, "query", "")));
            } else if (path.equals("/v1/module/schema")) {
               requireMethod(method, "GET", path);
               requireOnly(query.keySet(), set("module_id"));
               requireKey(query, "module_id");
               respond(exchange, 200, ModuleControlService.getModuleSchema(query.get("module_id")));
            } else if (path.equals("/v1/patch/plan")) {
               requireWrite(exchange, method, path, body, set("module_id", "base_revision", "scope", "changes"));
               requireKey(body, "module_id");
               JsonElement changes = body.get("changes");
               if (changes == null || !changes.isJsonArray()) {
                  throw new McpException("WRONG_TYPE", "changes must be a JSON array");
               }
               respond(exchange, 200, ModuleControlService.planModulePatch(
                  string(body, "module_id", ""), string(body, "base_revision", ""),
                  string(body, "scope", "patch"), changes.getAsJsonArray()
               ));
            } else if (path.equals("/v1/patch/commit")) {
               requireWrite(exchange, method, path, body, set("plan_id"));
               requireKey(body, "plan_id");
               respond(exchange, 200, ModuleControlService.commitModulePatch(string(body, "plan_id", "")));
            } else if (path.equals("/v1/module/enabled")) {
               requireWrite(exchange, method, path, body, set("module_id", "enabled"));
               requireKey(body, "module_id");
               JsonElement enabled = body.get("enabled");
               if (enabled == null || !enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean()) {
                  throw new McpException("WRONG_TYPE", "enabled must be boolean");
               }
               respond(exchange, 200, ModuleControlService.setModuleEnabled(string(body, "module_id", ""), enabled.getAsBoolean()));
            } else if (path.equals("/v1/save/settings")) {
               requireWrite(exchange, method, path, body, set());
               respond(exchange, 200, ModuleControlService.saveSettings());
            } else {
               respond(exchange, 404, error("NOT_FOUND", "Unknown bridge endpoint"));
            }
         } catch (McpException e) {
            try {
               respond(exchange, 200, error(e.getCode(), e.getMessage()));
            } catch (IOException ignored) {
            }
         } catch (Exception e) {
            try {
               respond(exchange, 200, error("INTERNAL_ERROR", e.getClass().getSimpleName() + ": " + e.getMessage()));
            } catch (IOException ignored) {
            }
         }
      }
   }

   private static void requireWrite(
      HttpExchange exchange, String method, String path, JsonObject body, Set<String> allowed
   ) {
      requireMethod(method, "POST", path);
      if (!writesEnabled) {
         throw new McpException("WRITE_DISABLED", "Set writes_enabled=true in augustus/mcp/config.properties and restart the client");
      }
      requireOnly(jsonKeys(body), allowed);
   }

   private static JsonObject readJsonBody(HttpExchange exchange) throws IOException {
      String contentLength = exchange.getRequestHeaders().getFirst("Content-Length");
      if (contentLength != null && Long.parseLong(contentLength) > MAX_BODY_BYTES) {
         throw new McpException("REQUEST_TOO_LARGE", "Request body exceeds " + MAX_BODY_BYTES + " bytes");
      }
      ByteArrayOutputStream output = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      InputStream input = exchange.getRequestBody();
      int read;
      while ((read = input.read(buffer)) >= 0) {
         if (output.size() + read > MAX_BODY_BYTES) {
            throw new McpException("REQUEST_TOO_LARGE", "Request body exceeds " + MAX_BODY_BYTES + " bytes");
         }
         output.write(buffer, 0, read);
      }
      if (output.size() == 0) {
         return new JsonObject();
      }
      try {
         JsonElement parsed = new JsonParser().parse(new String(output.toByteArray(), StandardCharsets.UTF_8));
         if (parsed == null || !parsed.isJsonObject()) {
            throw new McpException("BAD_REQUEST", "Request body must be a JSON object");
         }
         return parsed.getAsJsonObject();
      } catch (McpException e) {
         throw e;
      } catch (RuntimeException e) {
         throw new McpException("BAD_REQUEST", "Malformed JSON body");
      }
   }

   private static void respond(HttpExchange exchange, int status, JsonObject result) throws IOException {
      byte[] bytes = GSON.toJson(result).getBytes(StandardCharsets.UTF_8);
      Headers headers = exchange.getResponseHeaders();
      headers.set("Content-Type", "application/json; charset=utf-8");
      headers.set("Cache-Control", "no-store");
      headers.set("X-Content-Type-Options", "nosniff");
      exchange.sendResponseHeaders(status, bytes.length);
      OutputStream output = exchange.getResponseBody();
      output.write(bytes);
      output.close();
   }

   private static boolean authorized(HttpExchange exchange) {
      String header = exchange.getRequestHeaders().getFirst("Authorization");
      if (header == null || token == null || !header.startsWith("Bearer ")) {
         return false;
      }
      byte[] supplied = header.substring(7).getBytes(StandardCharsets.UTF_8);
      return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), supplied);
   }

   private static boolean allowRequest() {
      synchronized (REQUEST_TIMES) {
         long now = System.currentTimeMillis();
         while (!REQUEST_TIMES.isEmpty() && now - REQUEST_TIMES.peekFirst() > 60000L) {
            REQUEST_TIMES.removeFirst();
         }
         if (REQUEST_TIMES.size() >= MAX_REQUESTS_PER_MINUTE) {
            return false;
         }
         REQUEST_TIMES.addLast(now);
         return true;
      }
   }

   private static void requireMethod(String actual, String expected, String path) {
      if (!expected.equals(actual)) {
         throw new McpException("METHOD_NOT_ALLOWED", path + " requires " + expected);
      }
   }

   private static void requireOnly(Set<String> actual, Set<String> allowed) {
      for (String key : actual) {
         if (!key.isEmpty() && !allowed.contains(key)) {
            throw new McpException("UNKNOWN_PARAMETER", "Unknown parameter: " + key);
         }
      }
   }

   private static void requireKey(Map<String, String> values, String key) {
      String value = values.get(key);
      if (value == null || value.trim().isEmpty()) {
         throw new McpException("MISSING_PARAMETER", "Missing required parameter: " + key);
      }
   }

   private static void requireKey(JsonObject body, String key) {
      JsonElement value = body.get(key);
      if (value == null || value.isJsonNull()
         || value.isJsonPrimitive() && value.getAsString().trim().isEmpty()) {
         throw new McpException("MISSING_PARAMETER", "Missing required parameter: " + key);
      }
   }

   private static Map<String, String> parseQuery(String raw) {
      LinkedHashMap<String, String> query = new LinkedHashMap<>();
      if (raw == null || raw.isEmpty()) {
         return query;
      }
      try {
         for (String pair : raw.split("&")) {
            int equals = pair.indexOf('=');
            String key = URLDecoder.decode(equals < 0 ? pair : pair.substring(0, equals), "UTF-8");
            String value = equals < 0 ? "" : URLDecoder.decode(pair.substring(equals + 1), "UTF-8");
            if (query.put(key, value) != null) {
               throw new McpException("BAD_REQUEST", "Duplicate query parameter: " + key);
            }
         }
      } catch (McpException e) {
         throw e;
      } catch (Exception e) {
         throw new McpException("BAD_REQUEST", "Malformed query string");
      }
      return query;
   }

   private static Set<String> jsonKeys(JsonObject object) {
      return new HashSet<>(object.keySet());
   }

   private static Set<String> set(String... values) {
      return new HashSet<>(Arrays.asList(values));
   }

   private static String value(Map<String, String> values, String key, String fallback) {
      String result = values.get(key);
      return result == null ? fallback : result;
   }

   private static String string(JsonObject object, String key, String fallback) {
      JsonElement value = object.get(key);
      return value != null && value.isJsonPrimitive() ? value.getAsString() : fallback;
   }

   private static JsonObject error(String code, String message) {
      JsonObject result = new JsonObject();
      result.addProperty("ok", false);
      result.addProperty("error", code);
      result.addProperty("message", message == null ? code : message);
      return result;
   }

   private static String randomToken() {
      byte[] bytes = new byte[32];
      new SecureRandom().nextBytes(bytes);
      return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
   }

   private static Properties loadProperties(File file) {
      Properties properties = new Properties();
      if (file.isFile()) {
         try (FileInputStream input = new FileInputStream(file)) {
            properties.load(input);
         } catch (IOException e) {
            System.err.println("[MCP] Unable to read " + file + ": " + e.getMessage());
         }
      }
      return properties;
   }

   private static int integerSetting(
      String systemProperty, String environment, Properties properties, String key, int fallback
   ) {
      try {
         String value = System.getProperty(systemProperty);
         if (value == null) {
            value = System.getenv(environment);
         }
         if (value == null) {
            value = properties.getProperty(key);
         }
         return value == null ? fallback : Integer.parseInt(value.trim());
      } catch (RuntimeException e) {
         return fallback;
      }
   }

   private static boolean booleanSetting(
      String systemProperty, String environment, Properties properties, String key, boolean fallback
   ) {
      String value = System.getProperty(systemProperty);
      if (value == null) {
         value = System.getenv(environment);
      }
      if (value == null) {
         value = properties.getProperty(key);
      }
      return value == null ? fallback : Boolean.parseBoolean(value.trim());
   }

   private static void writeStateFile() throws IOException {
      JsonObject state = new JsonObject();
      state.addProperty("ok", true);
      state.addProperty("url", "http://127.0.0.1:" + port);
      state.addProperty("token", token);
      state.addProperty("pid", ManagementFactory.getRuntimeMXBean().getName().split("@")[0]);
      state.addProperty("writes_enabled", writesEnabled);
      state.addProperty("started_at_epoch_ms", System.currentTimeMillis());
      java.nio.file.Path target = stateFile.toPath();
      java.nio.file.Path temporary = Files.createTempFile(target.getParent(), ".bridge.", ".tmp");
      Files.write(temporary, GSON.toJson(state).getBytes(StandardCharsets.UTF_8));
      try {
         Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException unsupported) {
         Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
      }
   }
}
