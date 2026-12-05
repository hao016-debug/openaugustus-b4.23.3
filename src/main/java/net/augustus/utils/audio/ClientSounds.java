package net.augustus.utils.audio;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;

public class ClientSounds {
   public static final ResourceLocation AUGUSTUS_TEXTURE = new ResourceLocation("augustus", "sounds/buttonClick.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE2 = new ResourceLocation("augustus", "sounds/loginSuccessful.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE3 = new ResourceLocation("augustus", "sounds/welcome_to_augustus.ogg");
   public static final ResourceLocation GUI_TEXTURE = new ResourceLocation("gui.button.press");
   public static final ResourceLocation AUGUSTUS_TEXTURE4 = new ResourceLocation("augustus", "sounds/toggleSound.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE5 = new ResourceLocation("augustus", "sounds/enable.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE6 = new ResourceLocation("augustus", "sounds/loginFailed.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE7 = new ResourceLocation("augustus", "sounds/alarm.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE8 = new ResourceLocation("augustus", "sounds/epsound.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE9 = new ResourceLocation("augustus", "sounds/levelup.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE10 = new ResourceLocation("augustus", "sounds/mlg/hitmarker.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE11 = new ResourceLocation("augustus", "sounds/toggleSound2.ogg");
   public static final ResourceLocation AUGUSTUS_TEXTURE13 = new ResourceLocation("augustus", "sounds/disable.ogg");

   public static void playSound(ResourceLocation location) {
      if (Minecraft.getMinecraft() != null && Minecraft.getMinecraft().getSoundHandler() != null) {
         Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.create(location));
      }
   }
}
