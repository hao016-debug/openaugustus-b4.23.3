package net.augustus.ui.notifications;

import net.augustus.ui.notifications.neo.Anim;
import net.augustus.ui.notifications.neo.Ease;
import net.augustus.ui.notifications.neo.NeoText;

/** Style-neutral notification entry with timers for Default, Old and NeoRaven styles. */
public class HudNotification {
   private final String title;
   private final String description;
   private final NotificationLevel level;
   private final Integer accent;
   private final float hold;
   private float remaining;
   private float age;
   private float stackDecayAccum;
   private int stackCount;
   private final Anim show = new Anim(0.0F);

   public HudNotification(String title, String description, NotificationLevel level, Integer accent, float holdMs) {
      // Keep the original strings here. Default notifications intentionally support
      // Minecraft formatting codes, while the Old/Neo renderers sanitise at draw time.
      this.title = title == null ? "Notification" : title;
      this.description = description;
      this.level = level == null ? NotificationLevel.INFO : level;
      this.accent = accent;
      this.hold = Math.max(0.0F, holdMs);
      this.remaining = this.hold;
   }

   public HudNotification(String title, String description, NotificationLevel level) {
      this(title, description, level, null, 2500.0F);
   }

   public void advance(float deltaMs, String style, float duplicateTimeMs) {
      this.remaining -= deltaMs;
      this.age += deltaMs;
      boolean expiredNeo = this.remaining <= 0.0F;
      boolean jelloBounce = "JelloBounce".equals(style);
      this.show.to(expiredNeo ? 0.0F : 1.0F,
         jelloBounce ? 500.0F : (expiredNeo ? 200.0F : 300.0F),
         jelloBounce ? (expiredNeo ? Ease.CUBIC_OUT : Ease.EXPO_OUT)
            : (expiredNeo ? Ease.NOTIFICATION_EXIT : Ease.EMPHASIZED));
      this.show.update(deltaMs);
      if ("Default".equals(style) && this.stackCount > 0) {
         this.age = Math.min(this.age, 750.0F);
         this.stackDecayAccum += deltaMs;
         if (this.stackDecayAccum >= Math.max(1.0F, duplicateTimeMs)) {
            this.stackDecayAccum = 0.0F;
            if (this.stackCount > 10000) {
               this.stackCount -= 1000;
            } else if (this.stackCount > 1000) {
               this.stackCount -= 100;
            } else if (this.stackCount > 100) {
               this.stackCount -= 10;
            } else {
               this.stackCount--;
            }
         }
      }
   }

   public boolean isExpired(String style, float oldDisplayDurationMs) {
      if ("Default".equals(style)) {
         return this.stackCount <= 0 && this.age > 750.0F + this.hold + 750.0F;
      }
      if ("Old".equals(style)) {
         return this.age > oldDisplayDurationMs;
      }
      return this.remaining <= 0.0F && this.show.isDone();
   }

   public void refresh() {
      this.remaining = this.hold;
      this.age = 0.0F;
      this.stackDecayAccum = 0.0F;
      this.stackCount++;
      this.show.to(1.0F, 300.0F, Ease.EMPHASIZED);
   }

   public float getShow() {
      return this.show.value();
   }

   public float getAgeMs() {
      return this.age;
   }

   public float getHold() {
      return this.hold;
   }

   public float getRemaining() {
      return this.remaining;
   }

   public int getStackCount() {
      return this.stackCount;
   }

   public String getTitle() {
      return this.title;
   }

   public String getDescription() {
      return this.description;
   }

   public String getPlainTitle() {
      return NeoText.strip(this.title);
   }

   public String getPlainDescription() {
      return this.description == null ? null : NeoText.strip(this.description);
   }

   public NotificationLevel getLevel() {
      return this.level;
   }

   public Integer getAccent() {
      return this.accent;
   }
}
