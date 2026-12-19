package net.augustus.utils.render;

/** Conservative framebuffer-space bounds used to scissor separable blur passes. */
public final class RenderRegion {
   private int minX;
   private int minY;
   private int maxX;
   private int maxY;
   private boolean empty = true;
   private boolean fullscreen;

   public void clear() {
      this.empty = true;
      this.fullscreen = false;
      this.minX = this.minY = this.maxX = this.maxY = 0;
   }

   public void makeFullscreen() {
      this.empty = false;
      this.fullscreen = true;
   }

   public void include(int minX, int minY, int maxX, int maxY, int displayWidth, int displayHeight) {
      int x0 = Math.max(0, Math.min(displayWidth, minX));
      int y0 = Math.max(0, Math.min(displayHeight, minY));
      int x1 = Math.max(0, Math.min(displayWidth, maxX));
      int y1 = Math.max(0, Math.min(displayHeight, maxY));
      if (x1 <= x0 || y1 <= y0) {
         return;
      }
      if (this.empty) {
         this.empty = false;
         this.minX = x0;
         this.minY = y0;
         this.maxX = x1;
         this.maxY = y1;
      } else if (!this.fullscreen) {
         this.minX = Math.min(this.minX, x0);
         this.minY = Math.min(this.minY, y0);
         this.maxX = Math.max(this.maxX, x1);
         this.maxY = Math.max(this.maxY, y1);
      }
   }

   public boolean canScissor() {
      return !this.empty && !this.fullscreen;
   }

   public int getMinX() {
      return this.minX;
   }

   public int getMinY() {
      return this.minY;
   }

   public int getMaxX() {
      return this.maxX;
   }

   public int getMaxY() {
      return this.maxY;
   }
}
