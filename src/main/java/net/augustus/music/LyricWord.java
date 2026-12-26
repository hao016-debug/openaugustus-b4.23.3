package net.augustus.music;

/** One sung fragment inside a lyric line. */
public final class LyricWord {
   public final long startMs;
   public final long endMs;
   public final String text;

   public LyricWord(long startMs, long endMs, String text) {
      this.startMs = startMs;
      this.endMs = Math.max(endMs, startMs);
      this.text = text == null ? "" : text;
   }

   public long duration() {
      return Math.max(1L, this.endMs - this.startMs);
   }

   public float progress(long positionMs) {
      if (positionMs <= this.startMs) {
         return 0.0F;
      }
      if (positionMs >= this.endMs) {
         return 1.0F;
      }
      return (float)(positionMs - this.startMs) / (float)this.duration();
   }
}
