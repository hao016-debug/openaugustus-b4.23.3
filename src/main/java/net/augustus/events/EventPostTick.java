package net.augustus.events;

import de.florianmichael.dietrichevents2.AbstractEvent;
import net.augustus.events.listeners.PostTickListener;

public class EventPostTick extends AbstractEvent {
   public static final int ID = 70;

   @Override
   public void call(Object obj) {
      ((PostTickListener)obj).onPostTick(this);
   }
}
