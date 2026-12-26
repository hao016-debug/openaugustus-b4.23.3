package net.augustus.music;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/** Folder queue, metadata timing and transport state for the local music player. */
public final class MusicPlayerManager {
   private static final MusicPlayerManager INSTANCE = new MusicPlayerManager();
   private static final int MAX_FILES = 5000;

   private final LocalAudioEngine engine = new LocalAudioEngine();
   private final ExecutorService io = Executors.newSingleThreadExecutor(new ThreadFactory() {
      @Override
      public Thread newThread(Runnable runnable) {
         Thread thread = new Thread(runnable, "augustus-music-io");
         thread.setDaemon(true);
         return thread;
      }
   });
   private final Random random = new Random();
   private final ArrayDeque<Integer> history = new ArrayDeque<Integer>();
   private volatile List<Track> queue = Collections.emptyList();
   private volatile List<LyricLine> lyrics = Collections.emptyList();
   private volatile Track current;
   private volatile int cursor = -1;
   private volatile String loadedFolder = "";
   private volatile String scanError;
   private volatile boolean shuffle;

   private MusicPlayerManager() {
      this.engine.setListener(new LocalAudioEngine.Listener() {
         @Override
         public void onTrackEnded() {
            io.execute(new Runnable() {
               @Override
               public void run() {
                  playNextInternal();
               }
            });
         }
      });
      Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
         @Override
         public void run() {
            engine.dispose();
            io.shutdownNow();
         }
      }, "augustus-music-shutdown"));
   }

   public static MusicPlayerManager get() {
      return INSTANCE;
   }

   public void setShuffle(boolean value) {
      this.shuffle = value;
   }

   public void setVolume(float value) {
      this.engine.setVolume(value);
   }

   public void setFFmpegPath(String value) {
      this.engine.setFFmpegPath(value);
   }

   public boolean isPlaying() {
      return this.engine.isPlaying();
   }

   public boolean hasTrack() {
      return this.current != null;
   }

   public Track currentTrack() {
      return this.current;
   }

   public String currentName() {
      Track track = this.current;
      return track == null ? "" : track.name;
   }

   public List<LyricLine> lyrics() {
      return this.lyrics;
   }

   public long positionMs() {
      return this.engine.positionMs();
   }

   public String error() {
      String audio = this.engine.error();
      return audio != null ? audio : this.scanError;
   }

   public void togglePlayback(final String folder) {
      this.io.execute(new Runnable() {
         @Override
         public void run() {
            boolean changed = ensureLoaded(folder, false);
            if (changed) {
               history.clear();
               if (queue.isEmpty()) {
                  engine.stop();
                  current = null;
                  lyrics = Collections.emptyList();
                  return;
               }
               playNextInternal();
               return;
            }
            if (engine.isEnded()) {
               playNextInternal();
            } else if (engine.hasTrack()) {
               if (engine.isPlaying()) {
                  engine.pause();
               } else {
                  engine.resume();
               }
            } else {
               playNextInternal();
            }
         }
      });
   }

   public void next(final String folder) {
      this.io.execute(new Runnable() {
         @Override
         public void run() {
            if (ensureLoaded(folder, false)) {
               history.clear();
            }
            playNextInternal();
         }
      });
   }

   public void previous(final String folder) {
      this.io.execute(new Runnable() {
         @Override
         public void run() {
            if (ensureLoaded(folder, false)) {
               history.clear();
            }
            if (queue.isEmpty()) {
               return;
            }
            int index;
            if (!history.isEmpty()) {
               index = history.pop().intValue();
            } else if (cursor >= 0) {
               index = (cursor - 1 + queue.size()) % queue.size();
            } else {
               index = shuffle ? randomIndex(-1) : 0;
            }
            playIndex(index);
         }
      });
   }

   public void rescan(final String folder) {
      this.io.execute(new Runnable() {
         @Override
         public void run() {
            ensureLoaded(folder, true);
         }
      });
   }

   public void pause() {
      this.engine.pause();
   }

   private boolean ensureLoaded(String folder, boolean force) {
      String wanted = folder == null ? "" : folder.trim();
      if (wanted.length() >= 2 && wanted.startsWith("\"") && wanted.endsWith("\"")) {
         wanted = wanted.substring(1, wanted.length() - 1);
      }
      boolean same = wanted.equals(this.loadedFolder);
      if (!force && same && !this.queue.isEmpty()) {
         return false;
      }
      if (!force && same && this.queue.isEmpty() && this.scanError == null) {
         return false;
      }
      boolean changed = !same || force;
      this.scanError = null;
      this.loadedFolder = wanted;
      File root = new File(wanted);
      if (wanted.isEmpty() || !root.isDirectory()) {
         this.queue = Collections.emptyList();
         this.cursor = -1;
         this.scanError = "Music folder not found";
         return changed;
      }

      List<File> files = new ArrayList<File>();
      Set<String> visited = new HashSet<String>();
      ArrayDeque<File> pending = new ArrayDeque<File>();
      pending.add(root);
      while (!pending.isEmpty() && files.size() < MAX_FILES) {
         File directory = pending.removeFirst();
         try {
            String canonical = directory.getCanonicalPath();
            if (!visited.add(canonical)) {
               continue;
            }
         } catch (Exception ignored) {
            continue;
         }
         File[] children = directory.listFiles();
         if (children == null) {
            continue;
         }
         for (File child : children) {
            if (child.isDirectory()) {
               pending.addLast(child);
            } else if (supported(child.getName())) {
               files.add(child);
               if (files.size() >= MAX_FILES) {
                  break;
               }
            }
         }
      }
      Collections.sort(files, new Comparator<File>() {
         @Override
         public int compare(File a, File b) {
            return a.getAbsolutePath().compareToIgnoreCase(b.getAbsolutePath());
         }
      });
      List<Track> tracks = new ArrayList<Track>(files.size());
      for (File file : files) {
         tracks.add(new Track(file));
      }
      this.queue = Collections.unmodifiableList(tracks);
      this.cursor = -1;
      Track active = this.current;
      if (active != null) {
         for (int i = 0; i < tracks.size(); i++) {
            if (tracks.get(i).file.equals(active.file)) {
               this.cursor = i;
               break;
            }
         }
      }
      if (tracks.isEmpty() && this.scanError == null) {
         this.scanError = "No playable music files in folder";
      }
      return changed;
   }

   private static boolean supported(String name) {
      String lower = name.toLowerCase(Locale.ROOT);
      return lower.endsWith(".mp3") || lower.endsWith(".flac") || lower.endsWith(".wav")
         || lower.endsWith(".ogg") || lower.endsWith(".m4a") || lower.endsWith(".aac")
         || lower.endsWith(".opus");
   }

   private void playNextInternal() {
      if (this.queue.isEmpty()) {
         return;
      }
      int next;
      if (this.shuffle) {
         next = randomIndex(this.cursor);
      } else {
         next = this.cursor < 0 ? 0 : (this.cursor + 1) % this.queue.size();
      }
      if (this.cursor >= 0 && this.cursor < this.queue.size()) {
         this.history.push(Integer.valueOf(this.cursor));
         while (this.history.size() > 64) {
            this.history.removeLast();
         }
      }
      playIndex(next);
   }

   private int randomIndex(int avoid) {
      int size = this.queue.size();
      if (size <= 1) {
         return 0;
      }
      int value;
      do {
         value = this.random.nextInt(size);
      } while (value == avoid);
      return value;
   }

   private void playIndex(int index) {
      if (index < 0 || index >= this.queue.size()) {
         return;
      }
      Track track = this.queue.get(index);
      if (!track.parsed) {
         track.lyrics = Collections.unmodifiableList(EmbeddedLyrics.read(track.file));
         track.parsed = true;
      }
      this.cursor = index;
      this.lyrics = track.lyrics;
      this.current = track;
      this.engine.play(track.file);
   }

   public static final class Track {
      public final File file;
      public final String name;
      volatile List<LyricLine> lyrics = Collections.emptyList();
      volatile boolean parsed;

      Track(File file) {
         this.file = file;
         String value = file.getName();
         int dot = value.lastIndexOf('.');
         this.name = dot > 0 ? value.substring(0, dot) : value;
      }
   }
}
