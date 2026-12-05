import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.client.main.Main;

public class Start {
   private static final String NATIVES_DIR_NAME = "openaugustus-natives-4.23.3";

   public static Object[] concat(Object[] array, Object[] array2) {
      Object[] array3 = Arrays.copyOf(array, array.length + array2.length);
      System.arraycopy(array2, 0, array3, array.length, array2.length);
      return array3;
   }

   public static void main(String[] args) {
      setupNativeLibraryPaths();
      List<String> launchArgs = new ArrayList<>(Arrays.asList(args));
      addDefaultOption(launchArgs, "--version", "beta");
      addDefaultOption(launchArgs, "--accessToken", "0");
      addDefaultOption(launchArgs, "--assetsDir", "assets");
      addDefaultOption(launchArgs, "--assetIndex", "1.8");
      addDefaultOption(launchArgs, "--userProperties", "{}");
      Main.main(launchArgs.toArray(new String[0]));
   }

   static void setupNativeLibraryPaths() {
      String existingLwjgl = System.getProperty("org.lwjgl.librarypath");
      String existingJInput = System.getProperty("net.java.games.input.librarypath");
      if (existingLwjgl != null && !existingLwjgl.isEmpty() && existingJInput != null && !existingJInput.isEmpty()) {
         return;
      }

      File launcherNatives = findLauncherNativeDirectory();
      if (launcherNatives != null) {
         if (existingLwjgl == null || existingLwjgl.isEmpty()) {
            System.setProperty("org.lwjgl.librarypath", launcherNatives.getAbsolutePath());
         }
         if (existingJInput == null || existingJInput.isEmpty()) {
            System.setProperty("net.java.games.input.librarypath", launcherNatives.getAbsolutePath());
         }
         return;
      }

      String arch = System.getProperty("os.arch", "amd64").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
      File nativesDir = new File(System.getProperty("java.io.tmpdir"), NATIVES_DIR_NAME + "-" + arch);
      if (!nativesDir.exists() && !nativesDir.mkdirs()) {
         return;
      }

      for (String resourceName : getNativeResourceNames()) {
         extractNativeIfPresent(resourceName, nativesDir);
      }

      String nativesPath = nativesDir.getAbsolutePath();
      if (existingLwjgl == null || existingLwjgl.isEmpty()) {
         System.setProperty("org.lwjgl.librarypath", nativesPath);
      }
      if (existingJInput == null || existingJInput.isEmpty()) {
         System.setProperty("net.java.games.input.librarypath", nativesPath);
      }
   }

   private static File findLauncherNativeDirectory() {
      String libraryPath = System.getProperty("java.library.path", "");
      String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
      for (String path : libraryPath.split(Pattern.quote(File.pathSeparator))) {
         if (path.isEmpty()) {
            continue;
         }

         File directory = new File(path);
         if (!directory.isDirectory()) {
            continue;
         }

         if (osName.contains("win")) {
            if (new File(directory, "lwjgl64.dll").isFile()
               && new File(directory, "OpenAL64.dll").isFile()
               && new File(directory, "jinput-dx8_64.dll").isFile()) {
               return directory;
            }
         } else if (new File(directory, "liblwjgl64.so").isFile()
            || new File(directory, "liblwjgl.dylib").isFile()
            || new File(directory, "liblwjgl.so").isFile()) {
            return directory;
         }
      }

      return null;
   }

   private static String[] getNativeResourceNames() {
      String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
      if (osName.contains("win")) {
         return new String[]{
            "lwjgl64.dll",
            "lwjgl.dll",
            "lwjgl32.dll",
            "OpenAL64.dll",
            "OpenAL32.dll",
            "jinput-dx8_64.dll",
            "jinput-dx8.dll",
            "jinput-raw_64.dll",
            "jinput-raw.dll",
            "lwjgl_nanovg.dll",
            "lwjgl_nanovg32.dll"
         };
      }
      if (osName.contains("mac")) {
         return new String[]{"liblwjgl.dylib", "openal.dylib", "libjinput-osx.dylib", "liblwjgl_nanovg.dylib"};
      }
      return new String[]{
         "liblwjgl.so",
         "liblwjgl64.so",
         "libopenal.so",
         "libopenal64.so",
         "libjinput-linux.so",
         "libjinput-linux64.so",
         "liblwjgl_nanovg.so"
      };
   }

   private static void extractNativeIfPresent(String resourceName, File targetDir) {
      File outFile = new File(targetDir, resourceName);
      if (outFile.isFile() && outFile.length() > 0L) {
         return;
      }

      try (InputStream in = Start.class.getResourceAsStream("/" + resourceName)) {
         if (in == null) {
            return;
         }

         byte[] buffer = new byte[8192];
         try (FileOutputStream out = new FileOutputStream(outFile)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
               out.write(buffer, 0, read);
            }
         }
      } catch (IOException ignored) {
      }
   }

   private static void addDefaultOption(List<String> args, String option, String value) {
      if (!args.contains(option)) {
         args.add(option);
         args.add(value);
      }
   }
}
