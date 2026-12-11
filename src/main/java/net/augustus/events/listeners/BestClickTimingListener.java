package net.augustus.events.listeners;

import net.augustus.events.EventBestClickTiming;
import net.augustus.events.EventManager;

public interface BestClickTimingListener {
   EventBestClickTiming BEST_CLICK_TIMING_EVENT = new EventBestClickTiming();

   void onBestClickTiming(EventBestClickTiming event);

   static EventBestClickTiming onBestClickTiming() {
      EventManager.getEventBus().post(EventBestClickTiming.ID, BEST_CLICK_TIMING_EVENT);
      return BEST_CLICK_TIMING_EVENT;
   }
}
