package net.augustus.events;

import de.florianmichael.dietrichevents2.CancellableEvent;
import net.augustus.events.listeners.RunTickListener;

public class EventRunTick extends CancellableEvent {
   public static final int ID = 69;

   @Override
   public void call(Object obj) {
      ((RunTickListener)obj).onRunTick(this);
   }
}
