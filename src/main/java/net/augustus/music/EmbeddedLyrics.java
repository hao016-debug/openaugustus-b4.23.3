package net.augustus.music;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Reads timed lyrics from ID3v2 USLT, SYLT and lyric TXXX frames. */
public final class EmbeddedLyrics {
   private static final int MAX_TAG_BYTES = 16 * 1024 * 1024;
   private static final Charset ISO = Charset.forName("ISO-8859-1");
   private static final Charset UTF8 = Charset.forName("UTF-8");
   private static final Charset UTF16LE = Charset.forName("UTF-16LE");
   private static final Charset UTF16BE = Charset.forName("UTF-16BE");

   private EmbeddedLyrics() {
   }

   public static List<LyricLine> read(File file) {
      if (file == null || !file.isFile()) {
         return Collections.emptyList();
      }
      try (FileInputStream input = new FileInputStream(file)) {
         byte[] header = new byte[10];
         if (readFully(input, header, 0, 4) < 4) {
            return Collections.emptyList();
         }
         if (header[0] == 'f' && header[1] == 'L' && header[2] == 'a' && header[3] == 'C') {
            return readFlac(input);
         }
         if (header[0] != 'I' || header[1] != 'D' || header[2] != '3' || readFully(input, header, 4, 6) < 6) {
            return Collections.emptyList();
         }
         int major = header[3] & 0xFF;
         if (major != 3 && major != 4) {
            return Collections.emptyList();
         }
         int tagSize = synchsafe(header, 6);
         if (tagSize <= 0 || tagSize > MAX_TAG_BYTES) {
            return Collections.emptyList();
         }
         byte[] tag = new byte[tagSize];
         if (readFully(input, tag, 0, tag.length) < tag.length) {
            return Collections.emptyList();
         }
         if ((header[5] & 0x80) != 0) {
            tag = deUnsync(tag, 0, tag.length);
         }
         return parseTag(tag, major, (header[5] & 0x40) != 0);
      } catch (Throwable ignored) {
         return Collections.emptyList();
      }
   }

   private static List<LyricLine> readFlac(FileInputStream input) throws Exception {
      byte[] header = new byte[4];
      while (readFully(input, header, 0, 4) == 4) {
         boolean last = (header[0] & 0x80) != 0;
         int type = header[0] & 0x7F;
         int length = (header[1] & 0xFF) << 16 | (header[2] & 0xFF) << 8 | header[3] & 0xFF;
         if (length < 0 || length > MAX_TAG_BYTES) {
            return Collections.emptyList();
         }
         byte[] block = new byte[length];
         if (length > 0 && readFully(input, block, 0, length) < length) {
            return Collections.emptyList();
         }
         if (type == 4) {
            List<LyricLine> lines = parseVorbisComments(block);
            if (!lines.isEmpty()) {
               return lines;
            }
         }
         if (last) {
            break;
         }
      }
      return Collections.emptyList();
   }

   private static List<LyricLine> parseVorbisComments(byte[] data) {
      int vendorLength = littleEndianInt(data, 0);
      if (vendorLength < 0 || vendorLength > data.length - 8) {
         return Collections.emptyList();
      }
      int pos = 4 + vendorLength;
      int count = littleEndianInt(data, pos);
      pos += 4;
      if (count < 0 || count > 4096) {
         return Collections.emptyList();
      }
      String lyrics = null;
      String translation = null;
      for (int i = 0; i < count && pos + 4 <= data.length; i++) {
         int length = littleEndianInt(data, pos);
         pos += 4;
         if (length < 0 || length > data.length - pos) {
            break;
         }
         String comment = new String(data, pos, length, UTF8);
         pos += length;
         int equals = comment.indexOf('=');
         if (equals <= 0) {
            continue;
         }
         String key = comment.substring(0, equals).trim().toUpperCase(Locale.ROOT);
         String value = comment.substring(equals + 1);
         if (lyrics == null && (key.equals("LYRICS") || key.equals("UNSYNCEDLYRICS")
            || key.equals("UNSYNCED LYRICS") || key.equals("LYRIC") || key.equals("SONGLYRICS"))) {
            lyrics = value;
         } else if (translation == null && (key.equals("LYRICS_TRANSLATION")
            || key.equals("TRANSLATION") || key.equals("TRANSLATEDLYRICS"))) {
            translation = value;
         }
      }
      if (lyrics == null || lyrics.trim().isEmpty()) {
         return Collections.emptyList();
      }
      return LyricsParser.parse(null, lyrics, translation, null);
   }

   private static int littleEndianInt(byte[] data, int offset) {
      if (offset < 0 || offset + 4 > data.length) {
         return -1;
      }
      return (data[offset] & 0xFF) | (data[offset + 1] & 0xFF) << 8
         | (data[offset + 2] & 0xFF) << 16 | data[offset + 3] << 24;
   }

   private static List<LyricLine> parseTag(byte[] tag, int major, boolean extended) {
      int pos = 0;
      if (extended && tag.length >= 4) {
         int size = major == 4 ? synchsafe(tag, 0) : bigEndianInt(tag, 0) + 4;
         if (size > 0 && size <= tag.length) {
            pos = size;
         }
      }
      String uslt = null;
      String txxx = null;
      List<LyricLine> sylt = Collections.emptyList();
      List<LyricLine> syltFallback = Collections.emptyList();

      while (pos + 10 <= tag.length) {
         String id = ascii(tag, pos, 4);
         if (!frameId(id)) {
            break;
         }
         int size = major == 4 ? synchsafe(tag, pos + 4) : bigEndianInt(tag, pos + 4);
         if (size <= 0 || pos + 10 + size > tag.length) {
            break;
         }
         int flags = tag[pos + 9] & 0xFF;
         byte[] payload = copy(tag, pos + 10, size);
         pos += 10 + size;

         if (major == 3 && (flags & 0xE0) != 0) {
            continue;
         }
         if (major == 4) {
            if ((flags & 0x0C) != 0) {
               continue;
            }
            if ((flags & 0x02) != 0) {
               payload = deUnsync(payload, 0, payload.length);
            }
            int skip = ((flags & 0x40) != 0 ? 1 : 0) + ((flags & 0x01) != 0 ? 4 : 0);
            if (skip > 0) {
               if (skip >= payload.length) {
                  continue;
               }
               payload = copy(payload, skip, payload.length - skip);
            }
         }

         try {
            if (id.equals("USLT") && uslt == null) {
               uslt = parseUslt(payload);
            } else if (id.equals("TXXX") && txxx == null) {
               txxx = parseLyricTxxx(payload);
            } else if (id.equals("SYLT") && sylt.isEmpty()) {
               sylt = parseSylt(payload);
            }
         } catch (Throwable ignored) {
         }
         if (sylt.isEmpty() && syltFallback.isEmpty() && id.equals("USLT") && uslt != null) {
            List<LyricLine> parsed = LyricsParser.parse(null, uslt, null, null);
            if (!parsed.isEmpty()) {
               syltFallback = parsed;
            }
         }
      }

      if (!sylt.isEmpty()) {
         return sylt;
      }
      if (uslt != null) {
         List<LyricLine> parsed = LyricsParser.parse(null, uslt, null, null);
         if (!parsed.isEmpty()) {
            return parsed;
         }
      }
      if (txxx != null) {
         List<LyricLine> parsed = LyricsParser.parse(null, txxx, null, null);
         if (!parsed.isEmpty()) {
            return parsed;
         }
      }
      return syltFallback;
   }

   private static String parseUslt(byte[] data) {
      if (data.length < 4) {
         return null;
      }
      int encoding = data[0] & 0xFF;
      int start = 4;
      int end = terminator(data, start, encoding);
      if (end < 0) {
         return null;
      }
      boolean be = encoding == 1 && bomBigEndian(data, start);
      int textStart = end + terminatorLength(encoding);
      return clean(decodeText(data, textStart, data.length - textStart, encoding, be));
   }

   private static String parseLyricTxxx(byte[] data) {
      if (data.length < 2) {
         return null;
      }
      int encoding = data[0] & 0xFF;
      int end = terminator(data, 1, encoding);
      if (end < 0) {
         return null;
      }
      boolean be = encoding == 1 && bomBigEndian(data, 1);
      String description = decodeText(data, 1, end - 1, encoding, be).toLowerCase(Locale.ROOT);
      if (!description.contains("lyric") && !description.contains("unsync")) {
         return null;
      }
      int start = end + terminatorLength(encoding);
      return clean(decodeText(data, start, data.length - start, encoding, be));
   }

   private static List<LyricLine> parseSylt(byte[] data) {
      List<LyricLine> result = new ArrayList<LyricLine>();
      if (data.length < 6) {
         return result;
      }
      int encoding = data[0] & 0xFF;
      int timestampFormat = data[4] & 0xFF;
      int pos = 6;
      int descriptor = terminator(data, pos, encoding);
      if (descriptor < 0) {
         return result;
      }
      boolean be = encoding == 1 && bomBigEndian(data, pos);
      pos = descriptor + terminatorLength(encoding);
      List<SyncedText> synced = new ArrayList<SyncedText>();
      while (pos < data.length) {
         int textEnd = terminator(data, pos, encoding);
         if (textEnd < 0 || textEnd + terminatorLength(encoding) + 4 > data.length) {
            break;
         }
         String text = decodeText(data, pos, textEnd - pos, encoding, be);
         int stampPos = textEnd + terminatorLength(encoding);
         long stamp = bigEndianInt(data, stampPos) & 0xFFFFFFFFL;
         long timeMs = timestampFormat == 2 ? stamp : stamp * 26L;
         if (!text.isEmpty()) {
            synced.add(new SyncedText(timeMs, text));
         }
         pos = stampPos + 4;
      }
      if (synced.isEmpty()) {
         return result;
      }

      Collections.sort(synced);
      List<LyricWord> words = new ArrayList<LyricWord>();
      StringBuilder lineText = new StringBuilder();
      long lineStart = synced.get(0).timeMs;
      for (int i = 0; i < synced.size(); i++) {
         SyncedText item = synced.get(i);
         long next = i + 1 < synced.size() ? synced.get(i + 1).timeMs : item.timeMs + 800L;
         long end = Math.max(item.timeMs + 1L, next);
         if (words.size() > 0 && (item.timeMs - lineStart > 6000L || lineText.length() > 58)) {
            flushLine(result, lineStart, item.timeMs, lineText, words);
            words = new ArrayList<LyricWord>();
            lineText.setLength(0);
            lineStart = item.timeMs;
         }
         boolean newline = item.text.indexOf('\n') >= 0 || item.text.indexOf('\r') >= 0;
         String cleanText = item.text.replace("\r", "").replace("\n", "");
         if (cleanText.length() > 0) {
            words.add(new LyricWord(item.timeMs, end, cleanText));
            lineText.append(cleanText);
         }
         String plain = cleanText.trim();
         boolean punctuation = plain.endsWith("。") || plain.endsWith("！") || plain.endsWith("？")
            || plain.endsWith(".") || plain.endsWith("!") || plain.endsWith("?");
         if (newline || punctuation) {
            flushLine(result, lineStart, end, lineText, words);
            words = new ArrayList<LyricWord>();
            lineText.setLength(0);
            if (i + 1 < synced.size()) {
               lineStart = synced.get(i + 1).timeMs;
            }
         }
      }
      if (lineText.length() > 0) {
         long end = synced.get(synced.size() - 1).timeMs + 800L;
         flushLine(result, lineStart, end, lineText, words);
      }
      return result;
   }

   private static void flushLine(List<LyricLine> result, long start, long end,
                                 StringBuilder text, List<LyricWord> words) {
      String value = text.toString().trim();
      if (!value.isEmpty() && !words.isEmpty()) {
         result.add(new LyricLine(start, Math.max(end, start + 400L), value, new ArrayList<LyricWord>(words)));
      }
   }

   private static int terminator(byte[] data, int from, int encoding) {
      if (encoding == 1 || encoding == 2) {
         for (int i = from; i + 1 < data.length; i += 2) {
            if (data[i] == 0 && data[i + 1] == 0) {
               return i;
            }
         }
         return -1;
      }
      for (int i = from; i < data.length; i++) {
         if (data[i] == 0) {
            return i;
         }
      }
      return -1;
   }

   private static int terminatorLength(int encoding) {
      return encoding == 1 || encoding == 2 ? 2 : 1;
   }

   private static boolean bomBigEndian(byte[] data, int offset) {
      return offset + 1 < data.length && (data[offset] & 0xFF) == 0xFE && (data[offset + 1] & 0xFF) == 0xFF;
   }

   private static String decodeText(byte[] data, int offset, int length, int encoding, boolean bigEndianHint) {
      if (offset < 0 || length <= 0 || offset >= data.length) {
         return "";
      }
      length = Math.min(length, data.length - offset);
      if (encoding == 0) {
         return new String(data, offset, length, ISO);
      }
      if (encoding == 2) {
         return new String(data, offset, length, UTF16BE);
      }
      if (encoding == 3) {
         return new String(data, offset, length, UTF8);
      }
      if (encoding == 1) {
         boolean big = bigEndianHint;
         if (length >= 2) {
            int a = data[offset] & 0xFF;
            int b = data[offset + 1] & 0xFF;
            if (a == 0xFE && b == 0xFF) {
               big = true;
               offset += 2;
               length -= 2;
            } else if (a == 0xFF && b == 0xFE) {
               big = false;
               offset += 2;
               length -= 2;
            }
         }
         return new String(data, offset, length, big ? UTF16BE : UTF16LE);
      }
      return "";
   }

   private static String clean(String text) {
      if (text == null) {
         return null;
      }
      return text.replace("\uFEFF", "").replace("\u0000", "").trim();
   }

   private static int readFully(FileInputStream input, byte[] target, int offset, int length) throws Exception {
      int total = 0;
      while (total < length) {
         int read = input.read(target, offset + total, length - total);
         if (read < 0) {
            break;
         }
         total += read;
      }
      return total;
   }

   private static int synchsafe(byte[] data, int offset) {
      return (data[offset] & 0x7F) << 21 | (data[offset + 1] & 0x7F) << 14
         | (data[offset + 2] & 0x7F) << 7 | (data[offset + 3] & 0x7F);
   }

   private static int bigEndianInt(byte[] data, int offset) {
      return (data[offset] & 0xFF) << 24 | (data[offset + 1] & 0xFF) << 16
         | (data[offset + 2] & 0xFF) << 8 | (data[offset + 3] & 0xFF);
   }

   private static byte[] deUnsync(byte[] source, int offset, int length) {
      byte[] result = new byte[length];
      int out = 0;
      for (int i = 0; i < length; i++) {
         byte value = source[offset + i];
         result[out++] = value;
         if ((value & 0xFF) == 0xFF && i + 1 < length && source[offset + i + 1] == 0) {
            i++;
         }
      }
      return out == result.length ? result : copy(result, 0, out);
   }

   private static byte[] copy(byte[] source, int offset, int length) {
      byte[] result = new byte[length];
      System.arraycopy(source, offset, result, 0, length);
      return result;
   }

   private static String ascii(byte[] data, int offset, int length) {
      return new String(data, offset, length, ISO);
   }

   private static boolean frameId(String id) {
      if (id.length() != 4) {
         return false;
      }
      for (int i = 0; i < id.length(); i++) {
         char c = id.charAt(i);
         if (!(c >= 'A' && c <= 'Z' || c >= '0' && c <= '9')) {
            return false;
         }
      }
      return true;
   }

   private static final class SyncedText implements Comparable<SyncedText> {
      final long timeMs;
      final String text;

      SyncedText(long timeMs, String text) {
         this.timeMs = Math.max(0L, timeMs);
         this.text = text;
      }

      @Override
      public int compareTo(SyncedText other) {
         return Long.compare(this.timeMs, other.timeMs);
      }
   }
}
