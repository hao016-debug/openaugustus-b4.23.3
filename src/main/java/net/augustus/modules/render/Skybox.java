package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;

/** Custom procedural skybox ported from NeoRaven's Skybox module. */
public class Skybox extends Module {
   private static final int OCTAVES_FAST = 3;
   private static final int OCTAVES_BALANCED = 4;
   private static final int OCTAVES_DETAILED = 6;

   private final StringValue preset;
   private final ColorSetting color;
   private final DoubleValue animationSpeed;
   private final DoubleValue scale;
   private final DoubleValue intensity;
   private final DoubleValue strikeInterval;
   private final DoubleValue strikeChance;
   private final DoubleValue strikeGlow;
   private final StringValue quality;
   private final DoubleValue resolution;

   public Skybox() {
      super("Skybox", "Custom procedural skybox", new Color(113, 141, 255), Categorys.RENDER);
      this.preset = new StringValue(this, "Preset", "Clouds", new String[]{"Clouds", "Thunder", "Pulsar"});
      this.color = new ColorSetting(this, "Color", new Color(-9335297, true));
      this.animationSpeed = new DoubleValue(this, "AnimationSpeed", 1.0, 0.1, 5.0, 1);
      this.scale = new DoubleValue(this, "Scale", 5.0, 1.0, 20.0, 1);
      this.intensity = new DoubleValue(this, "Intensity", 1.0, 0.1, 5.0, 1);
      this.strikeInterval = new DoubleValue(this, "StrikeInterval", 4.0, 1.0, 10.0, 1);
      this.strikeChance = new DoubleValue(this, "StrikeChance", 0.65, 0.0, 1.0, 2);
      this.strikeGlow = new DoubleValue(this, "StrikeGlow", 1.0, 0.1, 3.0, 1);
      this.quality = new StringValue(this, "Quality", "Balanced", new String[]{"Fast", "Balanced", "Detailed"});
      this.resolution = new DoubleValue(this, "Resolution", 50.0, 25.0, 100.0, 0);
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
   }

   public int getPresetIndex() {
      String selected = this.preset.getSelectedValue();
      if (selected.equals("Thunder")) {
         return 1;
      }
      return selected.equals("Pulsar") ? 2 : 0;
   }

   public int getSkyColor() {
      return this.color.getColorInt((byte)0);
   }

   public float getAnimationSpeed() {
      return (float)this.animationSpeed.getValue();
   }

   public float getSkyScale() {
      return (float)this.scale.getValue();
   }

   public float getIntensity() {
      return (float)(this.intensity.getValue() / 100.0D);
   }

   public float getStrikeInterval() {
      return (float)this.strikeInterval.getValue();
   }

   public float getStrikeChance() {
      return (float)this.strikeChance.getValue();
   }

   public float getStrikeGlow() {
      return (float)this.strikeGlow.getValue();
   }

   public int getOctaves() {
      String selected = this.quality.getSelectedValue();
      if (selected.equals("Fast")) {
         return OCTAVES_FAST;
      }
      return selected.equals("Detailed") ? OCTAVES_DETAILED : OCTAVES_BALANCED;
   }

   public float getResolution() {
      return (float)Math.max(0.25D, Math.min(1.0D, this.resolution.getValue() / 100.0D));
   }
}
