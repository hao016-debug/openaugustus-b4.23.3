package net.augustus.utils.shader;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

public class ResourceShaderProgram {
   private final int vertexShaderId;
   private final int fragmentShaderId;
   private final String vertexShaderPath;
   private final String fragmentShaderPath;
   private int programId;
   private int previousProgramId;
   private final Map<String, Integer> uniformLocations = new HashMap<>();

   private static int compileShader(int n, String str) {
      int n2 = GL20.glCreateShader(n);
      GL20.glShaderSource(n2, loadShaderSource(str));
      GL20.glCompileShader(n2);
      if (!(GL20.glGetShaderi(n2, 35713) == 1)) {
         String str2 = GL20.glGetShaderInfoLog(n2, 2048);
         System.out.printf("Failed to compile shader %s (stage: %s); Message\n%s%n", str, GL11.glGetString(GL11.GL_VERSION), str2);
         GL20.glDeleteShader(n2);
         return -1;
      } else {
         return n2;
      }
   }

   public void unbind() {
      GL20.glUseProgram(this.previousProgramId);
   }

   private static String loadShaderSource(String str) {
      StringBuilder sb = new StringBuilder();
      String path = String.format("/assets/augustus/shaders/shaders/%s", str);
      try (InputStream input = ResourceShaderProgram.class.getResourceAsStream(path)) {
         if (input == null) {
            throw new IOException("Missing shader resource " + path);
         }
         try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
               sb.append(line).append('\n');
            }
         }
      } catch (IOException error) {
         System.err.println("[Shadow] Failed to read shader " + path + ": " + error.getMessage());
      }

      return sb.toString();
   }

   public void delete() {
      GL20.glUseProgram(0);
      if (this.programId != 0) {
         GL20.glDeleteProgram(this.programId);
         this.programId = 0;
      }
      if (this.vertexShaderId != -1) {
         GL20.glDeleteShader(this.vertexShaderId);
      }
      if (this.fragmentShaderId != -1) {
         GL20.glDeleteShader(this.fragmentShaderId);
      }
      this.uniformLocations.clear();
   }

   public void drawFullscreenQuad(float f, float f2) {
      Tessellator instance = Tessellator.getInstance();
      WorldRenderer worldRenderer = instance.getWorldRenderer();
      worldRenderer.begin(7, DefaultVertexFormats.POSITION_TEX);
      worldRenderer.pos(0.0, 0.0, 0.0).tex(0.0, 1.0).endVertex();
      worldRenderer.pos(0.0, (double)f2, 0.0).tex(0.0, 0.0).endVertex();
      worldRenderer.pos((double)f, (double)f2, 0.0).tex(1.0, 0.0).endVertex();
      worldRenderer.pos((double)f, 0.0, 0.0).tex(1.0, 1.0).endVertex();
      instance.draw();
   }

   public ResourceShaderProgram(String str, String str2) {
       super();
      this.vertexShaderPath = str;
      this.fragmentShaderPath = str2;
      this.vertexShaderId = compileShader(35633, str);
      this.fragmentShaderId = compileShader(35632, str2);
      if (this.vertexShaderId != -1 && this.fragmentShaderId != -1) {
         this.programId = GL20.glCreateProgram();
         GL20.glAttachShader(this.programId, this.vertexShaderId);
         GL20.glAttachShader(this.programId, this.fragmentShaderId);
         GL20.glLinkProgram(this.programId);
         if (GL20.glGetProgrami(this.programId, GL20.GL_LINK_STATUS) == 0) {
            System.err.println("[Shadow] Failed to link shader " + str2 + ": " + GL20.glGetProgramInfoLog(this.programId, 2048));
            GL20.glDeleteProgram(this.programId);
            this.programId = 0;
         }
      }
   }

   public int getUniformLocation(String str) {
      Integer location = this.uniformLocations.get(str);
      if (location == null) {
         location = this.programId == 0 ? -1 : GL20.glGetUniformLocation(this.programId, str);
         this.uniformLocations.put(str, location);
      }
      return location;
   }

   public void bind() {
      if (this.programId != 0) {
         this.previousProgramId = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
         GL20.glUseProgram(this.programId);
      }
   }

   public boolean isValid() {
      return this.programId != 0;
   }

}
