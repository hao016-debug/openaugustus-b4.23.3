package net.augustus.music;

import java.awt.Color;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.augustus.Augustus;
import net.augustus.modules.misc.MusicPlayer;
import net.augustus.ui.notifications.neo.TtfFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

/** NeoRaven/Dango-style world-space karaoke lyrics. */
public final class WorldLyrics {
   private static final String LYRIC_FONT = "/assets/augustus/fonts/misans-medium.ttf";
   private static final float FONT_SIZE = 32.0F;
   private static final float LINE_HEIGHT = 40.0F;
   private static final float MAX_WIDTH = 460.0F;
   private static final float TRANSLATION_SCALE = 0.72F;
   private static final long FADE_NS = 400000000L;
   private static final int WIGGLE_FPS = 8;
   private static final float BASE_SCALE = 0.021F;
   private static final float MIN_RENDER_DISTANCE = 0.25F;
   private static final Random RANDOM = new Random();

   private static LyricFont font;
   private static Floating active;
   private static final List<Floating> fading = new ArrayList<Floating>();
   private static List<LyricLine> lyricsRef;
   private static int lastIndex = -1;
   private static long lastFrameNanos;

   private WorldLyrics() {
   }

   public static void reset() {
      active = null;
      fading.clear();
      lyricsRef = null;
      lastIndex = -1;
      lastFrameNanos = 0L;
   }

   public static void render(float partialTicks, MusicPlayer module) {
      Minecraft mc = Minecraft.getMinecraft();
      if (module == null || !module.lyrics3D.getValue() || mc.thePlayer == null || mc.theWorld == null) {
         reset();
         return;
      }
      Options options = new Options(module);
      long now = System.nanoTime();
      float delta = lastFrameNanos == 0L ? 16.0F : Math.min((now - lastFrameNanos) / 1000000.0F, 100.0F);
      lastFrameNanos = now;

      MusicPlayerManager manager = MusicPlayerManager.get();
      List<LyricLine> lines = manager.lyrics();
      if (lines != lyricsRef) {
         lyricsRef = lines;
         lastIndex = -1;
         fading.clear();
         if (active != null) {
            active.fadeStart = now;
            fading.add(active);
            active = null;
         }
      }
      long position = manager.positionMs();
      boolean playing = manager.isPlaying() && manager.currentTrack() != null;
      if (!playing || lines.isEmpty()) {
         if (active != null) {
            active.fadeStart = now;
            fading.add(active);
            active = null;
         }
         lastIndex = -1;
      } else {
         int index = indexAt(lines, position);
         if (index != lastIndex) {
            lastIndex = index;
            if (active != null) {
               active.fadeStart = now;
               fading.add(active);
            }
            active = null;
            if (index >= 0 && !lines.get(index).text.trim().isEmpty()) {
               active = new Floating(lines.get(index), options);
            }
         }
      }
      if (active == null && fading.isEmpty()) {
         return;
      }
      Entity view = mc.getRenderViewEntity();
      if (view == null) {
         return;
      }
      Vec3 eye = eye(view, partialTicks);
      Vec3 look = view.getLook(partialTicks);
      if (active != null) {
         follow(active, options, eye, look, delta);
      }
      float rainbowPhase = (float)((now / 1000000000.0) * 0.08 % 1.0);
      // Run from the post-world hook. Re-establish the real camera matrix after
      // OptiFine/shader post-processing and restore the caller's matrices afterwards.
      GlStateManager.matrixMode(GL11.GL_PROJECTION);
      GlStateManager.pushMatrix();
      GlStateManager.matrixMode(GL11.GL_MODELVIEW);
      GlStateManager.pushMatrix();
      mc.entityRenderer.setupCameraTransform(partialTicks, 2);
      try (TextState state = new TextState()) {
         for (int i = fading.size() - 1; i >= 0; i--) {
            Floating entry = fading.get(i);
            float t = (now - entry.fadeStart) / (float)FADE_NS;
            if (t >= 1.0F) {
               fading.remove(i);
               continue;
            }
            draw(entry, options, position, (1.0F - t) * (1.0F - t), t * 0.45F, rainbowPhase);
         }
         if (active != null) {
            draw(active, options, position, 1.0F, 0.0F, rainbowPhase);
         }
      } finally {
         GlStateManager.matrixMode(GL11.GL_PROJECTION);
         GlStateManager.popMatrix();
         GlStateManager.matrixMode(GL11.GL_MODELVIEW);
         GlStateManager.popMatrix();
      }
   }

   private static int indexAt(List<LyricLine> lines, long positionMs) {
      if (lines.isEmpty()) {
         return -1;
      }
      for (int i = 0; i < lines.size(); i++) {
         if (positionMs < lines.get(i).endMs) {
            return i;
         }
      }
      return lines.size() - 1;
   }

   private static final class TextState implements AutoCloseable {
      private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      private final int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
      private final int program = OpenGlHelper.shadersSupported ? GL11.glGetInteger(0x8B8D) : 0;
      private final int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
      private final int dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
      private final int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
      private final int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
      private final int[] textures = new int[Math.max(1, Math.min(32, GL11.glGetInteger(GL13.GL_MAX_TEXTURE_UNITS)))];
      private final boolean[] textured = new boolean[this.textures.length];
      private final FloatBuffer color = BufferUtils.createFloatBuffer(16);

      TextState() {
         GL11.glGetFloat(GL11.GL_CURRENT_COLOR, this.color);
         GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
         for (int unit = 0; unit < this.textures.length; unit++) {
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit + unit);
            this.textures[unit] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            this.textured[unit] = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            if (unit != 0) {
               GL11.glDisable(GL11.GL_TEXTURE_2D);
            }
         }
         activeTexture(OpenGlHelper.defaultTexUnit);
         GL11.glMatrixMode(GL11.GL_TEXTURE);
         GL11.glPushMatrix();
         GL11.glLoadIdentity();
         GL11.glMatrixMode(GL11.GL_MODELVIEW);
         GL11.glPushMatrix();
         if (OpenGlHelper.shadersSupported) {
            OpenGlHelper.glUseProgram(0);
         }
         GL11.glDisable(GL11.GL_FOG);
         GL11.glDisable(GL11.GL_LIGHTING);
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glEnable(GL11.GL_TEXTURE_2D);
         GL11.glEnable(GL11.GL_BLEND);
         GL11.glDepthMask(false);
         OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
         GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         GlStateManager.bindTexture(0);
      }

      @Override
      public void close() {
         GL11.glMatrixMode(GL11.GL_MODELVIEW);
         GL11.glPopMatrix();
         activeTexture(OpenGlHelper.defaultTexUnit);
         GL11.glMatrixMode(GL11.GL_TEXTURE);
         GL11.glPopMatrix();
         GlStateManager.tryBlendFuncSeparate(this.src, this.dst, this.srcAlpha, this.dstAlpha);
         GlStateManager.resetColor();
         GlStateManager.color(this.color.get(0), this.color.get(1), this.color.get(2), this.color.get(3));
         for (int unit = 0; unit < this.textures.length; unit++) {
            GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit + unit);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.textures[unit]);
            GlStateManager.bindTexture(this.textures[unit]);
            GlStateManager.disableTexture2D();
            if (this.textured[unit]) {
               GlStateManager.enableTexture2D();
            }
         }
         GL11.glPopAttrib();
         if (OpenGlHelper.shadersSupported) {
            OpenGlHelper.glUseProgram(this.program);
         }
         activeTexture(this.activeTexture);
         GL11.glMatrixMode(this.matrixMode);
      }

      private static void activeTexture(int unit) {
         GlStateManager.setActiveTexture(unit == OpenGlHelper.defaultTexUnit
            ? OpenGlHelper.lightmapTexUnit : OpenGlHelper.defaultTexUnit);
         GlStateManager.setActiveTexture(unit);
      }
   }

   private static Vec3 eye(Entity view, float partialTicks) {
      return new Vec3(view.prevPosX + (view.posX - view.prevPosX) * partialTicks,
         view.prevPosY + (view.posY - view.prevPosY) * partialTicks + view.getEyeHeight(),
         view.prevPosZ + (view.posZ - view.prevPosZ) * partialTicks);
   }

   private static void follow(Floating entry, Options options, Vec3 eye, Vec3 look, float delta) {
      float distance = Math.max(MIN_RENDER_DISTANCE, options.distance);
      double yawOffset = Math.toRadians(entry.spreadYaw);
      double pitchOffset = Math.toRadians(entry.spreadPitch);
      double dx = look.xCoord * Math.cos(yawOffset) + look.zCoord * Math.sin(yawOffset);
      double dz = -look.xCoord * Math.sin(yawOffset) + look.zCoord * Math.cos(yawOffset);
      double dy = look.yCoord;
      double horizontal = Math.sqrt(dx * dx + dz * dz);
      double elevation = Math.atan2(dy, horizontal) + pitchOffset;
      double cosPitch = Math.cos(elevation);
      double sinPitch = Math.sin(elevation);
      double hx = horizontal > 1.0E-6 ? dx / horizontal : 0.0;
      double hz = horizontal > 1.0E-6 ? dz / horizontal : 1.0;
      double lx = look.xCoord;
      double ly = look.yCoord;
      double lz = look.zCoord;
      double horizontal2 = Math.sqrt(lx * lx + lz * lz);
      double rightX = horizontal2 < 1.0E-6 ? 1.0 : -lz / horizontal2;
      double rightZ = horizontal2 < 1.0E-6 ? 0.0 : lx / horizontal2;
      double upX = -ly * lx / Math.max(1.0E-6, horizontal2);
      double upZ = -ly * lz / Math.max(1.0E-6, horizontal2);
      double targetX = eye.xCoord + hx * cosPitch * distance + rightX * options.offsetX + upX * options.offsetY;
      double targetY = eye.yCoord + sinPitch * distance + horizontal2 * options.offsetY;
      double targetZ = eye.zCoord + hz * cosPitch * distance + rightZ * options.offsetX + upZ * options.offsetY;
      if (!entry.placed) {
         entry.x = targetX;
         entry.y = targetY;
         entry.z = targetZ;
         entry.placed = true;
         return;
      }
      if (!options.followView) {
         return;
      }
      float k = 1.0F - (float)Math.exp(-delta / 90.0F);
      entry.x += (targetX - entry.x) * k;
      entry.y += (targetY - entry.y) * k;
      entry.z += (targetZ - entry.z) * k;
   }

   private static void draw(Floating entry, Options options, long position, float alpha,
                            float lift, float rainbowPhase) {
      Minecraft mc = Minecraft.getMinecraft();
      Entity view = mc.getRenderViewEntity();
      float eyeHeight = view == null ? 1.62F : view.getEyeHeight();
      float distance = Math.max(MIN_RENDER_DISTANCE, options.distance);
      double camX = mc.getRenderManager().viewerPosX;
      double camY = mc.getRenderManager().viewerPosY + eyeHeight;
      double camZ = mc.getRenderManager().viewerPosZ;
      double dx = entry.x - camX;
      double dy = entry.y + lift - camY;
      double dz = entry.z - camZ;
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
      float pixels = BASE_SCALE * options.scale * (distance / 12.0F);
      GlStateManager.pushMatrix();
      GlStateManager.translate((float)dx, (float)dy, (float)dz);
      GlStateManager.rotate(-yaw, 0.0F, 1.0F, 0.0F);
      GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
      GlStateManager.scale(-pixels, -pixels, pixels);
      try {
         GlStateManager.pushMatrix();
         GlStateManager.translate(1.6F, 1.6F, 0.0F);
         drawGlyphs(entry, options, position, alpha * 0.45F, rainbowPhase, 1.0F, true);
         GlStateManager.popMatrix();
         if (options.glow && alpha > 0.02F) {
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
            drawGlyphs(entry, options, position, alpha * 0.22F, rainbowPhase, 1.12F, false);
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
         }
         drawGlyphs(entry, options, position, alpha, rainbowPhase, 1.0F, false);
         if (options.translation) {
            drawTranslation(entry, alpha, position);
         }
      } finally {
         GlStateManager.popMatrix();
      }
   }

   private static void drawGlyphs(Floating entry, Options options, long position, float alpha,
                                  float rainbowPhase, float spread, boolean shadow) {
      LyricFont face = font();
      long elapsed = position - entry.line.timeMs;
      long frame = System.currentTimeMillis() * WIGGLE_FPS / 1000L;
      float amount = options.wiggle ? 1.0F : 0.0F;
      for (Glyph glyph : entry.glyphs) {
         long appear;
         float sung;
         if (glyph.word >= 0) {
            LyricWord word = entry.line.words.get(glyph.word);
            appear = word.startMs - entry.line.timeMs;
            sung = word.progress(position);
         } else {
            appear = glyph.appearMs;
            sung = entry.line.progress(position);
         }
         long t = elapsed - appear;
         if (t < 0L) {
            continue;
         }
         float appearK = clamp(t / 160.0F, 0.0F, 1.0F);
         appearK = appearK * appearK * (3.0F - 2.0F * appearK);
         float pop = options.wordPop && glyph.word >= 0
            ? 1.0F + 0.55F * (1.0F - clamp(t / 160.0F, 0.0F, 1.0F)) : 1.0F;
         float a = appearK * alpha;
         if (a <= 0.02F) {
            continue;
         }
         float jitterX = amount > 0.001F ? hash(glyph.index, frame, 2) * 0.8F * amount : 0.0F;
         float jitterY = amount > 0.001F ? hash(glyph.index, frame, 3) * 1.6F * amount : 0.0F;
         float lift = (1.0F - appearK) * 5.0F;
         int color = shadow ? withAlpha(0, a) : color(entry, glyph, sung, a, rainbowPhase);
         float centerX = glyph.x + glyph.width * 0.5F;
         float centerY = glyph.y + LINE_HEIGHT * 0.5F;
         GlStateManager.pushMatrix();
         GlStateManager.translate(centerX + jitterX, centerY + jitterY - lift, 0.0F);
         if (spread != 1.0F) {
            GlStateManager.scale(spread, spread, 1.0F);
         }
         GlStateManager.scale(pop, pop, 1.0F);
         GlStateManager.translate(-centerX, -centerY, 0.0F);
         face.drawGlyph(glyph.text.charAt(0), glyph.x, glyph.y, color);
         GlStateManager.popMatrix();
      }
   }

   private static void drawTranslation(Floating entry, float alpha, long position) {
      if (entry.translation.isEmpty()) {
         return;
      }
      LyricFont face = font();
      long elapsed = position - entry.line.timeMs;
      float appear = clamp(elapsed / 400.0F, 0.0F, 1.0F);
      appear = appear * appear * (3.0F - 2.0F * appear);
      float a = alpha * appear;
      if (a <= 0.02F) {
         return;
      }
      int base = withAlpha(0xFFFFFF, a * 0.75F);
      float y = entry.rowsHeight * 0.5F + 8.0F;
      for (String row : entry.translation) {
         float width = face.width(row) * TRANSLATION_SCALE;
         GlStateManager.pushMatrix();
         GlStateManager.translate(-width * 0.5F, y, 0.0F);
         GlStateManager.scale(TRANSLATION_SCALE, TRANSLATION_SCALE, 1.0F);
         face.drawText(row, 0.0F, 0.0F, base);
         GlStateManager.popMatrix();
         y += LINE_HEIGHT * TRANSLATION_SCALE;
      }
   }

   private static int color(Floating entry, Glyph glyph, float sung, float alpha, float rainbowPhase) {
      if (entry.rainbow) {
         return rainbow(glyph.index, entry.glyphs.size(), alpha, rainbowPhase);
      }
      int ink = 0xFFFFFF;
      int primary = Augustus.getInstance().getClientColor() & 0xFFFFFF;
      int tinted = mix(primary, ink, 0.25F);
      int rgb = mix(ink, tinted, clamp(sung, 0.0F, 1.0F));
      float a = alpha * (0.34F + 0.66F * clamp(sung, 0.0F, 1.0F));
      return withAlpha(rgb, a);
   }

   private static int rainbow(int index, int total, float alpha, float phase) {
      float u = total <= 1 ? 0.5F : index / (float)(total - 1);
      float hue = (u * 0.6F + phase) % 1.0F;
      return withAlpha(Color.HSBtoRGB(hue, 0.55F, 1.0F) & 0xFFFFFF, alpha);
   }

   private static float hash(int index, long frame, int salt) {
      long h = index * 0x9E3779B97F4A7C15L ^ frame * 0xBF58476D1CE4E5B9L ^ salt * 0x94D049BB133111EBL;
      h ^= h >>> 33;
      h *= 0xFF51AFD7ED558CCDL;
      h ^= h >>> 33;
      return ((int)(h & 0xFFFF) / 32768.0F) - 1.0F;
   }

   private static synchronized LyricFont font() {
      if (font == null) {
         // The glyph atlas is rasterised at 2x so high-resolution displays do not
         // magnify a 32px texture when the billboard is close to the camera.
         TtfFont primary = TtfFont.load(LYRIC_FONT, FONT_SIZE, 2.0F, 4096);
         if (primary == null) {
            primary = TtfFont.load(LYRIC_FONT, FONT_SIZE);
         }
         font = new LyricFont(primary, primary);
      }
      return font;
   }

   private static int mix(int from, int to, float amount) {
      amount = clamp(amount, 0.0F, 1.0F);
      int r = (int)(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * amount);
      int g = (int)(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * amount);
      int b = (int)((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * amount);
      return r << 16 | g << 8 | b;
   }

   private static int withAlpha(int rgb, float alpha) {
      int a = Math.max(0, Math.min(255, (int)(alpha * 255.0F)));
      return a << 24 | rgb & 0xFFFFFF;
   }

   private static float clamp(float value, float min, float max) {
      return value < min ? min : value > max ? max : value;
   }

   private static List<String> wrap(String text, float maxWidth) {
      LyricFont face = font();
      List<String> rows = new ArrayList<String>();
      if (text == null || text.isEmpty()) {
         return rows;
      }
      StringBuilder current = new StringBuilder();
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         current.append(c);
         if (face.width(current.toString()) > maxWidth && current.length() > 1) {
            int space = current.lastIndexOf(" ");
            int cut = space > 0 ? space : current.length() - 1;
            rows.add(current.substring(0, cut));
            String rest = current.substring(cut);
            current.setLength(0);
            current.append(rest);
            if (rows.size() >= 3) {
               break;
            }
         }
      }
      if (current.length() > 0) {
         rows.add(current.toString());
      }
      return rows;
   }

   private static final class LyricFont {
      private final TtfFont primary;
      private final TtfFont fallback;

      LyricFont(TtfFont primary, TtfFont fallback) {
         this.primary = primary;
         this.fallback = fallback;
      }

      private TtfFont face(char c) {
         if (c == ' ' || this.primary.has(c)) {
            return this.primary;
         }
         return this.fallback != null && this.fallback.has(c) ? this.fallback : this.primary;
      }

      float width(String text) {
         float width = 0.0F;
         for (int i = 0; i < text.length(); i++) {
            width += this.face(text.charAt(i)).advance(text.charAt(i));
         }
         return width;
      }

      void drawGlyph(char c, float x, float y, int color) {
         TtfFont face = this.face(c);
         // TtfFont.draw uses the same 7px baseline as NeoRaven's Typeface.Style.
         GlStateManager.pushMatrix();
         GlStateManager.translate(x, y, 0.0F);
         face.draw(String.valueOf(c), color);
         GlStateManager.popMatrix();
      }

      void drawText(String text, float x, float y, int color) {
         GlStateManager.pushMatrix();
         GlStateManager.translate(x, y, 0.0F);
         this.primary.draw(text, color);
         GlStateManager.popMatrix();
      }
   }

   private static final class Options {
      final float scale;
      final float distance;
      final float offsetX;
      final float offsetY;
      final float spread;
      final boolean glow;
      final boolean wiggle;
      final boolean wordPop;
      final boolean rainbow;
      final boolean translation;
      final boolean followView;

      Options(MusicPlayer module) {
         this.scale = (float)module.lyricScale.getValue();
         this.distance = (float)module.lyricDistance.getValue();
         this.offsetX = (float)module.lyricOffsetX.getValue();
         this.offsetY = (float)module.lyricOffsetY.getValue();
         this.spread = (float)module.lyricSpread.getValue();
         this.glow = module.lyricGlow.getValue();
         this.wiggle = module.lyricWiggle.getValue();
         this.wordPop = module.lyricWordPop.getValue();
         this.rainbow = module.lyricRainbow.getValue();
         this.translation = module.lyricTranslation.getValue();
         this.followView = module.lyricFollowView.getValue();
      }
   }

   private static final class Glyph {
      final String text;
      final float x;
      final float y;
      final float width;
      final int word;
      final int index;
      final long appearMs;

      Glyph(char c, float x, float y, float width, int word, int index, long appearMs) {
         this.text = String.valueOf(c);
         this.x = x;
         this.y = y;
         this.width = width;
         this.word = word;
         this.index = index;
         this.appearMs = appearMs;
      }
   }

   private static final class Floating {
      final LyricLine line;
      final List<Glyph> glyphs = new ArrayList<Glyph>();
      final List<String> translation = new ArrayList<String>();
      final float spreadYaw;
      final float spreadPitch;
      final float rowsHeight;
      final boolean rainbow;
      long fadeStart;
      double x;
      double y;
      double z;
      boolean placed;

      Floating(LyricLine line, Options options) {
         this.line = line;
         this.spreadYaw = (RANDOM.nextFloat() * 2.0F - 1.0F) * options.spread;
         this.spreadPitch = (RANDOM.nextFloat() * 2.0F - 1.0F) * options.spread * 0.35F;
         this.rainbow = options.rainbow;
         this.rowsHeight = this.layout();
         if (options.translation) {
            String extra = line.translation.isEmpty() ? line.romanisation : line.translation;
            if (!extra.isEmpty()) {
               this.translation.addAll(wrap(extra, MAX_WIDTH * 1.15F));
            }
         }
      }

      private float layout() {
         LyricFont face = font();
         String text = this.line.text;
         int[] wordOf = new int[text.length()];
         Arrays.fill(wordOf, -1);
         int cursor = 0;
         for (int w = 0; w < this.line.words.size() && cursor < text.length(); w++) {
            LyricWord word = this.line.words.get(w);
            while (cursor < text.length() && Character.isWhitespace(text.charAt(cursor))) {
               cursor++;
            }
            for (int k = 0; k < word.text.length() && cursor < text.length(); k++) {
               wordOf[cursor++] = w;
            }
         }
         List<String> rows = wrap(text, MAX_WIDTH);
         List<Integer> starts = new ArrayList<Integer>();
         int start = 0;
         int total = 0;
         for (String row : rows) {
            starts.add(Integer.valueOf(start));
            start += row.length();
            total += row.length();
         }
         long duration = Math.max(400L, this.line.endMs - this.line.timeMs);
         long reveal = Math.min(Math.max(250L, total * 55L), (long)(duration * 0.6D));
         float top = -(rows.size() * LINE_HEIGHT) / 2.0F;
         int index = 0;
         for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            float width = face.width(row);
            float x = -width * 0.5F;
            float y = top + r * LINE_HEIGHT;
            int offset = starts.get(r).intValue();
            for (int i = 0; i < row.length(); i++) {
               char c = row.charAt(i);
               float advance = face.face(c).advance(c);
               if (c != ' ') {
                  int global = offset + i;
                  int word = global < wordOf.length ? wordOf[global] : -1;
                  long appear = word >= 0 ? this.line.words.get(word).startMs - this.line.timeMs
                     : total <= 1 ? 0L : (long)((index / (float)Math.max(1, total - 1)) * reveal);
                  this.glyphs.add(new Glyph(c, x, y, advance, word, index, appear));
               }
               x += advance;
               index++;
            }
         }
         return rows.size() * LINE_HEIGHT;
      }
   }
}
