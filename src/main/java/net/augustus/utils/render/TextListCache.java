package net.augustus.utils.render;

import org.lwjgl.opengl.GL11;

public final class TextListCache {
   public static final int FLAG_SHADOW = 1;
   public static final int FLAG_STRIP_COLORS = 2;
   public static final int FLAG_UNICODE = 4;
   public static final int FLAG_BIDI = 8;
   public static final int FLAG_CUSTOM_COLORS = 16;
   private static final int BUCKETS = 2048;
   private static final int MAX_ENTRIES = 6144;
   private static final long SWEEP_INTERVAL_NS = 2000000000L;
   private static final long MAX_IDLE_NS = 6000000000L;
   // Text that changes every frame leaves entries that are never requested again: they go first when the table is full.
   private static final long FULL_IDLE_NS = 250000000L;
   // Bumped when something every font renderer bakes into its lists changes (OptiFine's custom text colours).
   private static int globalEpoch;
   private final Entry[] buckets = new Entry[BUCKETS];
   private int size;
   private int epoch = globalEpoch;
   private long lastSweep;

   public static final class Entry {
      private String text;
      private int xBits;
      private int yBits;
      private int shadowOffsetBits;
      private int color;
      private int flags;
      private int hash;
      private Entry next;
      private long lastUsed;
      public int requests;
      public int list;
      public boolean dynamic;
      public int result;
      public float posX;
      public float posY;
      public float red;
      public float green;
      public float blue;
      public float alpha;
      public int textColor;
      public boolean randomStyle;
      public boolean boldStyle;
      public boolean italicStyle;
      public boolean underlineStyle;
      public boolean strikethroughStyle;
   }

   public static void invalidateAll() {
      globalEpoch++;
   }

   public Entry get(String text, float x, float y, int color, int flags, float shadowOffset, long now) {
      if (this.epoch != globalEpoch) {
         this.clear();
         this.epoch = globalEpoch;
      }

      if (now - this.lastSweep > SWEEP_INTERVAL_NS) {
         this.sweep(now, MAX_IDLE_NS);
      }

      int xBits = Float.floatToRawIntBits(x);
      int yBits = Float.floatToRawIntBits(y);
      int shadowOffsetBits = Float.floatToRawIntBits(shadowOffset);
      int hash = text.hashCode();
      hash = hash * 31 + xBits;
      hash = hash * 31 + yBits;
      hash = hash * 31 + color;
      hash = hash * 31 + flags;
      hash = hash * 31 + shadowOffsetBits;
      hash ^= hash >>> 15;
      int index = hash & BUCKETS - 1;

      for (Entry entry = this.buckets[index]; entry != null; entry = entry.next) {
         if (entry.hash == hash
            && entry.color == color
            && entry.flags == flags
            && entry.xBits == xBits
            && entry.yBits == yBits
            && entry.shadowOffsetBits == shadowOffsetBits
            && entry.text.equals(text)) {
            entry.lastUsed = now;
            entry.requests++;
            return entry;
         }
      }

      if (this.size >= MAX_ENTRIES) {
         this.sweep(now, FULL_IDLE_NS);
         if (this.size >= MAX_ENTRIES * 3 / 4) {
            this.clear();
         }
      }

      Entry entry = new Entry();
      entry.text = text;
      entry.xBits = xBits;
      entry.yBits = yBits;
      entry.shadowOffsetBits = shadowOffsetBits;
      entry.color = color;
      entry.flags = flags;
      entry.hash = hash;
      entry.lastUsed = now;
      entry.requests = 1;
      entry.next = this.buckets[index];
      this.buckets[index] = entry;
      this.size++;
      return entry;
   }

   private void sweep(long now, long maxIdle) {
      this.lastSweep = now;

      for (int i = 0; i < BUCKETS; i++) {
         Entry previous = null;

         for (Entry entry = this.buckets[i]; entry != null; entry = entry.next) {
            if (now - entry.lastUsed > maxIdle) {
               if (entry.list != 0) {
                  GL11.glDeleteLists(entry.list, 1);
                  entry.list = 0;
               }

               if (previous == null) {
                  this.buckets[i] = entry.next;
               } else {
                  previous.next = entry.next;
               }

               this.size--;
            } else {
               previous = entry;
            }
         }
      }
   }

   public void clear() {
      for (int i = 0; i < BUCKETS; i++) {
         for (Entry entry = this.buckets[i]; entry != null; entry = entry.next) {
            if (entry.list != 0) {
               GL11.glDeleteLists(entry.list, 1);
               entry.list = 0;
            }
         }

         this.buckets[i] = null;
      }

      this.size = 0;
   }
}
