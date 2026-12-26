package net.augustus.config;

import net.augustus.settings.Setting;
import java.util.ArrayList;

public class ConfigManager {
   public static final ArrayList CONFIG_FILES = new ArrayList();
   public final ModuleSettingsConfigSection moduleSettingsConfig;
   public final AccountConfigStorage accountConfig;
   public final ProxyConfigStorage proxyConfig;
   public final ClientSettingsConfigFile clientSettingsConfig;
   public final ModuleConfigStorage moduleConfigStorage;
   private static Setting[] cachedSettings;

   static {
      setCachedSettings(new Setting[1]);
   }

   public ConfigManager() {
      super();
      this.moduleSettingsConfig = new ModuleSettingsConfigSection();
      this.moduleConfigStorage = new ModuleConfigStorage();
      this.proxyConfig = new ProxyConfigStorage();
      this.accountConfig = new AccountConfigStorage();
      this.clientSettingsConfig = new ClientSettingsConfigFile();
   }

   public void loadAll() {
      this.moduleConfigStorage.migrateStoredConfigs();
      ((java.util.List<JsonConfigFile>)CONFIG_FILES).forEach((JsonConfigFile jsonConfigFile) -> {
         if (jsonConfigFile.isAutoManaged()) {
            if (!jsonConfigFile.load()) {
               System.err.println("[Config] Failed to load " + jsonConfigFile.getFilePath());
            }
         }
      });
   }

   public void saveAll() {
      int[] failures = new int[1];
      ((java.util.List<JsonConfigFile>)CONFIG_FILES).forEach((JsonConfigFile jsonConfigFile) -> {
         if (jsonConfigFile.isAutoManaged() && !saveConfigFile(jsonConfigFile)) {
            failures[0]++;
            System.err.println("[Config] Failed to save " + jsonConfigFile.getFilePath());
         }
      });
      if (failures[0] > 0) {
         System.err.println("[Config] Save completed with " + failures[0] + " failed configuration file(s)");
      }
   }

   private static boolean saveConfigFile(JsonConfigFile jsonConfigFile) {
      if (jsonConfigFile.isAutoManaged()) {
         return jsonConfigFile.save();
      }
      return true;
   }

   public void snapshotAll() {
      ((java.util.List<JsonConfigFile>)CONFIG_FILES).forEach((JsonConfigFile jsonConfigFile) -> snapshotConfigFile(jsonConfigFile));
   }

   private static void snapshotConfigFile(JsonConfigFile jsonConfigFile) {
      if (jsonConfigFile.isAutoManaged()) {
         jsonConfigFile.captureSnapshot();
      }
   }

   public static void setCachedSettings(Setting[] settings) {
      cachedSettings = settings;
   }

   public static Setting[] getCachedSettings() {
      return cachedSettings;
   }
}
