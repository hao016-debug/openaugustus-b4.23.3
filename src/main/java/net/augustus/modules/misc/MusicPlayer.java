package net.augustus.modules.misc;

import java.awt.Color;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.music.MusicPlayerManager;
import net.augustus.music.WorldLyrics;
import net.augustus.settings.ActionSetting;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.DoubleValue;
import net.augustus.settings.StringValue;
import net.augustus.settings.TextInputSetting;

/** Local folder music player with NeoRaven-style world-space lyrics. */
public class MusicPlayer extends Module {
   public final TextInputSetting musicFolder;
   public final TextInputSetting ffmpegPath;
   public final StringValue playbackMode;
   public final DoubleValue volume;
   public final BooleanValue lyrics3D;
   public final DoubleValue lyricScale;
   public final DoubleValue lyricDistance;
   public final DoubleValue lyricOffsetX;
   public final DoubleValue lyricOffsetY;
   public final DoubleValue lyricSpread;
   public final BooleanValue lyricGlow;
   public final BooleanValue lyricWiggle;
   public final BooleanValue lyricWordPop;
   public final BooleanValue lyricRainbow;
   public final BooleanValue lyricTranslation;
   public final BooleanValue lyricFollowView;
   public final ActionSetting playPauseAction;
   public final ActionSetting nextTrackAction;
   public final ActionSetting previousTrackAction;
   public final ActionSetting rescanAction;

   public MusicPlayer() {
      super("MusicPlayer", "Music Player", new Color(255, 108, 148), Categorys.MISC);
      this.musicFolder = new TextInputSetting(this, "MusicFolder", "D:\\Music");
      this.ffmpegPath = new TextInputSetting(this, "FFmpegPath", "D:\\tools\\ffmpeg\\bin\\ffmpeg.exe");
      this.playbackMode = new StringValue(this, "PlaybackMode", "Queue", new String[]{"Queue", "Shuffle"});
      this.volume = new DoubleValue(this, "Volume", 70.0, 0.0, 100.0, 0);

      this.lyrics3D = new BooleanValue(this, "Lyrics3D", true);
      this.lyricScale = new DoubleValue(this, "LyricScale", 1.0, 0.4, 2.5, 2);
      this.lyricDistance = new DoubleValue(this, "LyricDistance", 12.0, 0.0, 48.0, 1);
      this.lyricOffsetX = new DoubleValue(this, "LyricOffsetX", 0.0, -8.0, 8.0, 2);
      this.lyricOffsetY = new DoubleValue(this, "LyricOffsetY", 0.4, -6.0, 6.0, 2);
      this.lyricSpread = new DoubleValue(this, "LyricSpread", 20.0, 0.0, 60.0, 0);
      this.lyricGlow = new BooleanValue(this, "LyricGlow", true);
      this.lyricWiggle = new BooleanValue(this, "LyricWiggle", true);
      this.lyricWordPop = new BooleanValue(this, "LyricWordPop", true);
      this.lyricRainbow = new BooleanValue(this, "LyricRainbow", false);
      this.lyricTranslation = new BooleanValue(this, "LyricTranslation", true);
      this.lyricFollowView = new BooleanValue(this, "LyricFollowView", true);

      this.playPauseAction = new ActionSetting(this, "Play / Pause", this::playPause);
      this.nextTrackAction = new ActionSetting(this, "Next track", this::nextTrack);
      this.previousTrackAction = new ActionSetting(this, "Previous track", this::previousTrack);
      this.rescanAction = new ActionSetting(this, "Rescan folder", this::rescan);
   }

   @Override
   public void onEnable() {
      this.applySettings();
   }

   @Override
   public void onDisable() {
      MusicPlayerManager.get().pause();
      WorldLyrics.reset();
   }

   @Override
   public void updateEventSubscriptions() {
   }

   /** Called after world shaders/fog have completed, before the HUD is drawn. */
   public void onPostWorldRender(float partialTicks) {
      this.applySettings();
      WorldLyrics.render(partialTicks, this);
   }

   private void applySettings() {
      MusicPlayerManager manager = MusicPlayerManager.get();
      manager.setShuffle("Shuffle".equals(this.playbackMode.getSelectedValue()));
      manager.setVolume((float)(this.volume.getValue() / 100.0));
      manager.setFFmpegPath(this.ffmpegPath.getValue());
   }

   private void playPause() {
      this.runCommand(new Runnable() {
         @Override
         public void run() {
            MusicPlayerManager.get().togglePlayback(musicFolder.getValue());
         }
      });
   }

   private void nextTrack() {
      this.runCommand(new Runnable() {
         @Override
         public void run() {
            MusicPlayerManager.get().next(musicFolder.getValue());
         }
      });
   }

   private void previousTrack() {
      this.runCommand(new Runnable() {
         @Override
         public void run() {
            MusicPlayerManager.get().previous(musicFolder.getValue());
         }
      });
   }

   private void rescan() {
      this.runCommand(new Runnable() {
         @Override
         public void run() {
            MusicPlayerManager.get().rescan(musicFolder.getValue());
         }
      });
   }

   private void runCommand(Runnable command) {
      if (!this.isToggled()) {
         this.toggle();
      }
      this.applySettings();
      command.run();
   }
}
