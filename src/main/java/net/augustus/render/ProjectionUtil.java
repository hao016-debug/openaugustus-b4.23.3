package net.augustus.render;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import net.augustus.utils.TimeHelper;
import net.augustus.utils.interfaces.MC;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

public class ProjectionUtil implements MC {
   private static final FloatBuffer MODELVIEW_MATRIX = BufferUtils.createFloatBuffer(16);
   private static final IntBuffer VIEWPORT = BufferUtils.createIntBuffer(16);
   private static final FloatBuffer SCREEN_COORDS = BufferUtils.createFloatBuffer(4);
   private static final FloatBuffer PROJECTION_MATRIX = BufferUtils.createFloatBuffer(16);

   public static ProjectedBounds2D projectBoundingBox(AxisAlignedBB box, ScaledResolution sr) {
      updateMatrices();
      return projectBoundingBoxCached(box, sr);
   }

   /**
    * Same as {@link #projectBoundingBox} but with the matrices of the last {@link #updateMatrices()} call.
    * Reading the matrices back is a synchronous driver call, so loops that do not change them read them once.
    */
   public static ProjectedBounds2D projectBoundingBoxCached(AxisAlignedBB box, ScaledResolution sr) {
      double d = -1337.0;
      double d2 = -1337.0;
      double d3 = -1337.0;
      double d4 = -1337.0;
      double renderPosX = mc.getRenderManager().getRenderPosX();
      double renderPosY = mc.getRenderManager().getRenderPosY();
      double renderPosZ = mc.getRenderManager().getRenderPosZ();
      float scaleFactor = (float)sr.getScaleFactor();
      float displayHeight = (float)mc.displayHeight;

      // Corner order: bottom face (min,min) (max,min) (max,max) (min,max), then the top face in the same order.
      for (int i = 0; i < 8; i++) {
         int j = i & 3;
         double x = (j == 1 || j == 2 ? box.maxX : box.minX) - renderPosX;
         double y = (i >= 4 ? box.maxY : box.minY) - renderPosY;
         double z = (j >= 2 ? box.maxZ : box.minZ) - renderPosZ;
         GLU.gluProject((float)x, (float)y, (float)z, MODELVIEW_MATRIX, PROJECTION_MATRIX, VIEWPORT, SCREEN_COORDS);
         double screenX = (double)(SCREEN_COORDS.get(0) / scaleFactor);
         double screenY = (double)((displayHeight - SCREEN_COORDS.get(1)) / scaleFactor);
         double depth = (double)SCREEN_COORDS.get(2);
         if (depth >= 0.0 && depth <= 1.0) {
            if (d == -1337.0 || d > screenX) {
               d = screenX;
            }

            if (d2 == -1337.0 || d2 > screenY) {
               d2 = screenY;
            }

            if (d3 == -1337.0 || d3 < screenX) {
               d3 = screenX;
            }

            if (d4 == -1337.0 || d4 < screenY) {
               d4 = screenY;
            }
         }
      }

      return new ProjectedBounds2D(d, d2, d3, d4);
   }

   public static void updateMatrices() {
      GL11.glGetFloat(2982, MODELVIEW_MATRIX);
      GL11.glGetFloat(2983, PROJECTION_MATRIX);
      GL11.glGetInteger(2978, VIEWPORT);
   }

   public static Vec3 project3DTo2D(double d, double d2, double d3, ScaledResolution sr) {
      updateMatrices();
      return project3DTo2DCached(d, d2, d3, sr);
   }

   /** Same as {@link #project3DTo2D} but with the matrices of the last {@link #updateMatrices()} call. */
   public static Vec3 project3DTo2DCached(double d, double d2, double d3, ScaledResolution sr) {
      GLU.gluProject((float)d, (float)d2, (float)d3, MODELVIEW_MATRIX, PROJECTION_MATRIX, VIEWPORT, SCREEN_COORDS);
      int scaleFactor = sr.getScaleFactor();
      return new Vec3((double)(SCREEN_COORDS.get(0) / (float)scaleFactor), (double)(((float)mc.displayHeight - SCREEN_COORDS.get(1)) / (float)scaleFactor), (double)SCREEN_COORDS.get(2));
   }
}
