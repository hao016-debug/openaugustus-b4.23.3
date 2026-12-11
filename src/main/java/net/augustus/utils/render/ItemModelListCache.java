package net.augustus.utils.render;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import org.lwjgl.opengl.GL11;

/**
 * Display-list cache for baked item models.
 *
 * RenderItem pushes every quad of an item model through the tessellator for every item on every frame. The quads
 * of a model do not change between resource reloads, so the finished draw is compiled into a display list once per
 * colour combination and replayed with a single call. A list holds exactly the vertices the tessellator submitted,
 * so the picture is the same.
 */
public final class ItemModelListCache {
   /** Key of a draw that cannot be shared. */
   public static final long NO_KEY = Long.MIN_VALUE;
   private static final long WHITE_KEY = 0xFFFFFFFFL;
   private static final int SLOTS = 4;
   // A colour other than white is compiled only when it is requested again after this long (rainbow glints never are).
   private static final long STABLE_NS = 40000000L;
   private static final int MAX_MODELS = 4096;
   private static final int[] NO_TINT = new int[0];
   private final IdentityHashMap<IBakedModel, Entry> entries = new IdentityHashMap<IBakedModel, Entry>();

   public static final class Entry {
      /** Distinct tint indices of the quads. Those quads take their colour from the item stack. */
      public int[] tintIndices = NO_TINT;
      /** A quad has an emissive variant: RenderItem must schedule its emissive pass. */
      public boolean emissive;
      public boolean empty;
      /** Animated sprites of the model, reported to OptiFine's smart animations on every draw. Null when there are none. */
      public BitSet animatedSprites;
      private final long[] keys = new long[SLOTS];
      private final int[] lists = new int[SLOTS];
      private final long[] lastUsed = new long[SLOTS];
      private boolean seenWhite;
      private boolean hasPending;
      private long pendingKey;
      private long pendingSince;
   }

   /** Every quad in one colour: white, or the glint colour. */
   public static long uniformKey(int color) {
      return (long)color & 0xFFFFFFFFL;
   }

   /** Tinted quads in up to two stack colours (their alpha is always 255), every other quad white. */
   public static long tintKey(int color0, int color1) {
      return 1L << 62 | ((long)color0 & 0xFFFFFFL) << 24 | (long)color1 & 0xFFFFFFL;
   }

   public Entry get(IBakedModel model) {
      Entry entry = this.entries.get(model);
      if (entry == null) {
         if (this.entries.size() >= MAX_MODELS) {
            this.clear();
         }

         entry = new Entry();
         int quads = 0;

         for (EnumFacing facing : EnumFacing.VALUES) {
            quads += scanQuads(entry, model.getFaceQuads(facing));
         }

         quads += scanQuads(entry, model.getGeneralQuads());
         entry.empty = quads == 0;
         this.entries.put(model, entry);
      }

      return entry;
   }

   private static int scanQuads(Entry entry, List quads) {
      int count = quads.size();

      for (int i = 0; i < count; i++) {
         BakedQuad quad = (BakedQuad)quads.get(i);
         if (quad.hasTintIndex()) {
            addTintIndex(entry, quad.getTintIndex());
         }

         if (quad.getQuadEmissive() != null) {
            entry.emissive = true;
         }

         TextureAtlasSprite sprite = quad.getSprite();
         if (sprite != null && sprite.getAnimationIndex() >= 0) {
            if (entry.animatedSprites == null) {
               entry.animatedSprites = new BitSet();
            }

            entry.animatedSprites.set(sprite.getAnimationIndex());
         }
      }

      return count;
   }

   private static void addTintIndex(Entry entry, int tintIndex) {
      for (int known : entry.tintIndices) {
         if (known == tintIndex) {
            return;
         }
      }

      int[] grown = new int[entry.tintIndices.length + 1];
      System.arraycopy(entry.tintIndices, 0, grown, 0, entry.tintIndices.length);
      grown[grown.length - 1] = tintIndex;
      entry.tintIndices = grown;
   }

   /** Returns the compiled list for this key, or 0. */
   public int find(Entry entry, long key, long now) {
      for (int i = 0; i < SLOTS; i++) {
         if (entry.lists[i] != 0 && entry.keys[i] == key) {
            entry.lastUsed[i] = now;
            return entry.lists[i];
         }
      }

      return 0;
   }

   /** Returns a fresh list id when this key should be compiled now, or 0 to draw it the normal way this time. */
   public int beginCompile(Entry entry, long key, long now) {
      if (key == WHITE_KEY) {
         if (!entry.seenWhite) {
            entry.seenWhite = true;
            return 0;
         }
      } else if (!entry.hasPending || entry.pendingKey != key) {
         entry.hasPending = true;
         entry.pendingKey = key;
         entry.pendingSince = now;
         return 0;
      } else if (now - entry.pendingSince < STABLE_NS) {
         return 0;
      } else {
         entry.hasPending = false;
      }

      return GL11.glGenLists(1);
   }

   /** Registers a list compiled after {@link #beginCompile}; the least recently used one makes room if needed. */
   public void finishCompile(Entry entry, long key, int list, long now) {
      int slot = 0;

      for (int i = 0; i < SLOTS; i++) {
         if (entry.lists[i] == 0) {
            slot = i;
            break;
         }

         if (entry.lastUsed[i] < entry.lastUsed[slot]) {
            slot = i;
         }
      }

      if (entry.lists[slot] != 0) {
         GL11.glDeleteLists(entry.lists[slot], 1);
      }

      entry.lists[slot] = list;
      entry.keys[slot] = key;
      entry.lastUsed[slot] = now;
   }

   /** Models are rebaked and the atlas is restitched on a resource reload: every list is stale then. */
   public void clear() {
      for (Entry entry : this.entries.values()) {
         for (int i = 0; i < SLOTS; i++) {
            if (entry.lists[i] != 0) {
               GL11.glDeleteLists(entry.lists[i], 1);
            }
         }
      }

      this.entries.clear();
   }
}
