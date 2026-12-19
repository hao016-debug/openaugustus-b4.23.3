package net.augustus.modules.render;

import java.awt.Color;
import net.augustus.events.EventAttackEntity;
import net.augustus.events.listeners.AttackEntityListener;
import net.augustus.events.listeners.TickListener;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import org.lwjgl.input.Keyboard;
import xyz.daikirai.render.weaponmodel.BlockDeltaAssetManager;
import xyz.daikirai.render.weaponmodel.BlockDeltaPaths;
import xyz.daikirai.render.weaponmodel.FirstPersonWeaponRenderer;
import xyz.daikirai.render.weaponmodel.PlayerMotionController;
import xyz.daikirai.render.weaponmodel.PlayerMotionPose;
import xyz.daikirai.render.weaponmodel.ThirdPersonWeaponRenderer;
import xyz.daikirai.render.weaponmodel.WeaponAnimationController;
import xyz.daikirai.render.weaponmodel.WeaponAnimationSet;

/**
 * Block Delta weapon model replacement, ported from NeoRaven's WeaponModelModule.
 * Open Augustus owns module lifecycle and rendering hooks, so this class only adapts
 * settings, events and the three vanilla rendering call sites.
 */
public class WeaponModel extends Module implements TickListener, AttackEntityListener {
   private static final int[] INSPECT_KEYS = {
      Keyboard.KEY_Y, Keyboard.KEY_R, Keyboard.KEY_F, Keyboard.KEY_G,
      Keyboard.KEY_H, Keyboard.KEY_V, Keyboard.KEY_X, Keyboard.KEY_Z, Keyboard.KEY_NONE
   };

   public final StringValue weapon = new StringValue(this, "Weapon", "w01 重塑", new String[]{
      "w01 重塑", "w02 信条", "w03 北极星", "w04 坠星者", "w05 暗星",
      "w06 黑伤", "w07 龙牙", "w08 怜悯", "w09 黑海", "w10 赤枭",
      "w11 影锋", "w12 黑鹰", "w13 战术匕首", "w14 挽歌", "w15 电锯惊魂",
      "w16 处刑者1阶", "w17 处刑者2阶", "w18 处刑者3阶", "w19 处刑者4阶"
   });
   public final BooleanValue firstPerson = new BooleanValue(this, "First-person weapon", true);
   public final BooleanValue thirdPersonWeapon = new BooleanValue(this, "Third-person weapon", true);
   public final BooleanValue thirdPersonRun = new BooleanValue(this, "Third-person movement", true);
   public final BooleanValue selfOnlyRun = new BooleanValue(this, "Only animate self", true);
   public final BooleanValue metallic = new BooleanValue(this, "Metallic highlight", true);
   public final BooleanValue enchantGlint = new BooleanValue(this, "Enchantment glint", true);
   public final DoubleValue glintStrength = new DoubleValue(this, "Glint strength", 0.85, 0.1, 1.5, 2);
   public final BooleanValue sheathed = new BooleanValue(this, "Sheathed form", true);
   public final BooleanValue playSounds = new BooleanValue(this, "Weapon sounds", true);
   public final DoubleValue soundVolume = new DoubleValue(this, "Weapon sound volume", 0.85, 0.0, 1.5, 2);
   public final StringValue inspectKey = new StringValue(this, "Inspect weapon key", "Y", new String[]{
      "Y", "R", "F", "G", "H", "V", "X", "Z", "None"
   });
   public final DoubleValue weaponScale = new DoubleValue(this, "Weapon scale", 1.0, 0.5, 1.8, 2);
   public final DoubleValue handScale = new DoubleValue(this, "Hand scale", 1.0, 0.6, 1.5, 2);
   public final DoubleValue animationSpeed = new DoubleValue(this, "Weapon animation speed", 1.0, 0.5, 2.0, 2);
   public final DoubleValue attackAnimationLimit = new DoubleValue(this, "Attack animation limit", 20.0, 1.0, 20.0, 0);

   private final WeaponAnimationController animation = new WeaponAnimationController();
   private final BlockDeltaAssetManager assets = BlockDeltaAssetManager.getInstance();
   private EntityPlayerSP lastPlayer;
   private boolean lastSwing;
   private int lastSwingTick;
   private int lastDirectAttackTick = Integer.MIN_VALUE;
   private boolean inspectHeld;
   private AbstractClientPlayer posedPlayer;
   private PlayerMotionPose displayedPose;

   public WeaponModel() {
      super("WeaponModel", "Waffenmodell", new Color(62, 132, 255), Categorys.RENDER);
   }

   @Override
   public void onEnable() {
      this.resetMotion();
      if (!BlockDeltaPaths.hasModels()) {
         System.out.println("[WeaponModel] Missing config/model/blockdelta-config-assets.zip");
      }
   }

   @Override
   public void onDisable() {
      this.resetMotion();
      this.assets.reloadAll();
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)1);
      this.toggleEventSubscription((byte)40);
   }

   @Override
   public void onAttackEntity(EventAttackEntity event) {
      if (this.mc.thePlayer == null || !this.replaces(this.mc.thePlayer)) {
         return;
      }
      this.lastDirectAttackTick = this.mc.thePlayer.ticksExisted;
      BlockDeltaAssetManager.LoadedWeapon loaded = this.updateWeapon(this.mc.thePlayer);
      if (loaded != null) {
         this.animation.triggerAttack(loaded, (int)this.attackAnimationLimit.getValue());
      }
   }

   @Override
   public void onTick2() {
      if (!this.isToggled()) {
         return;
      }
      EntityPlayerSP player = this.mc.thePlayer;
      if (this.lastPlayer != player) {
         this.resetMotion();
         this.lastPlayer = player;
      }
      if (player == null || this.mc.theWorld == null || this.mc.isGamePaused()) {
         return;
      }

      BlockDeltaAssetManager.LoadedWeapon loaded = this.updateWeapon(player);
      boolean freshSwing = player.isSwingInProgress && (!this.lastSwing || player.swingProgressInt < this.lastSwingTick);
      this.lastSwing = player.isSwingInProgress;
      this.lastSwingTick = player.swingProgressInt;
      if (loaded != null && freshSwing && player.ticksExisted - 1 > this.lastDirectAttackTick) {
         this.animation.triggerAttack(loaded, (int)this.attackAnimationLimit.getValue());
      }

      int key = INSPECT_KEYS[this.inspectKey.getSelectedIndex()];
      boolean pressed = key != Keyboard.KEY_NONE && Keyboard.isCreated() && Keyboard.isKeyDown(key);
      if (loaded != null && this.firstPerson.getValue() && this.mc.currentScreen == null && pressed && !this.inspectHeld) {
         this.animation.triggerInspect(loaded);
      }
      this.inspectHeld = pressed;
      this.animation.tickSounds(loaded, this.playSounds.getValue(), (float)this.soundVolume.getValue(), this.speed());
      this.animation.advance(loaded, this.speed());
   }

   public boolean canRenderFirstPerson(EntityPlayerSP player) {
      if (!this.isToggled() || !this.firstPerson.getValue() || !this.replaces(player)) {
         return false;
      }
      BlockDeltaAssetManager.LoadedWeapon loaded = this.assets.getWeapon(this.weaponId());
      return loaded != null && loaded.firstPersonModel != null && loaded.handTracks != null;
   }

   public boolean renderFirstPerson(EntityPlayerSP player, float partialTicks) {
      BlockDeltaAssetManager.LoadedWeapon loaded = this.updateWeapon(player);
      if (loaded == null || loaded.firstPersonModel == null || loaded.handTracks == null) {
         return false;
      }
      WeaponAnimationSet.HandPose pose = this.animation.evaluateFirstPerson(loaded, this.speed());
      if (pose == null) {
         return false;
      }
      FirstPersonWeaponRenderer.render(player, loaded, pose, this.animation.getCurrentClip(),
         this.animation.getCurrentElapsedSeconds() * this.speed(), this.metallic.getValue(), this.glint(player.getHeldItem()),
         (float)this.weaponScale.getValue(), (float)this.handScale.getValue(), true, player.getBrightness(partialTicks));
      return true;
   }

   public boolean renderPlayerPose(ModelPlayer model, AbstractClientPlayer player, float limbSwing, float limbAmount,
                                   float age, float yaw, float pitch, float scale) {
      if (!this.isToggled()) {
         return false;
      }
      boolean isSelf = player == this.mc.thePlayer;
      boolean movement = this.thirdPersonRun.getValue() && (!this.selfOnlyRun.getValue() || isSelf);
      boolean weaponPose = this.thirdPersonWeapon.getValue() && this.replaces(player)
         && this.assets.getWeapon(this.weaponId()) != null;
      this.posedPlayer = player;
      this.displayedPose = PlayerMotionController.evaluate(player, age - player.ticksExisted, movement, weaponPose,
         weaponPose ? this.weaponId() : null, this.animation.getCurrentClip(), this.animation.getCurrentElapsedSeconds(), this.speed());
      if (this.displayedPose == null) {
         return false;
      }
      model.setRotationAngles(limbSwing, limbAmount, age, yaw, pitch, scale, player);
      ThirdPersonWeaponRenderer.drawPose(model, this.displayedPose, yaw, pitch, scale);
      return true;
   }

   public boolean renderThirdPerson(ModelBiped model, AbstractClientPlayer player, float partialTicks) {
      if (!this.isToggled() || !this.thirdPersonWeapon.getValue()
         || !this.replaces(player) || player.isInvisible()) {
         return false;
      }
      BlockDeltaAssetManager.LoadedWeapon loaded = this.assets.getWeapon(this.weaponId());
      if (loaded == null || loaded.worldModel == null) {
         return false;
      }
      PlayerMotionPose pose = this.posedPlayer == player ? this.displayedPose : null;
      GlStateManager.pushMatrix();
      try {
         ThirdPersonWeaponRenderer.drawWeapon(model, pose, loaded, this.animation.getCurrentClip(),
            this.animation.getCurrentElapsedSeconds() * this.speed(), (float)this.weaponScale.getValue(),
            this.metallic.getValue(), this.glint(player.getHeldItem()), player.getBrightness(partialTicks), player.isSneaking());
      } finally {
         GlStateManager.popMatrix();
      }
      return true;
   }

   private BlockDeltaAssetManager.LoadedWeapon updateWeapon(EntityPlayerSP player) {
      String id = this.weaponId();
      boolean holding = this.replaces(player) && (this.firstPerson.getValue() || this.thirdPersonWeapon.getValue());
      BlockDeltaAssetManager.LoadedWeapon loaded = holding ? this.assets.getWeapon(id) : null;
      this.animation.setPreferSheathedForm(this.sheathed.getValue());
      this.animation.updateHeldWeapon(id, loaded);
      return loaded;
   }

   private String weaponId() {
      return this.weapon.getSelectedValue().substring(0, 3);
   }

   private float speed() {
      return (float)this.animationSpeed.getValue();
   }

   private boolean replaces(AbstractClientPlayer player) {
      return player != null && player == this.mc.thePlayer && !player.isSpectator() && isMeleeWeapon(player.getHeldItem());
   }

   private static boolean isMeleeWeapon(ItemStack stack) {
      return stack != null && stack.stackSize > 0 && (stack.getItem() instanceof ItemSword || stack.getItem() instanceof ItemAxe);
   }

   private float glint(ItemStack stack) {
      return this.enchantGlint.getValue() && stack != null && stack.hasEffect() ? (float)this.glintStrength.getValue() : 0.0F;
   }

   private void resetMotion() {
      this.animation.reset();
      PlayerMotionController.clear();
      this.posedPlayer = null;
      this.displayedPose = null;
      this.lastSwing = false;
      this.lastDirectAttackTick = Integer.MIN_VALUE;
      this.inspectHeld = false;
   }

   public String getInfo() {
      return this.weaponId();
   }
}
