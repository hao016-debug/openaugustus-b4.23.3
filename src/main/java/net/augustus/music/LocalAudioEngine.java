package net.augustus.music;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.Obuffer;
import javazoom.jl.decoder.SampleBuffer;

/**
 * Local MP3 playback adapted from NeoRaven's AudioEngine. A private JLayer decoder
 * writes PCM to a Java Sound line, which coexists with Minecraft's OpenAL mixer.
 */
public final class LocalAudioEngine {
   public interface Listener {
      void onTrackEnded();
   }

   private static final int LINE_BUFFER_FRAMES = 8192;
   private final Object lock = new Object();
   private volatile boolean disposed;
   private volatile boolean wantPlay;
   private volatile File file;
   private volatile long trackSerial;
   private volatile long endedSerial = -1L;
   private volatile long positionMs;
   private volatile float volume = 0.8F;
   private volatile String error;
   private volatile Thread thread;
   private volatile SourceDataLine line;
   private volatile Listener listener;
   private volatile String ffmpegPath = "";
   private volatile String resolvedFfmpeg;

   public void setListener(Listener listener) {
      this.listener = listener;
   }

   public void setVolume(float value) {
      this.volume = clamp(value, 0.0F, 1.0F);
   }

   public void setFFmpegPath(String value) {
      String next = value == null ? "" : value.trim();
      if (!this.ffmpegPath.equals(next)) {
         this.ffmpegPath = next;
         this.resolvedFfmpeg = null;
      }
   }

   public long positionMs() {
      return this.positionMs;
   }

   public String error() {
      return this.error;
   }

   public boolean hasTrack() {
      return this.file != null;
   }

   public boolean isEnded() {
      return this.file != null && this.endedSerial == this.trackSerial;
   }

   public boolean isPlaying() {
      return this.wantPlay && this.file != null && this.endedSerial != this.trackSerial;
   }

   public void play(File target) {
      if (target == null || !target.isFile()) {
         this.error = "missing audio file";
         return;
      }
      synchronized (this.lock) {
         this.file = target;
         this.positionMs = 0L;
         this.wantPlay = true;
         this.error = null;
         this.endedSerial = -1L;
         this.trackSerial++;
         this.ensureThread();
         this.lock.notifyAll();
      }
   }

   public void pause() {
      this.wantPlay = false;
   }

   public void resume() {
      if (this.file == null) {
         return;
      }
      synchronized (this.lock) {
         if (this.endedSerial == this.trackSerial) {
            this.positionMs = 0L;
            this.endedSerial = -1L;
            this.trackSerial++;
         }
         this.wantPlay = true;
         this.lock.notifyAll();
      }
   }

   public void stop() {
      synchronized (this.lock) {
         this.wantPlay = false;
         this.file = null;
         this.endedSerial = -1L;
         this.positionMs = 0L;
         this.trackSerial++;
         this.lock.notifyAll();
      }
   }

   public void dispose() {
      this.disposed = true;
      this.stop();
      Thread worker = this.thread;
      if (worker != null) {
         worker.interrupt();
      }
   }

   private void ensureThread() {
      if (this.thread != null && this.thread.isAlive()) {
         return;
      }
      Thread worker = new Thread(new Runnable() {
         @Override
         public void run() {
            loop();
         }
      }, "augustus-music-player");
      worker.setDaemon(true);
      worker.setPriority(Thread.NORM_PRIORITY + 1);
      this.thread = worker;
      worker.start();
   }

   private void loop() {
      while (!this.disposed) {
         File target;
         long serial;
         synchronized (this.lock) {
            while (!this.disposed && this.file == null) {
               try {
                  this.lock.wait(200L);
               } catch (InterruptedException ignored) {
                  if (this.disposed) {
                     return;
                  }
               }
            }
            target = this.file;
            serial = this.trackSerial;
         }
         if (this.disposed || target == null) {
            continue;
         }
         if (serial == this.endedSerial) {
            sleep(120L);
            continue;
         }
         try {
            this.runTrack(target, serial);
         } catch (Throwable error) {
            this.error = error.getClass().getSimpleName()
               + (error.getMessage() == null ? "" : ": " + error.getMessage());
            this.wantPlay = false;
            this.closeLine();
            sleep(120L);
         }
      }
      this.closeLine();
   }

   private void runTrack(File target, long serial) throws Exception {
      if (target.getName().toLowerCase(Locale.ROOT).endsWith(".mp3")) {
         this.runMp3Track(target, serial);
      } else {
         this.runFfmpegTrack(target, serial);
      }
   }

   private void runMp3Track(File target, long serial) throws Exception {
      this.error = null;
      Bitstream stream = null;
      SourceDataLine output = null;
      try {
         stream = new Bitstream(new BufferedInputStream(new FileInputStream(target), 256 * 1024));
         Header header = stream.readFrame();
         if (header == null) {
            throw new IOException("no mp3 frame");
         }
         Decoder decoder = new Decoder();
         SampleBuffer buffer = decode(decoder, header, stream);
         if (buffer == null) {
            throw new IOException("unsupported mp3 frame");
         }
         int frequency = decoder.getOutputFrequency() > 0 ? decoder.getOutputFrequency() : 44100;
         int channels = Math.max(1, Math.min(2, decoder.getOutputChannels()));
         AudioFormat format = new AudioFormat(frequency, 16, channels, true, false);
         output = (SourceDataLine)AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, format));
         output.open(format, LINE_BUFFER_FRAMES * channels * 2);
         output.start();
         this.line = output;

         long playedFrames = 0L;
         float gain = 0.0F;
         float gainStep = 256.0F / Math.max(1, frequency);
         byte[] pcm = new byte[1152 * 2 * 2];
         while (!this.disposed) {
            if (serial != this.trackSerial) {
               return;
            }
            if (!this.wantPlay) {
               sleep(25L);
               continue;
            }
            float targetGain = this.volume;
            gain = gain < targetGain ? Math.min(targetGain, gain + gainStep)
               : Math.max(targetGain, gain - gainStep);
            int interleaved = buffer.getBufferLength();
            int frames = Math.max(0, interleaved / Math.max(1, channels));
            int bytes = toPcm16(buffer.getBuffer(), interleaved, gain, pcm);
            if (bytes > 0) {
               output.write(pcm, 0, bytes);
            }
            playedFrames += frames;
            this.positionMs = playedFrames * 1000L / Math.max(1, frequency);
            Header next = stream.readFrame();
            if (next == null) {
               break;
            }
            buffer = decode(decoder, next, stream);
            if (buffer == null) {
               break;
            }
         }
         output.drain();
      } finally {
         closeQuietly(stream);
         if (this.line == output) {
            this.line = null;
         }
         close(output);
      }

      if (!this.disposed && serial == this.trackSerial && this.wantPlay) {
         this.endedSerial = serial;
         this.wantPlay = false;
         Listener callback = this.listener;
         if (callback != null) {
            try {
               callback.onTrackEnded();
            } catch (Throwable ignored) {
            }
         }
      }
   }

   private void runFfmpegTrack(File target, long serial) throws Exception {
      String executable = this.resolveFfmpeg();
      if (executable == null) {
         throw new IOException("FFmpeg not found (set FFmpegPath for FLAC)");
      }
      Process process = null;
      SourceDataLine output = null;
      Thread errorDrain = null;
      final ByteArrayOutputStream errors = new ByteArrayOutputStream();
      try {
         process = new ProcessBuilder(executable, "-nostdin", "-hide_banner", "-loglevel", "error",
            "-i", target.getAbsolutePath(), "-f", "s16le", "-acodec", "pcm_s16le",
            "-ar", "44100", "-ac", "2", "-").start();
         final InputStream errorStream = process.getErrorStream();
         errorDrain = new Thread(new Runnable() {
            @Override
            public void run() {
               byte[] buffer = new byte[1024];
               try {
                  int read;
                  while ((read = errorStream.read(buffer)) >= 0) {
                     synchronized (errors) {
                        if (errors.size() < 4096) {
                           errors.write(buffer, 0, read);
                        }
                     }
                  }
               } catch (IOException ignored) {
               }
            }
         }, "augustus-music-ffmpeg-log");
         errorDrain.setDaemon(true);
         errorDrain.start();

         AudioFormat format = new AudioFormat(44100.0F, 16, 2, true, false);
         output = (SourceDataLine)AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, format));
         output.open(format, LINE_BUFFER_FRAMES * 4);
         output.start();
         this.line = output;
         InputStream pcm = new BufferedInputStream(process.getInputStream(), 64 * 1024);
         byte[] buffer = new byte[8192];
         int buffered = 0;
         long playedFrames = 0L;
         float gain = 0.0F;
         float gainStep = 256.0F / 44100.0F;
         while (!this.disposed) {
            if (serial != this.trackSerial) {
               return;
            }
            if (!this.wantPlay) {
               sleep(25L);
               continue;
            }
            int read = pcm.read(buffer, buffered, buffer.length - buffered);
            if (read < 0) {
               break;
            }
            buffered += read;
            int complete = buffered & ~3;
            if (complete == 0) {
               continue;
            }
            float targetGain = this.volume;
            gain = gain < targetGain ? Math.min(targetGain, gain + gainStep)
               : Math.max(targetGain, gain - gainStep);
            applyGain16(buffer, complete, gain);
            output.write(buffer, 0, complete);
            playedFrames += complete / 4L;
            this.positionMs = playedFrames * 1000L / 44100L;
            int remaining = buffered - complete;
            if (remaining > 0) {
               System.arraycopy(buffer, complete, buffer, 0, remaining);
            }
            buffered = remaining;
         }
         output.drain();
         int exit = process.waitFor();
         if (errorDrain != null) {
            errorDrain.join(500L);
         }
         if (exit != 0 && serial == this.trackSerial && !this.disposed) {
            String detail;
            synchronized (errors) {
               detail = errors.toString("UTF-8").trim();
            }
            throw new IOException("FFmpeg decode failed" + (detail.isEmpty() ? "" : ": " + detail));
         }
      } finally {
         if (process != null && process.isAlive()) {
            process.destroy();
         }
         if (this.line == output) {
            this.line = null;
         }
         close(output);
      }

      if (!this.disposed && serial == this.trackSerial && this.wantPlay) {
         this.endedSerial = serial;
         this.wantPlay = false;
         Listener callback = this.listener;
         if (callback != null) {
            try {
               callback.onTrackEnded();
            } catch (Throwable ignored) {
            }
         }
      }
   }

   private String resolveFfmpeg() {
      String resolved = this.resolvedFfmpeg;
      if (resolved != null) {
         return resolved.isEmpty() ? null : resolved;
      }
      String configured = this.ffmpegPath;
      String result = null;
      if (configured != null && !configured.isEmpty()) {
         result = usableExecutable(configured);
      }
      if (result == null) {
         String environment = System.getenv("FFMPEG_PATH");
         if (environment != null && !environment.trim().isEmpty()) {
            result = usableExecutable(environment.trim());
         }
      }
      if (result == null) {
         result = usableExecutable("D:\\tools\\ffmpeg\\bin\\ffmpeg.exe");
      }
      if (result == null) {
         result = usableExecutable("ffmpeg");
      }
      this.resolvedFfmpeg = result == null ? "" : result;
      return result;
   }

   private static String usableExecutable(String candidate) {
      if (candidate == null || candidate.isEmpty()) {
         return null;
      }
      File file = new File(candidate);
      if (file.isFile()) {
         return file.getAbsolutePath();
      }
      if (candidate.indexOf('/') >= 0 || candidate.indexOf('\\') >= 0) {
         return null;
      }
      try {
         Process check = new ProcessBuilder(candidate, "-version").redirectErrorStream(true).start();
         check.getInputStream().close();
         return check.waitFor() == 0 ? candidate : null;
      } catch (Exception ignored) {
         return null;
      }
   }

   private static void applyGain16(byte[] pcm, int length, float gain) {
      if (Math.abs(gain - 1.0F) < 0.001F) {
         return;
      }
      for (int i = 0; i + 1 < length; i += 2) {
         int value = (short)((pcm[i] & 0xFF) | pcm[i + 1] << 8);
         int adjusted = (int)(value * gain);
         if (adjusted > 32767) {
            adjusted = 32767;
         } else if (adjusted < -32768) {
            adjusted = -32768;
         }
         pcm[i] = (byte)(adjusted & 0xFF);
         pcm[i + 1] = (byte)((adjusted >> 8) & 0xFF);
      }
   }

   private static SampleBuffer decode(Decoder decoder, Header header, Bitstream stream) throws Exception {
      Obuffer decoded = decoder.decodeFrame(header, stream);
      stream.closeFrame();
      return decoded instanceof SampleBuffer ? (SampleBuffer)decoded : null;
   }

   private static int toPcm16(short[] source, int interleaved, float gain, byte[] out) {
      int count = Math.min(Math.min(interleaved, source.length), out.length / 2);
      for (int i = 0; i < count; i++) {
         int value = (int)(source[i] * gain);
         if (value > 32767) {
            value = 32767;
         } else if (value < -32768) {
            value = -32768;
         }
         out[i * 2] = (byte)(value & 0xFF);
         out[i * 2 + 1] = (byte)((value >> 8) & 0xFF);
      }
      return count * 2;
   }

   private void closeLine() {
      SourceDataLine current = this.line;
      this.line = null;
      close(current);
   }

   private static void close(SourceDataLine output) {
      if (output != null) {
         try {
            output.stop();
            output.flush();
            output.close();
         } catch (Throwable ignored) {
         }
      }
   }

   private static void closeQuietly(Bitstream stream) {
      if (stream != null) {
         try {
            stream.close();
         } catch (Throwable ignored) {
         }
      }
   }

   private static void sleep(long millis) {
      try {
         Thread.sleep(millis);
      } catch (InterruptedException ignored) {
      }
   }

   private static float clamp(float value, float min, float max) {
      return value < min ? min : value > max ? max : value;
   }
}
