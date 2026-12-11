package net.augustus.utils.render;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.optifine.config.Config;
import org.lwjgl.opengl.GL11;

public final class NameTagBackground {
   private static final Int2IntOpenHashMap LISTS = new Int2IntOpenHashMap();

   private NameTagBackground() {
   }

   public static void draw(int halfWidth, int yOffset) {
      if (Config.isShaderPackLoaded() || halfWidth < 0 || halfWidth > 8191 || yOffset < -128 || yOffset > 127) {
         tessellate(halfWidth, yOffset);
         return;
      }

      int key = halfWidth << 8 | yOffset & 0xFF;
      int list = LISTS.get(key);
      if (list == 0) {
         list = GL11.glGenLists(1);
         if (list == 0) {
            tessellate(halfWidth, yOffset);
            return;
         }

         GL11.glNewList(list, GL11.GL_COMPILE);
         tessellate(halfWidth, yOffset);
         GL11.glEndList();
         LISTS.put(key, list);
      }

      // A list sets the current colour for every vertex; the vertex-array draw it replaces leaves it alone.
      GL11.glPushAttrib(GL11.GL_CURRENT_BIT);
      GL11.glCallList(list);
      GL11.glPopAttrib();
      GlStateManager.resetColor();
   }

   private static void tessellate(int halfWidth, int yOffset) {
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION_COLOR);
      worldRenderer.pos((double)(-halfWidth - 1), (double)(-1 + yOffset), 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      worldRenderer.pos((double)(-halfWidth - 1), (double)(8 + yOffset), 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      worldRenderer.pos((double)(halfWidth + 1), (double)(8 + yOffset), 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      worldRenderer.pos((double)(halfWidth + 1), (double)(-1 + yOffset), 0.0).color(0.0F, 0.0F, 0.0F, 0.25F).endVertex();
      instance.draw();
   }
}
