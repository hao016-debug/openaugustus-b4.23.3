package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.events.listeners.TickListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.modules.ModuleToggleListener;
import net.augustus.settings.SettingGroup;
import net.augustus.settings.StringValue;

/** Container for item rendering, physics and ESP branches. */
public class Item extends Module implements TickListener {
   public final StringValue condition;
   public final M2DItems twoDItems;
   public final ItemPhysics itemPhysics;
   public final ItemESP itemESP;
   private final SettingGroup conditionGroup;
   private boolean syncing;

   public Item(M2DItems twoDItems, ItemPhysics itemPhysics, ItemESP itemESP) {
       super("Item", "Item", true, new Color(66, 135, 245), Categorys.RENDER);
      this.twoDItems = twoDItems;
      this.itemPhysics = itemPhysics;
      this.itemESP = itemESP;
      twoDItems.setHiddenInGui(true);
      itemPhysics.setHiddenInGui(true);
      itemESP.setHiddenInGui(true);

      this.conditionGroup = new SettingGroup(this, "Condition");
      this.conditionGroup.setExpanded(true);
      this.condition = new StringValue(
         this, "Mode", "2DItems", new String[]{"2DItems", "ItemPhysics"}, this.conditionGroup
      );
      this.condition.withChangeListener(this::onConditionChanged);
      new SettingGroup(this, "2DItems", twoDItems, this.conditionGroup)
         .visibleWhen(() -> this.condition.getSelectedValue().equals("2DItems"));
      new SettingGroup(this, "ItemPhysics", itemPhysics, this.conditionGroup)
         .visibleWhen(() -> this.condition.getSelectedValue().equals("ItemPhysics"));
      new SettingGroup(this, "Item ESP", itemESP);

      twoDItems.getToggleListeners().add((ModuleToggleListener) enabled -> this.onChoiceToggled(twoDItems, enabled));
      itemPhysics.getToggleListeners().add((ModuleToggleListener) enabled -> this.onChoiceToggled(itemPhysics, enabled));
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)40);
   }

   @Override
   public void onTick2() {
      this.enforceExclusiveState();
   }

   private void onConditionChanged() {
      if (this.syncing) {
         return;
      }
      this.syncing = true;
      try {
         boolean use2D = this.condition.getSelectedValue().equals("2DItems");
         Module selected = use2D ? this.twoDItems : this.itemPhysics;
         Module other = use2D ? this.itemPhysics : this.twoDItems;
         if (other.isToggled()) {
            other.setToggled(false, false);
         }
         if (!selected.isToggled()) {
            selected.setToggled(true, false);
         }
      } finally {
         this.syncing = false;
      }
   }

   private void onChoiceToggled(Module changed, boolean enabled) {
      if (this.syncing || !enabled) {
         return;
      }
      this.syncing = true;
      try {
         String wanted = changed == this.twoDItems ? "2DItems" : "ItemPhysics";
         if (!this.condition.getSelectedValue().equals(wanted)) {
            this.condition.setSelectedValue(wanted);
         }
         Module other = changed == this.twoDItems ? this.itemPhysics : this.twoDItems;
         if (other.isToggled()) {
            other.setToggled(false, false);
         }
      } finally {
         this.syncing = false;
      }
   }

   private void enforceExclusiveState() {
      if (this.syncing) {
         return;
      }
      boolean use2D = this.twoDItems.isToggled();
      boolean usePhysics = this.itemPhysics.isToggled();
      if (!use2D && !usePhysics) {
         return;
      }
      this.syncing = true;
      try {
         if (use2D && usePhysics) {
            if (this.condition.getSelectedValue().equals("2DItems")) {
               this.itemPhysics.setToggled(false, false);
            } else {
               this.twoDItems.setToggled(false, false);
            }
         } else if (use2D || usePhysics) {
            String wanted = use2D ? "2DItems" : "ItemPhysics";
            if (!this.condition.getSelectedValue().equals(wanted)) {
               this.condition.setSelectedValue(wanted);
            }
         }
      } finally {
         this.syncing = false;
      }
   }
}
