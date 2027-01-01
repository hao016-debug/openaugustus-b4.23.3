package net.augustus.modules.render.jello;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.augustus.ClientManagers;
import net.augustus.modules.render.AntiStrike;
import net.augustus.modules.render.Scoreboard;
import net.augustus.render.JelloBounceText;
import net.augustus.render.RenderUtil;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.ui.GuiIngameHook;
import net.augustus.utils.TextFormatUtil;
import net.augustus.utils.interfaces.MC;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.utils.render.ShaderRenderPass;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;

/**
 * JelloBounce Scoreboard style ported from
 * CCBlueX/LiquidBounce-Theme-JelloBounce (Scoreboard.svelte).
 */
public final class JelloBounceScoreboardRenderer implements MC {
   private static final float FONT_SIZE = 14.0F;
   private static final float CARD_RADIUS = 12.0F;
   private static final float HEADER_PADDING_Y = 7.0F;
   private static final float ENTRIES_PADDING = 10.0F;
   private static final float ROW_GAP = 15.0F;
   private static final float MIN_WIDTH = 200.0F;
   private static final int CARD_COLOR = 0x73000000;

   public void render(Scoreboard module, ScoreObjective objective, ScaledResolution sr) {
      if (module == null || objective == null || sr == null || mc.theWorld == null || mc.thePlayer == null) {
         return;
      }

      net.minecraft.scoreboard.Scoreboard scoreboard = objective.getScoreboard();
      List<Score> entries = new ArrayList<Score>();
      Collection sorted = scoreboard.getSortedScores(objective);
      for (Object obj : sorted) {
         Score score = (Score)obj;
         if (score.getPlayerName() != null && !score.getPlayerName().startsWith("#")) {
            entries.add(score);
         }
      }
      if (entries.size() > 15) {
         entries = new ArrayList<Score>(entries.subList(entries.size() - 15, entries.size()));
      }

      String fontName = module.font.getSelectedValue();
      String header = this.formatHeader(objective.getDisplayName());
      List<String> names = new ArrayList<String>();
      float maxRowWidth = 0.0F;
      for (Score score : entries) {
         String name = ScorePlayerTeam.formatPlayerName(scoreboard.getPlayersTeam(score.getPlayerName()), score.getPlayerName());
         name = this.formatLine(name);
         names.add(name);
         maxRowWidth = Math.max(maxRowWidth, JelloBounceText.width(name, fontName, FONT_SIZE));
      }

      float lineHeight = Math.max(14.0F, JelloBounceText.height("Ag", fontName, FONT_SIZE));
      float headerTextHeight = JelloBounceText.height(header, fontName, FONT_SIZE);
      float headerHeight = headerTextHeight + HEADER_PADDING_Y * 2.0F;
      float headerWidth = JelloBounceText.width(header, fontName, FONT_SIZE);
      float cardWidth = Math.max(MIN_WIDTH, Math.max(maxRowWidth, headerWidth) + ENTRIES_PADDING * 2.0F);
      float entriesHeight = entries.size() * lineHeight + ENTRIES_PADDING * 2.0F;
      float cardHeight = headerHeight + entriesHeight;

      double scaleValue = module.scale.getValue(true);
      if (scaleValue <= 0.0D) {
         return;
      }

      float designScale = (float)(scaleValue * 0.5D);
      float screenWidth = (float)mc.displayWidth / designScale;
      float screenHeight = (float)mc.displayHeight / designScale;
      float x = (screenWidth - cardWidth) * (float)(module.positionX.getValue() / 100.0D);
      float y;
      if (module.stick.getValue()) {
         double arrayScale = ClientManagers.moduleManager.arrayList.font.getSelectedValue().equals("Minecraft")
            ? ClientManagers.moduleManager.arrayList.scale.getValue()
            : 1.0D;
         y = (float)(GuiIngameHook.arrayListBottomY * arrayScale * 2.0D / scaleValue);
         if (y + cardHeight > screenHeight) {
            y = Math.max(0.0F, screenHeight - cardHeight);
         }
      } else {
         y = (screenHeight - cardHeight) * (float)(module.positionY.getValue() / 100.0D);
      }

      final float cardX = x;
      final float cardY = y;
      final float width = cardWidth;
      final float height = cardHeight;
      final BlurShadowSettings settings = module.blurShadowSettings;

      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / (float)sr.getScaleFactor(), 1.0F / (float)sr.getScaleFactor(), 1.0F);
      GlStateManager.scale((float)scaleValue, (float)scaleValue, 1.0F);
      GlStateManager.scale(0.5F, 0.5F, 1.0F);

      BlurShadowManager.enableOneShotPass(settings.isBlurActive(), settings.isShadowActive());
      BlurShadowManager.submitRenderTask(false, pass -> this.renderBackground(pass, settings, cardX, cardY, width, height));

      boolean shadow = module.jelloFontShadow.getValue();
      float physicalScale = (float)(scaleValue * 0.5D);
      float physicalFontSize = FONT_SIZE * physicalScale;
      GlStateManager.pushMatrix();
      GlStateManager.scale(1.0F / physicalScale, 1.0F / physicalScale, 1.0F);
      JelloBounceText.beginBatch();
      float physicalHeaderWidth = JelloBounceText.width(header, fontName, physicalFontSize);
      float headerX = x * physicalScale + (cardWidth * physicalScale - physicalHeaderWidth) / 2.0F;
      float headerY = (y + HEADER_PADDING_Y) * physicalScale;
      JelloBounceText.draw(header, headerX, headerY, fontName, physicalFontSize, 0xFFFFFFFF, shadow);

      float entriesTop = y + headerHeight + ENTRIES_PADDING;
      for (int i = 0; i < entries.size(); i++) {
         String name = names.get(i);
         float nameHeight = JelloBounceText.height(name, fontName, physicalFontSize);
         float rowTop = (entriesTop + i * lineHeight) * physicalScale;
         float rowHeight = lineHeight * physicalScale;
         float rowY = rowTop + (rowHeight - nameHeight) / 2.0F;
         JelloBounceText.draw(name, (x + ENTRIES_PADDING) * physicalScale, rowY, fontName, physicalFontSize, 0xFFFFFFFF, shadow);
      }

      JelloBounceText.endBatch();
      GlStateManager.popMatrix();
      GlStateManager.popMatrix();
      RenderUtil.resetGlColorState();
   }

   private void renderBackground(ShaderRenderPass pass, BlurShadowSettings settings, float x, float y, float width, float height) {
      boolean maskPass = pass == ShaderRenderPass.SHADOW || pass == ShaderRenderPass.BLUR;
      int color = maskPass ? settings.resolvePassColor(pass, Color.black.getRGB()) : settings.resolvePassColor(ShaderRenderPass.NONE, CARD_COLOR);
      RenderUtil.drawRoundedRect(x, y, x + width, y + height, CARD_RADIUS, 1, color);
   }

   private String formatHeader(String displayName) {
      if (AntiStrike.DOMAIN_PATTERN.matcher(displayName).find()) {
         ClientManagers.moduleManager.antiStrike.updateScoreboardTitleServer(displayName);
         if (ClientManagers.moduleManager.antiStrike.isToggled() && ClientManagers.moduleManager.antiStrike.replaceServerName.getValue()) {
            String[] parts = displayName.split("\\.");
            return new StringBuilder().append(TextFormatUtil.extractFormattingCodes(parts[0], (char)167)).append("Augustus.top").toString();
         }
      } else {
         ClientManagers.moduleManager.antiStrike.updateScoreboardTitleServer("");
      }
      return displayName;
   }

   private String formatLine(String line) {
      if (AntiStrike.DOMAIN_PATTERN.matcher(line).find()) {
         ClientManagers.moduleManager.antiStrike.updateScoreboardLineServer(line);
         if (ClientManagers.moduleManager.antiStrike.isToggled() && ClientManagers.moduleManager.antiStrike.replaceServerName.getValue()) {
            String[] parts = line.split("\\.");
            return new StringBuilder().append(TextFormatUtil.extractFormattingCodes(parts[0], (char)167)).append("Augustus.top").toString();
         }
      }
      return line;
   }
}
