package net.augustus.render;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import net.augustus.modules.render.Skybox;
import net.augustus.utils.shader.ResourceShaderProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.optifine.config.Config;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Procedural world-locked sky dome ported from NeoRaven's SkyboxRenderer. */
public final class SkyboxRenderer {
   private static final float RADIUS = 16.0F;
   private static final int RINGS = 24;
   private static final int SEGMENTS = 48;
   private static final int FRAMEBUFFER_BINDING = 0x8CA6;
   private static final FloatBuffer MODELVIEW = BufferUtils.createFloatBuffer(16);

   private static ResourceShaderProgram skyShader;
   private static ResourceShaderProgram blitShader;
   private static boolean unavailable;
   private static int dome = -1;
   private static final long START = System.nanoTime();
   private static int framebuffer = -1;
   private static int texture = -1;
   private static int previousTexture;
   private static int width;
   private static int height;

   private SkyboxRenderer() {
   }

   public static boolean render(float partialTicks, Skybox module) {
      if (module == null || !module.isToggled() || unavailable) {
         return false;
      }
      Minecraft mc = Minecraft.getMinecraft();
      if (mc.theWorld == null || mc.thePlayer == null || mc.theWorld.provider.getDimensionId() == -1 || Config.isShaderPackLoaded()) {
         return false;
      }
      if (skyShader == null) {
         skyShader = new ResourceShaderProgram("skybox.vsh", "skybox.fsh");
      }
      if (!skyShader.isValid()) {
         unavailable = true;
         return false;
      }
      try {
         previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
         Framebuffer target = mc.getFramebuffer();
         float resolution = module.getResolution();
         if (resolution < 0.999F && target != null && OpenGlHelper.isFramebufferEnabled() && ensureTarget(target, resolution)) {
            renderScaled(module, target);
         } else {
            drawDome(module);
         }
         return true;
      } catch (Throwable error) {
         unavailable = true;
         release();
         System.err.println("[Skybox] renderer disabled: " + error);
         return false;
      }
   }

   private static float elapsed() {
      return (float)((double)(System.nanoTime() - START) / 1.0E9D);
   }

   private static void drawDome(Skybox module) {
      GlStateManager.disableTexture2D();
      GlStateManager.disableLighting();
      GlStateManager.disableAlpha();
      GlStateManager.disableBlend();
      GlStateManager.disableFog();
      GlStateManager.disableCull();
      GlStateManager.depthMask(false);

      GL11.glPushMatrix();
      MODELVIEW.clear();
      GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MODELVIEW);
      MODELVIEW.rewind();
      MODELVIEW.put(12, 0.0F).put(13, 0.0F).put(14, 0.0F);
      MODELVIEW.rewind();
      GL11.glLoadMatrix(MODELVIEW);

      int color = module.getSkyColor();
      skyShader.bind();
      uniform4f(
         skyShader, "uColorModulator",
         (float)(color >> 16 & 255) / 255.0F,
         (float)(color >> 8 & 255) / 255.0F,
         (float)(color & 255) / 255.0F,
         elapsed()
      );
      uniform3f(skyShader, "uParams", (float)module.getOctaves(), (float)module.getPresetIndex(), module.getAnimationSpeed());
      uniform4f(
         skyShader, "uKnobs", module.getSkyScale(), module.getIntensity(),
         module.getStrikeInterval(), module.getStrikeChance()
      );
      uniform1f(skyShader, "uStrikeGlow", module.getStrikeGlow());
      uniform4f(skyShader, "uFogColor", 0.0F, 0.0F, 0.0F, 0.0F);

      if (dome == -1) {
         buildDome();
      }
      GL11.glCallList(dome);
      skyShader.unbind();
      GL11.glPopMatrix();

      GlStateManager.enableCull();
      GlStateManager.depthMask(true);
      GlStateManager.enableFog();
      GlStateManager.enableAlpha();
      GlStateManager.enableTexture2D();
      GlStateManager.enableLighting();
      GlStateManager.resetColor();
      syncTextureUnit();
   }

   private static void syncTextureUnit() {
      GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
      GlStateManager.disableTexture2D();
      GlStateManager.enableTexture2D();
      if (previousTexture > 0) {
         GlStateManager.bindTexture(previousTexture);
      }
   }

   private static void buildDome() {
      dome = GLAllocation.generateDisplayLists(1);
      GL11.glNewList(dome, GL11.GL_COMPILE);
      GL11.glBegin(GL11.GL_TRIANGLES);
      for (int ring = 0; ring < RINGS; ring++) {
         float theta0 = (float)(Math.PI * (double)ring / (double)RINGS - Math.PI / 2.0D);
         float theta1 = (float)(Math.PI * (double)(ring + 1) / (double)RINGS - Math.PI / 2.0D);
         float y0 = (float)Math.sin((double)theta0);
         float r0 = (float)Math.cos((double)theta0);
         float y1 = (float)Math.sin((double)theta1);
         float r1 = (float)Math.cos((double)theta1);
         for (int segment = 0; segment < SEGMENTS; segment++) {
            float phi0 = (float)(Math.PI * 2.0D * (double)segment / (double)SEGMENTS);
            float phi1 = (float)(Math.PI * 2.0D * (double)(segment + 1) / (double)SEGMENTS);
            float c0 = (float)Math.cos((double)phi0);
            float s0 = (float)Math.sin((double)phi0);
            float c1 = (float)Math.cos((double)phi1);
            float s1 = (float)Math.sin((double)phi1);
            vertex(r0 * c0, y0, r0 * s0);
            vertex(r1 * c0, y1, r1 * s0);
            vertex(r1 * c1, y1, r1 * s1);
            vertex(r0 * c0, y0, r0 * s0);
            vertex(r1 * c1, y1, r1 * s1);
            vertex(r0 * c1, y0, r0 * s1);
         }
      }
      GL11.glEnd();
      GL11.glEndList();
   }

   private static void vertex(float x, float y, float z) {
      GL11.glVertex3f(x * RADIUS, y * RADIUS, z * RADIUS);
   }

   private static void renderScaled(Skybox module, Framebuffer target) {
      int previous = GL11.glGetInteger(FRAMEBUFFER_BINDING);
      OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, framebuffer);
      GlStateManager.viewport(0, 0, width, height);
      drawDome(module);

      OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, target.framebufferObject);
      GlStateManager.viewport(0, 0, target.framebufferWidth, target.framebufferHeight);
      blitSky();

      OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
      GlStateManager.viewport(0, 0, target.framebufferWidth, target.framebufferHeight);
   }

   private static void blitSky() {
      if (blitShader == null) {
         blitShader = new ResourceShaderProgram("skybox_post.vsh", "skybox_blit.fsh");
      }
      if (!blitShader.isValid()) {
         return;
      }

      GlStateManager.matrixMode(GL11.GL_PROJECTION);
      GlStateManager.pushMatrix();
      GlStateManager.loadIdentity();
      GL11.glOrtho(0.0D, 1.0D, 0.0D, 1.0D, -1.0D, 1.0D);
      GlStateManager.matrixMode(GL11.GL_MODELVIEW);
      GlStateManager.pushMatrix();
      GlStateManager.loadIdentity();
      GlStateManager.disableAlpha();
      GlStateManager.disableDepth();
      GlStateManager.disableLighting();
      GlStateManager.disableFog();
      GlStateManager.depthMask(false);
      GlStateManager.enableTexture2D();
      GlStateManager.enableBlend();
      GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
      GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
      GlStateManager.bindTexture(texture);

      blitShader.bind();
      int sampler = blitShader.getUniformLocation("Sampler0");
      if (sampler >= 0) {
         GL20.glUniform1i(sampler, 0);
      }
      GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
      GL11.glBegin(GL11.GL_QUADS);
      GL11.glTexCoord2f(0.0F, 0.0F);
      GL11.glVertex2f(0.0F, 0.0F);
      GL11.glTexCoord2f(1.0F, 0.0F);
      GL11.glVertex2f(1.0F, 0.0F);
      GL11.glTexCoord2f(1.0F, 1.0F);
      GL11.glVertex2f(1.0F, 1.0F);
      GL11.glTexCoord2f(0.0F, 1.0F);
      GL11.glVertex2f(0.0F, 1.0F);
      GL11.glEnd();
      blitShader.unbind();

      GlStateManager.matrixMode(GL11.GL_PROJECTION);
      GlStateManager.popMatrix();
      GlStateManager.matrixMode(GL11.GL_MODELVIEW);
      GlStateManager.popMatrix();
      GlStateManager.depthMask(true);
      GlStateManager.enableDepth();
      GlStateManager.enableAlpha();
      GlStateManager.enableFog();
      GlStateManager.resetColor();
      syncTextureUnit();
   }

   private static boolean ensureTarget(Framebuffer target, float resolution) {
      int targetWidth = Math.max(1, Math.round((float)target.framebufferWidth * resolution));
      int targetHeight = Math.max(1, Math.round((float)target.framebufferHeight * resolution));
      if (framebuffer != -1 && width == targetWidth && height == targetHeight) {
         return true;
      }
      release();
      int previous = GL11.glGetInteger(FRAMEBUFFER_BINDING);
      try {
         texture = GL11.glGenTextures();
         if (texture == 0) {
            return false;
         }
         GlStateManager.bindTexture(texture);
         GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, targetWidth, targetHeight, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer)null);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, 33071);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, 33071);

         int handle = OpenGlHelper.glGenFramebuffers();
         if (handle == -1) {
            release();
            return false;
         }
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, handle);
         OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
         int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
         if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
            OpenGlHelper.glDeleteFramebuffers(handle);
            release();
            return false;
         }
         framebuffer = handle;
         width = targetWidth;
         height = targetHeight;
         return true;
      } finally {
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
      }
   }

   private static void release() {
      if (framebuffer != -1) {
         OpenGlHelper.glDeleteFramebuffers(framebuffer);
         framebuffer = -1;
      }
      if (texture != -1) {
         GL11.glDeleteTextures(texture);
         texture = -1;
      }
      width = 0;
      height = 0;
   }

   private static void uniform1f(ResourceShaderProgram shader, String name, float value) {
      int location = shader.getUniformLocation(name);
      if (location >= 0) {
         GL20.glUniform1f(location, value);
      }
   }

   private static void uniform3f(ResourceShaderProgram shader, String name, float x, float y, float z) {
      int location = shader.getUniformLocation(name);
      if (location >= 0) {
         GL20.glUniform3f(location, x, y, z);
      }
   }

   private static void uniform4f(ResourceShaderProgram shader, String name, float x, float y, float z, float w) {
      int location = shader.getUniformLocation(name);
      if (location >= 0) {
         GL20.glUniform4f(location, x, y, z, w);
      }
   }
}
