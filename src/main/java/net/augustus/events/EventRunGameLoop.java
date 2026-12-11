package net.augustus.events;

import de.florianmichael.dietrichevents2.AbstractEvent;
import net.augustus.events.listeners.RunGameLoopListener;

public class EventRunGameLoop extends AbstractEvent {
   public static final int ID = 68;

   @Override
   public void call(Object obj) {
      ((RunGameLoopListener)obj).onRunGameLoop(this);
   }
}
