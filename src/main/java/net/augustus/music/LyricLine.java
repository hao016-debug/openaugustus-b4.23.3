package net.augustus.music;

import java.util.ArrayList;
import java.util.List;

/** One displayed lyric line with optional word timings. */
public final class LyricLine {
   public final long timeMs;
   public long endMs;
   public final String text;
   public String translation = "";
   public String romanisation = "";
   public final List<LyricWord> words;

   public LyricLine(long timeMs, long endMs, String text, List<LyricWord> words) {
      this.timeMs = timeMs;
      this.endMs = Math.max(endMs, timeMs + 400L);
      this.text = text == null ? "" : text;
      this.words = words == null ? new ArrayList<LyricWord>() : words;
   }

   public static LyricLine plain(long timeMs, String text) {
      return new LyricLine(timeMs, timeMs + 400L, text, new ArrayList<LyricWord>());
   }

   public float progress(long positionMs) {
      long duration = Math.max(1L, this.endMs - this.timeMs);
      if (positionMs <= this.timeMs) {
         return 0.0F;
      }
      if (positionMs >= this.endMs) {
         return 1.0F;
      }
      return (float)(positionMs - this.timeMs) / (float)duration;
   }

   public boolean hasWords() {
      return !this.words.isEmpty();
   }
}
