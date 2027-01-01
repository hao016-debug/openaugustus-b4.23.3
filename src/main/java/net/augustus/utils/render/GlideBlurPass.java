package net.augustus.utils.render;

import net.augustus.utils.shader.ShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;

/**
 * Glide-style separable Gaussian blur: half resolution followed by sixth
 * resolution, with a corrected radius-4 kernel and 15 ms result reuse.
 */
public final class GlideBlurPass implements BlurPass {
   private static final float[] WEIGHTS = new float[5];
   private static final long REUSE_NANOS = 15000000L;
   private Framebuffer halfA;
   private Framebuffer halfB;
   private Framebuffer sixthA;
   private Framebuffer sixthB;
   private final ShaderProgram blurShader;
   private final ShaderProgram cutoutShader;
   private long lastUpdateNanos;
   private int lastDisplayWidth;
   private int lastDisplayHeight;
   private Minecraft mc;

   public GlideBlurPass() {
      this.blurShader = new ShaderProgram(
         RenderSystemAssetLoader.loadAssetString("legacy.vert"),
         RenderSystemAssetLoader.loadAssetString("impl/glide_blur.frag")
      );
      this.cutoutShader = new ShaderProgram(
         RenderSystemAssetLoader.loadAssetString("legacy.vert"),
         RenderSystemAssetLoader.loadAssetString("cutout.frag")
      );
   }

   @Override
   public void applyMaskedBlur(Framebuffer main, Framebuffer mask, int sigma) {
      this.ensureFramebuffers();
      long now = System.nanoTime();
      if (this.lastUpdateNanos == 0L || now - this.lastUpdateNanos >= REUSE_NANOS) {
         this.updateWeights(sigma);
         this.recompute(main);
         this.lastUpdateNanos = now;
      }
      this.composite(main, mask);
   }

   @Override
   public Framebuffer applyBlurToFramebuffer(Framebuffer framebuffer, int sigma) {
      return framebuffer;
   }

   private void ensureFramebuffers() {
      if (this.mc == null) {
         this.mc = Minecraft.getMinecraft();
      }
      int width = Math.max(1, mc.displayWidth);
      int height = Math.max(1, mc.displayHeight);
      if (this.halfA != null && this.lastDisplayWidth == width && this.lastDisplayHeight == height) {
         return;
      }
      this.deleteFramebuffers();
      this.lastDisplayWidth = width;
      this.lastDisplayHeight = height;
      this.halfA = this.createFramebuffer(Math.max(1, width / 2), Math.max(1, height / 2));
      this.halfB = this.createFramebuffer(Math.max(1, width / 2), Math.max(1, height / 2));
      this.sixthA = this.createFramebuffer(Math.max(1, width / 6), Math.max(1, height / 6));
      this.sixthB = this.createFramebuffer(Math.max(1, width / 6), Math.max(1, height / 6));
      this.lastUpdateNanos = 0L;
   }

   private Framebuffer createFramebuffer(int width, int height) {
      Framebuffer framebuffer = new Framebuffer(width, height, false);
      framebuffer.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
      framebuffer.setFramebufferFilter(GL11.GL_LINEAR);
      return framebuffer;
   }

   private void deleteFramebuffers() {
      if (this.halfA != null) {
         this.halfA.deleteFramebuffer();
         this.halfB.deleteFramebuffer();
         this.sixthA.deleteFramebuffer();
         this.sixthB.deleteFramebuffer();
      }
   }

   private void updateWeights(int sigma) {
      float safeSigma = Math.max(0.75F, sigma * (2.0F / 7.0F));
      for (int i = 0; i < WEIGHTS.length; i++) {
         WEIGHTS[i] = (float)(Math.exp(-(double)(i * i) / (2.0D * safeSigma * safeSigma)));
      }
   }

   private void recompute(Framebuffer main) {
      int oldFilter = main.framebufferFilter;
      main.setFramebufferFilter(GL11.GL_LINEAR);
      try {
         this.renderDirectional(main, this.halfA, 1.0F, 0.0F,
            1.0F / Math.max(1, main.framebufferTextureWidth), 1.0F / Math.max(1, main.framebufferTextureHeight));
         this.renderDirectional(this.halfA, this.halfB, 0.0F, 1.0F,
            1.0F / Math.max(1, this.halfA.framebufferTextureWidth), 1.0F / Math.max(1, this.halfA.framebufferTextureHeight));
         this.renderDirectional(this.halfB, this.sixthA, 1.0F, 0.0F,
            1.0F / Math.max(1, this.sixthA.framebufferTextureWidth), 1.0F / Math.max(1, this.sixthA.framebufferTextureHeight));
         this.renderDirectional(this.sixthA, this.sixthB, 0.0F, 1.0F,
            1.0F / Math.max(1, this.sixthA.framebufferTextureWidth), 1.0F / Math.max(1, this.sixthA.framebufferTextureHeight));
      } finally {
         main.setFramebufferFilter(oldFilter);
      }
   }

   private void renderDirectional(Framebuffer source, Framebuffer target, float directionX, float directionY,
                                  float texelX, float texelY) {
      GlStateManager.disableBlend();
      GlStateManager.disableDepth();
      GlStateManager.disableAlpha();
      GlStateManager.colorMask(true, true, true, true);
      target.bindFramebuffer(true);
      target.clearBoundFramebuffer();
      this.beginPixelSpace(target.framebufferTextureWidth, target.framebufferTextureHeight);
      try {
         this.blurShader.bind();
         this.blurShader.bindTextureUniform("tex", source);
         this.blurShader.setUniform2f("resolution", (float)target.framebufferTextureWidth, (float)target.framebufferTextureHeight);
         this.blurShader.setUniform2f("texelSize", texelX, texelY);
         this.blurShader.setUniform2f("direction", directionX, directionY);
         this.blurShader.setUniform1f("w0", WEIGHTS[0]);
         this.blurShader.setUniform1f("w1", WEIGHTS[1]);
         this.blurShader.setUniform1f("w2", WEIGHTS[2]);
         this.blurShader.setUniform1f("w3", WEIGHTS[3]);
         this.blurShader.setUniform1f("w4", WEIGHTS[4]);
         this.blurShader.drawQuad(0.0F, 0.0F, (float)target.framebufferTextureWidth, (float)target.framebufferTextureHeight);
         this.blurShader.unbind();
      } finally {
         this.endPixelSpace();
      }
   }

   private void composite(Framebuffer main, Framebuffer mask) {
      main.bindFramebuffer(true);
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      this.beginPixelSpace(main.framebufferTextureWidth, main.framebufferTextureHeight);
      try {
         this.cutoutShader.bind();
         this.cutoutShader.bindTextureUniform("shapes", mask);
         this.cutoutShader.bindTextureUniform("tex", this.sixthB);
         this.cutoutShader.setUniform2f("resolution", (float)mask.framebufferTextureWidth, (float)mask.framebufferTextureHeight);
         this.cutoutShader.drawQuad(0.0F, 0.0F, (float)mask.framebufferTextureWidth, (float)mask.framebufferTextureHeight);
         this.cutoutShader.unbind();
      } finally {
         this.endPixelSpace();
      }
      GlStateManager.disableBlend();
      GlStateManager.enableTexture2D();
   }

   private void beginPixelSpace(int width, int height) {
      GlStateManager.matrixMode(5889);
      GlStateManager.pushMatrix();
      GlStateManager.loadIdentity();
      GlStateManager.ortho(0.0D, (double)width, (double)height, 0.0D, 1000.0D, 3000.0D);
      GlStateManager.matrixMode(5888);
      GlStateManager.pushMatrix();
      GlStateManager.loadIdentity();
      GlStateManager.translate(0.0F, 0.0F, -2000.0F);
      GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
   }

   private void endPixelSpace() {
      GlStateManager.matrixMode(5888);
      GlStateManager.popMatrix();
      GlStateManager.matrixMode(5889);
      GlStateManager.popMatrix();
      GlStateManager.matrixMode(5888);
   }
}
