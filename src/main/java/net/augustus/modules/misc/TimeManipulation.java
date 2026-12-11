package net.augustus.modules.misc;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.utils.input.KeyboardInputUtil;
import net.augustus.events.listeners.RenderListener;
import net.augustus.ClientManagers;
import net.augustus.utils.input.MouseInputUtil;
import net.augustus.utils.MoveUtil;
import net.augustus.events.listeners.LoadWorldListener;
import net.augustus.events.listeners.TimerListener;
import net.augustus.events.EventLoadWorld;
import net.augustus.utils.world.BlockUtil;
import net.augustus.events.EventTimer;
import net.augustus.utils.combat.CombatTargetUtil;
import net.augustus.render.RenderUtil;
import net.augustus.utils.player.PlayerUtil;
import net.augustus.utils.rotation.RotationUtil;
import net.augustus.utils.simulation.SimulatedPlayer;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.SettingGroup;
import net.augustus.settings.DoubleValue;
import net.augustus.utils.TimeHelper;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

public class TimeManipulation extends Module implements RenderListener, LoadWorldListener, TimerListener {
   private final TimeHelper idleChargeTimer;
   public final TimeHelper timerRangeCooldown;
   public final DoubleValue minTicksAvailable;
   public final DoubleValue maxChargingTicks;
   public final BooleanValue correct;
   public final BooleanValue autoCharge;
   public final BooleanValue sneakCharge;
   public final BooleanValue updateEntityPositions;
   public final BooleanValue resetAtWorldChange;
   public final BooleanValue timerRangeBool;
   public final SettingGroup timerRange;
   public final DoubleValue delay;
   public final DoubleValue timerTicksForward;
   public final DoubleValue threshold;
   public final DoubleValue maxTargetHurtTime;
   public final BooleanValue onlyOnGround;
   public final BooleanValue dynamic;
   public final BooleanValue onlyKillAura;
   public final BooleanValue clickCheck;
   public final BooleanValue forbiddenSneak;

   public TimeManipulation() {
       super("TimeManipulation", "ZeitManipulation", new Color(50, 168, 82), Categorys.MISC);
      this.idleChargeTimer = new TimeHelper();
      this.timerRangeCooldown = new TimeHelper();
      this.minTicksAvailable = new DoubleValue(this, "MinTicksAvailable", 0.0, -10.0, 10.0, 0);
      this.maxChargingTicks = new DoubleValue(this, "MaxChargingTicks", 8.0, 1.0, 100.0, 0);
      this.correct = new BooleanValue(this, "Correct", true);
      this.autoCharge = new BooleanValue(this, "AutoCharge", false);
      this.sneakCharge = new BooleanValue(this, "SneakCharge", true);
      this.updateEntityPositions = new BooleanValue(this, "UpdateEntityPositions", false);
      this.resetAtWorldChange = new BooleanValue(this, "ResetAtWorldChange", true);
      this.timerRangeBool = (BooleanValue)new BooleanValue(this, "TimerRangeBool", false).withDisplayName("TimerRange");
      SettingGroup doubleValue = new SettingGroup(this, "TimerRange");
      this.timerRange = doubleValue.visibleWhen(this.timerRangeBool::getValue);
      this.delay = new DoubleValue(this, "Delay", 0.0, 0.0, 20000.0, 0, this.timerRange);
      this.timerTicksForward = new DoubleValue(this, "TimerTicksForward", 3.0, 1.0, 10.0, 0, this.timerRange);
      this.threshold = new DoubleValue(this, "Threshold", 50.0, 0.0, 100.0, 0, this.timerRange);
      this.maxTargetHurtTime = new DoubleValue(this, "MaxTargetHurtTime", 4.0, 0.0, 10.0, 0, this.timerRange);
      this.onlyOnGround = new BooleanValue(this, "OnlyOnGround", false, this.timerRange);
      this.dynamic = new BooleanValue(this, "Dynamic", true, this.timerRange);
      this.onlyKillAura = new BooleanValue(this, "OnlyKillAura", true, this.timerRange);
      this.clickCheck = new BooleanValue(this, "ClickCheck", false, this.timerRange);
      this.forbiddenSneak = new BooleanValue(this, "ForbiddenSneak", true, this.timerRange);
   }

   static boolean teleporting;

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
      teleporting = false;
      mc.gameElapsedTicks = 0L;
      mc.realElapsedTicks = 0L;
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)32);
      this.toggleEventSubscription((byte)17);
      this.toggleEventSubscription((byte)41);
   }

   @Override
   public void onTimer(EventTimer event) {
      if (!this.timerRangeBool.getValue()) {
         return;
      }

      if (BlockUtil.isScaffoldActiveAndValid()
         || !mc.isNotInGui()
         || mc.theWorld == null
         || mc.thePlayer == null
         || ClientManagers.moduleManager.airStuck.isToggled()
         || ClientManagers.moduleManager.bugUp.buggingUp && ClientManagers.moduleManager.bugUp.isToggled()
         || this.forbiddenSneak.getValue() && mc.thePlayer.isSneaking()
         || this.clickCheck.getValue() && !mc.gameSettings.keyBindAttack.isKeyDown()
         || this.onlyOnGround.getValue() && !mc.thePlayer.onGround) {
         return;
      }

      if (!this.timerRangeCooldown.reached2((long)this.delay.getValue())
         || !(ClientManagers.moduleManager.killAura.isToggled() && ClientManagers.moduleManager.killAura.target != null
            || ClientManagers.moduleManager.aimBot.isToggled() && ClientManagers.moduleManager.aimBot.target != null
            || !this.onlyKillAura.getValue())) {
         return;
      }

      teleporting = false;
      EntityLivingBase activeTarget = CombatTargetUtil.getActiveTarget();
      if (this.onlyKillAura.getValue()) {
         if (activeTarget != null) {
            this.tryTimer(event, activeTarget);
         }
      } else if (activeTarget != null) {
         this.tryTimer(event, activeTarget);
      } else {
         for (Object obj : mc.theWorld.loadedEntityList) {
            if (!(obj instanceof EntityLivingBase)) {
               continue;
            }

            EntityLivingBase target = (EntityLivingBase)obj;
            if (target != mc.thePlayer && !target.isDead && this.tryTimer(event, target)) {
               break;
            }

            if (!this.dynamic.getValue()) {
               break;
            }
         }
      }
   }

   private boolean tryTimer(EventTimer event, EntityLivingBase target) {
      if (target == null || target == mc.thePlayer || target.isDead || target.hurtTime > this.maxTargetHurtTime.getValue()) {
         return false;
      }

      int ticks = this.predictTimerRangeTicks(target, (int)this.timerTicksForward.getValue());
      if (ticks <= 0) {
         return false;
      }

      teleporting = true;
      event.setExtraTicks(ticks);
      if (ClientManagers.moduleManager.debug.isToggled() && ClientManagers.moduleManager.debug.timerRangeDebug.getValue()) {
         ClientManagers.moduleManager.debug.outputDebugMessage("Timered: " + ticks);
      }

      this.timerRangeCooldown.reset();
      return true;
   }

   private int predictTimerRangeTicks(EntityLivingBase target, int maxTicks) {
      AxisAlignedBB box = RotationUtil.getExpandedEntityBox(target)
         .offset(
            target.serverPosX / 32.0D - target.posX,
            target.serverPosY / 32.0D - target.posY,
            target.serverPosZ / 32.0D - target.posZ
         );
      if (PlayerUtil.getDistance(box) <= 3.0D) {
         return 0;
      }

      SimulatedPlayer simulatedPlayer = SimulatedPlayer.fromClientPlayer(mc.thePlayer.movementInput, 1, mc.thePlayer.rotationYaw);
      double thresholdFactor = this.threshold.getValue() / 100.0D;

      for (int ticks = 0; ticks <= maxTicks; ticks++) {
         double distance = PlayerUtil.getDistance(simulatedPlayer.getPosEyes(), box);
         if (distance < 2.0D + thresholdFactor) {
            break;
         }

         if (distance > 3.0D) {
            simulatedPlayer.tick();
            continue;
         }

         return ticks;
      }

      return 0;
   }

   public static boolean needSnap() {
      return teleporting;
   }

   public boolean shouldChargeTick(int n) {
      boolean flag;
      exitBlock: {
         if (mc.thePlayer != null && this.isChargeConditionMet()) {
            if (((double)n) < this.maxChargingTicks.getValue(true)) {
               flag = true;
               break exitBlock;
            }
         }

         flag = false;
      }

      boolean flag3 = flag;
      if (mc.thePlayer != null && ClientManagers.moduleManager.debug.isToggled() && ClientManagers.moduleManager.debug.timeManipulation.getValue()) {
         String str = "TickBuffer: " + n;
         ClientManagers.moduleManager.debug.outputDebugMessage(str);
      }

      return flag3;
   }

   @Override
   public void onLoadWorld(EventLoadWorld event) {
      teleporting = false;
      if (this.resetAtWorldChange.getValue()) {
         mc.gameElapsedTicks = 0L;
         mc.realElapsedTicks = 0L;
      }
   }

   @Override
   public void onRender(float f, ScaledResolution sr) {
      int n = (int)(mc.realElapsedTicks - mc.gameElapsedTicks);
      mc.fontRendererObj.drawString("" + n, sr.getScaledWidth() - mc.fontRendererObj.getStringWidth("" + n), sr.getScaledHeight() - 30, -1);
      RenderUtil.resetGlColorState();
   }

   private boolean isChargeConditionMet() {
      boolean flag = this.sneakCharge.getValue() && KeyboardInputUtil.isKeyDown(mc.gameSettings.keyBindSneak.getKeyCode()) && mc.isNotInGui();
      if (this.autoCharge.getValue()) {
         if (mc.currentScreen == null
            && mc.thePlayer != null
            && mc.theWorld != null
            && !MoveUtil.hasHorizontalMotion()
            && mc.thePlayer.ticksExisted > 20
            && !MouseInputUtil.isButtonDown(0)
            && !MouseInputUtil.isButtonDown(1)) {
            for (int i = 0; i < 223; i++) {
               if (KeyboardInputUtil.isKeyDown(i)) {
                  this.idleChargeTimer.reset();
                  break;
               }
            }

            if (this.idleChargeTimer.reached2(100L)) {
               flag = true;
            }
         } else {
            this.idleChargeTimer.reset();
         }
      }

      return this.timerRangeBool.getValue() || flag;
   }

   public void updateOtherEntities() {
      if (mc.theWorld != null) {
         for (int i = 0; i < mc.theWorld.loadedEntityList.size(); i++) {
            Entity entity = (Entity)mc.theWorld.loadedEntityList.get(i);
            if (!(entity instanceof EntityPlayerSP)) {
               mc.theWorld.updateEntity(entity);
            }
         }
      }
   }

   @Override
   public void onTimer2(EventTimer event) {
   }

}
