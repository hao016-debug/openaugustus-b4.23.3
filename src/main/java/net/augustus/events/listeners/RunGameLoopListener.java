package net.augustus.events.listeners;

import net.augustus.events.EventManager;
import net.augustus.events.EventRunGameLoop;

public interface RunGameLoopListener {
   EventRunGameLoop RUN_GAME_LOOP_EVENT = new EventRunGameLoop();

   void onRunGameLoop(EventRunGameLoop event);

   static EventRunGameLoop onRunGameLoop() {
      EventManager.getEventBus().post(EventRunGameLoop.ID, RUN_GAME_LOOP_EVENT);
      return RUN_GAME_LOOP_EVENT;
   }
}
