package net.augustus.events;

import de.florianmichael.dietrichevents2.AbstractEvent;
import net.augustus.events.listeners.BestClickTimingListener;

public class EventBestClickTiming extends AbstractEvent {
   public static final int ID = 71;

   @Override
   public void call(Object obj) {
      ((BestClickTimingListener)obj).onBestClickTiming(this);
   }
}
