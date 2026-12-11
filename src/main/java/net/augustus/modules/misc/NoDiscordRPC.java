package net.augustus.modules.misc;

import java.awt.Color;

import net.augustus.Augustus;
import net.augustus.clickgui.ClickGuiScreen;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.minecraft.client.gui.GuiChat;

public class NoDiscordRPC extends Module {

   public NoDiscordRPC() {
      super("NoDiscordRPC", "KeinDiscord", new Color(180, 246, 250), Categorys.MISC);
   }

   @Override
   public void onClientInit() {
      if (this.canUpdatePresence()) {
         Augustus.getInstance().getDiscordRpcManager().shutdown();
         Augustus.getInstance().getDiscordRpcManager().start();
      }

   }

   @Override
   public void onEnable() {

   }

   @Override
   public void onDisable() {
      if (!this.canUpdatePresence()) {
         return;
      }

      Augustus.getInstance().getDiscordRpcManager().start();
      if (mc.theWorld == null) {
         return;
      }

      if (mc.theWorld.isRemote) {
         Augustus.getInstance().getDiscordRpcManager().updatePresence("Playing lonely in singleplayer", "Ingame");
      } else {
         String serverIP = mc.getCurrentServerData().serverIP;
         Augustus.getInstance().getDiscordRpcManager().updatePresence("Maybe cheating on " + serverIP, "Cheating");
      }
   }

   @Override
   public void updateEventSubscriptions() {

   }

   private boolean canUpdatePresence() {
      return mc.isNotInGui()
          || mc.currentScreen instanceof GuiChat
          || mc.thePlayer != null
          || mc.theWorld != null
          || mc.currentScreen instanceof ClickGuiScreen;
   }
}