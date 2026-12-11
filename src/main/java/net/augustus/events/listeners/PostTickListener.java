package net.augustus.events.listeners;

import net.augustus.events.EventManager;
import net.augustus.events.EventPostTick;

public interface PostTickListener {
   EventPostTick POST_TICK_EVENT = new EventPostTick();

   void onPostTick(EventPostTick event);

   static EventPostTick onPostTick() {
      EventManager.getEventBus().post(EventPostTick.ID, POST_TICK_EVENT);
      return POST_TICK_EVENT;
   }
}
