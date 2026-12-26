package net.augustus.music;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses YRC, Enhanced LRC (A2/SPL) and ordinary line-timed LRC. */
public final class LyricsParser {
   private static final Pattern YRC_LINE = Pattern.compile("^\\[(\\d+),(\\d+)(?:,-?\\d+)?\\]");
   private static final Pattern YRC_WORD = Pattern.compile("\\((\\d+),(\\d+)(?:,-?\\d+)?\\)([^(]*)");
   private static final Pattern LRC_TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?\\]");
   private static final Pattern INLINE_TIME = Pattern.compile("[<\\[](\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?[>\\]]");
   private static final Pattern OFFSET = Pattern.compile("\\[offset:\\s*([-+]?\\d+)\\s*\\]", Pattern.CASE_INSENSITIVE);

   private LyricsParser() {
   }

   public static List<LyricLine> parse(String yrc, String lrc, String translation, String romanisation) {
      List<LyricLine> lines = parseYrc(yrc);
      if (lines.isEmpty()) {
         lines = parseLrc(lrc, offsetOf(lrc));
      }
      if (lines.isEmpty()) {
         return Collections.emptyList();
      }
      mergeAux(lines, parseLrc(translation, 0L), true);
      mergeAux(lines, parseLrc(romanisation, 0L), false);
      finish(lines);
      return lines;
   }

   private static List<LyricLine> parseYrc(String yrc) {
      List<LyricLine> lines = new ArrayList<LyricLine>();
      if (yrc == null || yrc.isEmpty()) {
         return lines;
      }
      for (String raw : yrc.replace("\r", "").split("\n")) {
         String line = raw.trim();
         Matcher header = YRC_LINE.matcher(line);
         if (line.isEmpty() || !header.find()) {
            continue;
         }
         long start;
         long duration;
         try {
            start = Long.parseLong(header.group(1));
            duration = Long.parseLong(header.group(2));
         } catch (NumberFormatException ignored) {
            continue;
         }
         List<LyricWord> words = new ArrayList<LyricWord>();
         StringBuilder text = new StringBuilder();
         Matcher word = YRC_WORD.matcher(line.substring(header.end()));
         while (word.find()) {
            String part = word.group(3);
            if (part.isEmpty()) {
               continue;
            }
            try {
               long wordStart = Long.parseLong(word.group(1));
               long wordDuration = Long.parseLong(word.group(2));
               words.add(new LyricWord(wordStart, wordStart + Math.max(1L, wordDuration), part));
               text.append(part);
            } catch (NumberFormatException ignored) {
            }
         }
         String plain = text.toString().trim();
         if (!plain.isEmpty()) {
            lines.add(new LyricLine(start, duration > 0L ? start + duration : start + 400L, plain, words));
         }
      }
      return lines;
   }

   private static long offsetOf(String lrc) {
      if (lrc == null) {
         return 0L;
      }
      Matcher matcher = OFFSET.matcher(lrc);
      if (matcher.find()) {
         try {
            return Long.parseLong(matcher.group(1));
         } catch (NumberFormatException ignored) {
         }
      }
      return 0L;
   }

   /**
    * Enhanced LRC is the primary lyric sheet. Plain line-timed rows in the same
    * payload are supplementary translations because they lack the inline
    * per-word/per-character timestamps.
    */
   private static List<LyricLine> parseLrc(String lrc, long offset) {
      if (lrc == null || lrc.isEmpty()) {
         return new ArrayList<LyricLine>();
      }
      List<EnhancedEntry> enhanced = new ArrayList<EnhancedEntry>();
      List<PlainEntry> plain = new ArrayList<PlainEntry>();
      for (String raw : lrc.replace("\r", "").split("\n")) {
         String line = raw.trim();
         if (line.isEmpty()) {
            continue;
         }
         Matcher times = LRC_TIME.matcher(line);
         List<Long> stamps = new ArrayList<Long>();
         int end = 0;
         while (times.find()) {
            if (times.start() != end) {
               break;
            }
            Long stamp = parseTime(times.group(1), times.group(2), times.group(3));
            if (stamp == null) {
               break;
            }
            stamps.add(Long.valueOf(stamp.longValue() + offset));
            end = times.end();
         }
         String remainder = line.substring(end).trim();
         if (stamps.isEmpty() || remainder.isEmpty()) {
            continue;
         }
         InlineLine inline = parseInline(remainder, stamps.get(0).longValue());
         if (inline.enhanced) {
            if (!inline.segments.isEmpty()) {
               enhanced.add(new EnhancedEntry(stamps.get(0).longValue(), inline.segments, inline.closeMs));
            }
         } else {
            for (Long stamp : stamps) {
               plain.add(new PlainEntry(stamp.longValue(), remainder));
            }
         }
      }

      if (!enhanced.isEmpty()) {
         Collections.sort(enhanced, new Comparator<EnhancedEntry>() {
            @Override
            public int compare(EnhancedEntry a, EnhancedEntry b) {
               return Long.compare(a.timeMs, b.timeMs);
            }
         });
         attachTranslations(enhanced, plain);
         return buildEnhanced(enhanced);
      }

      List<LyricLine> lines = new ArrayList<LyricLine>();
      plain.sort(new Comparator<PlainEntry>() {
         @Override
         public int compare(PlainEntry a, PlainEntry b) {
            return Long.compare(a.timeMs, b.timeMs);
         }
      });
      for (PlainEntry entry : plain) {
         lines.add(LyricLine.plain(entry.timeMs, entry.text));
      }
      return lines;
   }

   private static Long parseTime(String minutesText, String secondsText, String fraction) {
      try {
         long minutes = Long.parseLong(minutesText);
         long seconds = Long.parseLong(secondsText);
         long millis = 0L;
         if (fraction != null) {
            millis = Long.parseLong(fraction) * (fraction.length() == 1 ? 100L
               : fraction.length() == 2 ? 10L : 1L);
         }
         return Long.valueOf(minutes * 60000L + seconds * 1000L + millis);
      } catch (NumberFormatException ignored) {
         return null;
      }
   }

   private static InlineLine parseInline(String text, long lineStartMs) {
      Matcher matcher = INLINE_TIME.matcher(text);
      List<InlineSegment> segments = new ArrayList<InlineSegment>();
      boolean found = false;
      int markerStart = -1;
      long markerTime = 0L;
      int textStart = 0;
      Long closeMs = null;
      while (matcher.find()) {
         Long parsed = parseTime(matcher.group(1), matcher.group(2), matcher.group(3));
         if (parsed == null) {
            continue;
         }
         if (!found) {
            String prefix = text.substring(0, matcher.start());
            if (!prefix.trim().isEmpty()) {
               segments.add(new InlineSegment(lineStartMs, prefix));
            }
            found = true;
         } else {
            String segment = text.substring(textStart, matcher.start());
            if (!segment.trim().isEmpty()) {
               segments.add(new InlineSegment(markerTime, segment));
            } else if (segments.size() > 0) {
               closeMs = Long.valueOf(markerTime);
            }
         }
         markerStart = matcher.start();
         markerTime = parsed.longValue();
         textStart = matcher.end();
      }
      if (!found) {
         return new InlineLine(false, segments, null);
      }
      String tail = text.substring(textStart);
      if (!tail.trim().isEmpty()) {
         segments.add(new InlineSegment(markerTime, tail));
      } else if (segments.size() > 0) {
         closeMs = Long.valueOf(markerTime);
      }
      // markerStart is intentionally read here only to keep the regex path explicit.
      if (markerStart < 0) {
         return new InlineLine(false, segments, null);
      }
      return new InlineLine(true, segments, closeMs);
   }

   private static void attachTranslations(List<EnhancedEntry> enhanced, List<PlainEntry> plain) {
      if (plain.isEmpty()) {
         return;
      }
      Collections.sort(plain, new Comparator<PlainEntry>() {
         @Override
         public int compare(PlainEntry a, PlainEntry b) {
            return Long.compare(a.timeMs, b.timeMs);
         }
      });
      boolean[] used = new boolean[enhanced.size()];
      for (PlainEntry entry : plain) {
         int best = -1;
         long bestDistance = Long.MAX_VALUE;
         for (int i = 0; i < enhanced.size(); i++) {
            if (used[i]) {
               continue;
            }
            EnhancedEntry main = enhanced.get(i);
            if (entry.text.equals(main.text())) {
               continue;
            }
            long distance = Math.abs(entry.timeMs - main.timeMs);
            if (distance <= 2000L && distance < bestDistance) {
               bestDistance = distance;
               best = i;
            }
         }
         if (best >= 0) {
            used[best] = true;
            EnhancedEntry main = enhanced.get(best);
            if (main.translation == null || main.translation.isEmpty()) {
               main.translation = entry.text;
            } else if (main.romanisation == null || main.romanisation.isEmpty()) {
               main.romanisation = entry.text;
            }
         }
      }
   }

   private static List<LyricLine> buildEnhanced(List<EnhancedEntry> entries) {
      List<LyricLine> result = new ArrayList<LyricLine>();
      for (int i = 0; i < entries.size(); i++) {
         EnhancedEntry entry = entries.get(i);
         long nextLine = i + 1 < entries.size() ? entries.get(i + 1).timeMs : entry.timeMs + 12000L;
         long end = entry.closeMs != null && entry.closeMs.longValue() > entry.segments.get(entry.segments.size() - 1).timeMs
            ? entry.closeMs.longValue() : Math.max(entry.timeMs + 400L, nextLine);
         List<LyricWord> words = new ArrayList<LyricWord>();
         for (int w = 0; w < entry.segments.size(); w++) {
            InlineSegment segment = entry.segments.get(w);
            long wordEnd = w + 1 < entry.segments.size() ? entry.segments.get(w + 1).timeMs : end;
            words.add(new LyricWord(segment.timeMs, Math.max(segment.timeMs + 1L, wordEnd), segment.text.trim()));
         }
         LyricLine line = new LyricLine(entry.timeMs, end, entry.text(), words);
         line.translation = entry.translation == null ? "" : entry.translation;
         line.romanisation = entry.romanisation == null ? "" : entry.romanisation;
         result.add(line);
      }
      return result;
   }

   private static void mergeAux(List<LyricLine> lines, List<LyricLine> auxiliary, boolean translation) {
      if (lines.isEmpty() || auxiliary.isEmpty()) {
         return;
      }
      Map<Long, String> byTime = new HashMap<Long, String>();
      for (LyricLine line : auxiliary) {
         byTime.put(line.timeMs, line.text);
      }
      for (LyricLine line : lines) {
         String text = byTime.get(line.timeMs);
         if (text == null && byTime.size() == 1) {
            text = byTime.values().iterator().next();
         }
         if (text == null || text.isEmpty() || text.equals(line.text)) {
            continue;
         }
         if (translation) {
            line.translation = text;
         } else {
            line.romanisation = text;
         }
      }
   }

   private static void finish(List<LyricLine> lines) {
      for (int i = 0; i < lines.size(); i++) {
         LyricLine line = lines.get(i);
         long next = i + 1 < lines.size() ? lines.get(i + 1).timeMs : 0L;
         if (next > line.timeMs) {
            line.endMs = Math.min(next, line.timeMs + 12000L);
         }
         if (!line.hasWords()) {
            line.words.addAll(distribute(line));
         }
      }
   }

   private static List<LyricWord> distribute(LyricLine line) {
      List<String> tokens = tokenise(line.text);
      List<LyricWord> words = new ArrayList<LyricWord>();
      if (tokens.isEmpty()) {
         return words;
      }
      int totalWeight = 0;
      int[] weights = new int[tokens.size()];
      for (int i = 0; i < tokens.size(); i++) {
         String token = tokens.get(i);
         int weight = 1;
         for (int c = 0; c < token.length(); c++) {
            if (isWide(token.charAt(c))) {
               weight = 2;
               break;
            }
         }
         weights[i] = weight;
         totalWeight += weight;
      }
      long duration = Math.max(400L, line.endMs - line.timeMs);
      long cursor = line.timeMs;
      for (int i = 0; i < tokens.size(); i++) {
         long span = duration * weights[i] / Math.max(1, totalWeight);
         long end = i == tokens.size() - 1 ? line.timeMs + duration : cursor + span;
         words.add(new LyricWord(cursor, end, tokens.get(i)));
         cursor = end;
      }
      return words;
   }

   private static List<String> tokenise(String text) {
      List<String> tokens = new ArrayList<String>();
      if (text == null || text.isEmpty()) {
         return tokens;
      }
      StringBuilder current = new StringBuilder();
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (isWide(c)) {
            if (current.length() > 0) {
               tokens.add(current.toString());
               current.setLength(0);
            }
            tokens.add(String.valueOf(c));
         } else if (c == ' ') {
            current.append(c);
            tokens.add(current.toString());
            current.setLength(0);
         } else {
            current.append(c);
         }
      }
      if (current.length() > 0) {
         tokens.add(current.toString());
      }
      return tokens;
   }

   private static boolean isWide(char c) {
      return c >= 0x2E80 && c <= 0x9FFF || c >= 0xAC00 && c <= 0xD7AF
         || c >= 0xF900 && c <= 0xFAFF || c >= 0xFF00 && c <= 0xFF60;
   }

   private static final class InlineSegment {
      final long timeMs;
      final String text;

      InlineSegment(long timeMs, String text) {
         this.timeMs = timeMs;
         this.text = text;
      }
   }

   private static final class InlineLine {
      final boolean enhanced;
      final List<InlineSegment> segments;
      final Long closeMs;

      InlineLine(boolean enhanced, List<InlineSegment> segments, Long closeMs) {
         this.enhanced = enhanced;
         this.segments = segments;
         this.closeMs = closeMs;
      }
   }

   private static final class EnhancedEntry {
      final long timeMs;
      final List<InlineSegment> segments;
      final Long closeMs;
      String translation;
      String romanisation;

      EnhancedEntry(long timeMs, List<InlineSegment> segments, Long closeMs) {
         this.timeMs = timeMs;
         this.segments = segments;
         this.closeMs = closeMs;
      }

      String text() {
         StringBuilder builder = new StringBuilder();
         for (int i = 0; i < this.segments.size(); i++) {
            builder.append(this.segments.get(i).text);
         }
         return builder.toString().trim();
      }
   }

   private static final class PlainEntry {
      final long timeMs;
      final String text;

      PlainEntry(long timeMs, String text) {
         this.timeMs = timeMs;
         this.text = text;
      }
   }
}
