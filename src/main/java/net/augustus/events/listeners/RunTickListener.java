package net.augustus.events.listeners;

import net.augustus.events.EventManager;
import net.augustus.events.EventRunTick;

public interface RunTickListener {
   EventRunTick RUN_TICK_EVENT = new EventRunTick();

   void onRunTick(EventRunTick event);

   static EventRunTick onRunTick() {
      RUN_TICK_EVENT.setCancelled(false);
      EventManager.getEventBus().post(EventRunTick.ID, RUN_TICK_EVENT);
      return RUN_TICK_EVENT;
   }
}
