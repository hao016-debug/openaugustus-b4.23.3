package net.augustus.settings;

import java.io.IOException;
import net.augustus.ClientManagers;
import net.augustus.font.CustomFontUtil;
import net.augustus.font.FontManager;
import net.augustus.modules.Module;
import net.augustus.render.RenderUtil;
import net.minecraft.client.renderer.GlStateManager;

/**
 * Visual-only toggle rendered inside a module branch. The branch module keeps
 * its original {@code M_T} setting as the persisted source of truth.
 */
public final class ModuleBranchToggleSetting extends Setting {
   private static final int FALSE_LABEL_WIDTH = 40;
   private static final int TRUE_LABEL_WIDTH = 32;
   private final Module branch;
   private int labelWidth = -1;

   public ModuleBranchToggleSetting(SettingGroup group, Module branch) {
       super(null, group, "Enabled", false);
      this.branch = branch;
      this.markVisualOnly();
   }

   public boolean getValue() {
      return this.branch.isToggled();
   }

   public void setValue(boolean flag) {
      this.branch.setToggled(flag, false);
   }

   @Override
   public void render(int n, int n2, int n3, int n4, int n5, int n6, CustomFontUtil customFontUtil, boolean flag) {
      customFontUtil = FontManager.consolas30BooleanValue;
      super.render(n, n2, n3, n4, n5, n6, customFontUtil, flag);
      String label = this.getDisplayName() + ": ";
      if (this.consumeLabelDirty(this.labelWidth == -1)) {
         this.labelWidth = (int)customFontUtil.getStringWidth(label);
      }

      if (flag) {
         int textColor = ClientManagers.moduleManager.clickGui.textColor.getColorInt((byte)0);
         customFontUtil.drawString(label, (double)n3, (double)n4, textColor);
         String value = String.valueOf(this.getValue());
         int color = this.getValue()
            ? ClientManagers.moduleManager.clickGui.enabledColor.getColorInt((byte)0)
            : ClientManagers.moduleManager.clickGui.disabledColor.getColorInt((byte)0);
         GlStateManager.enableBlend();
         GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
         customFontUtil.drawString(
            value,
            (double)(n3 + this.labelWidth),
            (double)n4,
            RenderUtil.getHoveredColor(color, 0.16, n, n2, n3 + this.labelWidth - 8, n4 - 4, 60,
               (int)(customFontUtil.getFontHeight() + 5.0F))
         );
         float valueWidth = this.getValue() ? TRUE_LABEL_WIDTH : FALSE_LABEL_WIDTH;
         this.contentWidth = (int)((float)this.labelWidth + valueWidth + 20.0F);
      }
   }

   @Override
   public void resetToDefault() {
   }

   @Override
   public int getHeight() {
      return 27;
   }

   @Override
   public boolean mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
      super.mouseClicked(mouseX, mouseY, mouseButton);
      if (mouseButton == 0
         && RenderUtil.isHovered(
            (float)(this.renderX + this.labelWidth - 8), (float)(this.renderY - 4), 60.0F,
            (float)((int)this.renderFont.getFontHeight() + 5), mouseX, mouseY
         )) {
         this.setValue(!this.getValue());
         return true;
      }
      return false;
   }

   @Override
   public void renderTooltip() {
      this.drawDescriptionTooltip(this.labelWidth);
   }
}
