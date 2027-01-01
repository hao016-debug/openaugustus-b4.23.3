package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;

/** Container module that exposes the animation render modules as branches. */
public class Animations extends Module {
   public Animations() {
       super("Animations", "Animationen", true, new Color(190, 155, 224), Categorys.RENDER);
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
