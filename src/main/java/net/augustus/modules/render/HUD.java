package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;

/** Container module that exposes all HUD-related modules as branches. */
public class HUD extends Module {
   public HUD() {
       super("HUD", "HUD", true, new Color(75, 166, 91), Categorys.RENDER);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
   }
}
