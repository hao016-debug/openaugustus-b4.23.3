package net.augustus.modules.render;

import java.awt.Color;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import net.augustus.modules.Categorys;
import net.augustus.modules.Module;
import net.augustus.utils.render.ShaderRenderPass;
import net.augustus.font.DynamicFontUtil;
import net.augustus.events.listeners.RenderListener;
import net.augustus.settings.BlurShadowSettings;
import net.augustus.ClientManagers;
import net.augustus.utils.file.ClientFileUtil;
import net.augustus.settings.ColorSetting;
import net.augustus.settings.TextInputSetting;
import net.augustus.settings.ActionSetting;
import net.augustus.font.FontManager;
import net.augustus.render.RenderUtil;
import net.augustus.utils.render.BlurShadowManager;
import net.augustus.Augustus;
import net.augustus.utils.render.GlStateSaver;
import net.augustus.ui.GuiIngameHook;
import net.augustus.settings.SettingChangeListener;
import net.augustus.events.listeners.GuiScaleListener;
import net.augustus.settings.SettingVisibilityCondition;
import net.augustus.utils.animation.EasingType;
import net.augustus.utils.animation.AnimationUtil;
import net.augustus.settings.BooleanValue;
import net.augustus.settings.StringValue;
import net.augustus.settings.DoubleValue;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

public class ArrayList extends Module implements GuiScaleListener, RenderListener {
   private final java.util.ArrayList visibleModules;
   private boolean needsAnimationReset;
   private final DoubleValue xPos;
   private final DoubleValue yPos;
   public final StringValue side;
   public final StringValue sorting;
   public final StringValue suffix;
   public final TextInputSetting customSuffix;
   public final StringValue suffixCasing;
   public final StringValue casing;
   public final BooleanValue spacing;
   public final ColorSetting suffixColor;
   public final BooleanValue randomColor;
   public final ColorSetting customColor;
   public final BooleanValue backgound;
   public final ColorSetting backgroundColor;
   public final DoubleValue roundFactor;
   public final BooleanValue line;
   public final DoubleValue lineWidth;
   public final DoubleValue lineGap;
   public final BooleanValue customLineColor;
   public final ColorSetting lineColor;
   public final BlurShadowSettings blurShadowSettings;
   public final StringValue font;
   public final ActionSetting openCustomFontFolder;
   public final BooleanValue bold;
   public final DoubleValue verticalSpacing;
   public final DoubleValue scale;
   public final DoubleValue fontSize;
   public final BooleanValue fontShadow;
   public final StringValue toggleAnimation2;
   public final DoubleValue animationTime;
   private final GlStateSaver glStateSaver;
   private static final int MAX_ARC_SEGMENTS = 8;
   private static final float[][] ARC_COS = new float[MAX_ARC_SEGMENTS + 1][];
   private static final float[][] ARC_SIN = new float[MAX_ARC_SEGMENTS + 1][];
   private float[] backgroundRects = new float[64];
   private final float[] backgroundOutline = new float[8 * (MAX_ARC_SEGMENTS + 3)];
   private DynamicFontUtil customFont;
   private final FontRenderer fontRenderer;
   private boolean animationsEnabled;
   private int lastFontSize;

   public ArrayList() {
       super("ArrayList", "Modulliste", Color.CYAN, Categorys.RENDER);
      this.visibleModules = new java.util.ArrayList();
      this.needsAnimationReset = false;
      this.xPos = new DoubleValue(this, "X-Pos", 100.0, 0.0, 100.0, 2);
      this.yPos = new DoubleValue(this, "Y-Pos", 0.0, 0.0, 100.0, 2);
      this.side = new StringValue(this, "Side", "Right", new String[]{"Left", "Right"});
      this.sorting = new StringValue(this, "Sorting", "Length", new String[]{"Alphabet", "Length"});
      this.suffix = new StringValue(this, "Suffix", "Dash", new String[]{"None", "Simple", "Dash", "Bracket", "Colon", "Custom"});
      this.customSuffix = (TextInputSetting)new TextInputSetting(this, "CustomSuffix", "?").withVisibility(() -> this.isCustomSuffixVisible());
      StringValue booleansSetting2 = (StringValue)new StringValue(this, "SuffixCasing", "Default", new String[]{"Default", "UpperCase", "LowerCase"}).withVisibility(() -> this.isSuffixCasingVisible());
      SettingChangeListener listener = () -> this.recalculateModuleDimensions();
      this.suffixCasing = (StringValue)booleansSetting2.withChangeListener(listener);
      StringValue booleansSetting3 = new StringValue(this, "Casing", "Default", new String[]{"Default", "UpperCase", "LowerCase"});
      listener = () -> this.recalculateModuleDimensions();
      this.casing = (StringValue)booleansSetting3.withChangeListener(listener);
      BooleanValue booleanValue = new BooleanValue(this, "Spacing", false);
      listener = () -> this.recalculateModuleDimensions();
      this.spacing = (BooleanValue)booleanValue.withChangeListener(listener);
      this.suffixColor = (ColorSetting)new ColorSetting(this, "SuffixColor", Color.white).withVisibility(() -> this.isSuffixColorVisible());
      this.randomColor = new BooleanValue(this, "RandomColor", false);
      this.customColor = ((ColorSetting)new ColorSetting(this, "CustomColor", Augustus.getInstance().getClientColor()).withVisibility(() -> this.isCustomColorVisible())).withFadeDefault(true).withDefaultFadeColor(new Color(1, 254, 177)).withDefaultFadeDistance((byte)50).withDefaultFadeSpeed((byte)43);
      this.backgound = (BooleanValue)new BooleanValue(this, "Backgound", true).withDisplayName("BackGround");
      ColorSetting colorSetting7 = new ColorSetting(this, "BackGroundColor", new Color(0, 0, 0, 119));
      BooleanValue backgound2 = this.backgound;
      this.backgound.getClass();
      BooleanValue booleanValue3 = backgound2;
      this.backgroundColor = (ColorSetting)colorSetting7.withVisibility(() -> booleanValue3.getValue());
      this.roundFactor = new DoubleValue(this, "RoundFactor", 0.0, 0.0, 11.0, 0).visibleWhen(() -> this.backgound.getValue());
      this.line = new BooleanValue(this, "Line", false);
      DoubleValue stringValue = new DoubleValue(this, "LineWidth", 3.0, 0.0, 10.0, 0);
      backgound2 = this.line;
      this.line.getClass();
      BooleanValue booleanValue4 = backgound2;
      this.lineWidth = stringValue.visibleWhen(() -> booleanValue4.getValue());
      DoubleValue stringValue2 = new DoubleValue(this, "LineGap", 0.0, 0.0, 10.0, 0);
      backgound2 = this.line;
      this.line.getClass();
      BooleanValue booleanValue5 = backgound2;
      this.lineGap = stringValue2.visibleWhen(() -> booleanValue5.getValue());
      BooleanValue booleanValue6 = new BooleanValue(this, "CustomLineColor", false);
      backgound2 = this.line;
      this.line.getClass();
      BooleanValue booleanValue7 = backgound2;
      this.customLineColor = (BooleanValue)booleanValue6.withVisibility(() -> booleanValue7.getValue());
      this.lineColor = (ColorSetting)new ColorSetting(this, "LineColor", Color.BLUE).withVisibility(() -> this.isLineColorVisible());
      this.blurShadowSettings = new BlurShadowSettings(this).withCustomShadowColor2(Augustus.getInstance().getClientColor());
      StringValue booleansSetting4 = new StringValue(
         this,
         "Font",
         "Minecraft",
         new String[]{
            "Minecraft",
            "Verdana",
            "Arial",
            "Roboto",
            "Comfortaa",
            "Esp",
            "GoldBil",
            "Jello",
            "ProductSans",
            "MuseoSans",
            "Borel",
            "Rubik",
            "RubikBold",
            "Tahoma",
            "TahomaBold"
         }
      );
      listener = () -> this.updateSelectedFont();
      this.font = (StringValue)booleansSetting4.withChangeListener(listener);
      this.openCustomFontFolder = new ActionSetting(this, "Open custom font folder", () -> openCustomFontsFolder());
      BooleanValue booleanValue8 = new BooleanValue(this, "Bold", false);
      SettingVisibilityCondition condition10 = () -> {
         return this.font.getSelectedValue().equals("Minecraft");
      };
      BooleanValue booleanValue9 = (BooleanValue)booleanValue8.withVisibility(condition10);
      listener = () -> this.recalculateModuleDimensions();
      this.bold = (BooleanValue)booleanValue9.withChangeListener(listener);
      this.verticalSpacing = new DoubleValue(this, "VerticalSpacing", 1.0, -5.0, 5.0, 0);
      this.scale = new DoubleValue(this, "Scale", 2.0, 0.5, 4.0, 2).visibleWhen(() -> this.isMinecraftScaleVisible());
      this.fontSize = new DoubleValue(this, "FontSize", 16.0, 16.0, 80.0, 0).visibleWhen(() -> this.isFontSizeVisible());
      this.fontShadow = new BooleanValue(this, "FontShadow", true);
      StringValue booleansSetting5 = new StringValue(this, "ToggleAnimation", "easeInOutBack", AnimationUtil.getEasingNames(true));
      listener = () -> this.needsAnimationReset = true;
      this.toggleAnimation2 = (StringValue)booleansSetting5.withChangeListener(listener);
      this.animationTime = new DoubleValue(this, "AnimationTime", 520.0, 0.0, 2000.0, 0).visibleWhen(() -> this.isAnimationTimeVisible());
      this.glStateSaver = GlStateSaver.create();
      this.customFont = FontManager.robotoArrayList;
      this.animationsEnabled = true;
      this.lastFontSize = 0;
      this.fontRenderer = mc.fontRendererObj;
      this.refreshFontOptions();
   }

   @Override
   public void onEnable() {
      this.needsAnimationReset = true;
      this.updateSelectedFont();
      this.recalculateModuleDimensions();
      FontManager.reloadCustomFonts();
      this.refreshFontOptions();
   }

   @Override
   public void onDisable() {
      this.visibleModules.clear();
   }

   @Override
   public void updateEventSubscriptions() {
      this.toggleEventSubscription((byte)11);
      this.toggleEventSubscription((byte)32, 1);
   }

   @Override
   public void onGuiScale() {
      ClientManagers.moduleManager.sortModules();
   }

   @Override
   public void onRender(float f, ScaledResolution sr) {
      if (!mc.gameSettings.showDebugInfo) {
         this.visibleModules.clear();
         this.animationsEnabled = !this.toggleAnimation2.getSelectedValue().equals("None");
         boolean flag = this.side.getSelectedValue().equals("Left");
         if ((double)this.lastFontSize != this.fontSize.getValue()) {
            this.customFont.setFontSize((int)this.fontSize.getValue());
            this.recalculateModuleDimensions();
         }

         this.lastFontSize = (int)this.fontSize.getValue();
         EasingType easingType = AnimationUtil.parseEasingType(this.toggleAnimation2.getSelectedValue());

         for (Module module : (Iterable<Module>)(ClientManagers.moduleManager.getSortedModules())) {
            if (module.isShownInArrayList()) {
               if (this.needsAnimationReset && module.isToggled()) {
                  module.toggleAnimation.start((int)this.animationTime.getValue(), easingType, module.isToggled() ? 1 : 0, false);
               }

               if (!this.animationsEnabled ? module.isToggled() : module.toggleAnimation.getLinearProgress() < 1.0 || module.isToggled()) {
                  this.visibleModules.add(module);
               }
            }
         }

         int n = this.line.getValue() ? Math.max(0, (int)this.lineWidth.getValue()) : 0;
         int value2 = (int)this.verticalSpacing.getValue();
         int n2 = (int)Math.max(0.0, this.lineGap.getValue());
         this.needsAnimationReset = false;
         BlurShadowManager.enableOneShotPass(this.blurShadowSettings.isBlurActive(), this.blurShadowSettings.isShadowActive());
         boolean shadowBehind = BlurShadowManager.isShadowEnabled() && BlurShadowManager.isShadersCompatible();
         BlurShadowManager.submitRenderTask(
            false,
            shaderRenderPass -> {
               GL11.glPushMatrix();
               boolean flag2 = this.font.getSelectedValue().equals("Minecraft");
               GL11.glScaled((double)(1.0F / (float)sr.getScaleFactor()), (double)(1.0F / (float)sr.getScaleFactor()), 1.0);
               GL11.glTranslated(
                  (double)((int)(this.xPos.getValue() / 100.0 * (double)mc.displayWidth)),
                  (double)((int)(this.yPos.getValue() / 100.0 * (double)mc.displayHeight)),
                  0.0
               );
               if (flag2) {
                  GL11.glScaled(this.scale.getValue(), this.scale.getValue(), 1.0);
               }

               float f2 = (float)((int)((float)((double)(GuiIngameHook.hudTopOffsetY != 0.0F ? 1 : 0) + (double)GuiIngameHook.hudTopOffsetY * (1.0 / this.scale.getValue()))));
               int n3 = 0;
               boolean flag3 = !this.suffix.getSelectedValue().equals("None");
               int n4 = (flag2 ? this.fontRenderer.FONT_HEIGHT : Math.round(this.customFont.getFontHeight())) + value2 * 2;
               GlStateManager.enableBlend();
               GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
               if (this.backgound.getValue()) {
                  this.glStateSaver.setTexture2D(false);
                  int backgroundColorInt = this.backgroundColor.getColorInt(n3);
                  int passColor = backgroundColorInt;
                  if (shaderRenderPass == ShaderRenderPass.SHADOW) {
                     passColor = this.blurShadowSettings.resolveShadowColor(backgroundColorInt) | 0xFF000000;
                     RenderUtil.setGlColorWithAlpha(passColor, 1.0F);
                  } else {
                     RenderUtil.setGlColor(backgroundColorInt);
                  }

                  float radius = (float)this.roundFactor.getValue();
                  boolean rounded = radius >= 0.5F;
                  int rectCount = 0;
                  if (!rounded) {
                     GL11.glBegin(7);
                  }

                  for (Module module2 : (Iterable<Module>)(this.visibleModules)) {
                     int n5 = 0;
                     if (!flag) {
                        n5 = (int)((double)n5 - module2.getFullDisplayWidth());
                     }

                     if (this.animationsEnabled) {
                        if (flag) {
                           module2.toggleAnimation.setBounds((float)((double)n5 - module2.getFullDisplayWidth()), f2 - (float)n4, (float)n5, f2);
                        } else {
                           module2.toggleAnimation.setBounds((float)((double)n5 + module2.getFullDisplayWidth()), f2 - (float)n4, (float)n5, f2);
                        }

                        n5 = (int)module2.toggleAnimation.updateX();
                     }

                     int n6 = flag ? n : -n;
                     float x1 = (float)(n5 - 3 + n6);
                     float y1 = f2 - (float)value2;
                     float x2 = (float)(n5 + (int)module2.getFullDisplayWidth() + 3 + n6);
                     float y2 = f2 + (float)n4 - (float)value2;
                     if (rounded) {
                        if (x2 > x1 && y2 > y1) {
                           if (this.backgroundRects.length < (rectCount + 1) * 4) {
                              this.backgroundRects = Arrays.copyOf(this.backgroundRects, this.backgroundRects.length * 2);
                           }

                           int offset = rectCount++ * 4;
                           this.backgroundRects[offset] = x1;
                           this.backgroundRects[offset + 1] = y1;
                           this.backgroundRects[offset + 2] = x2;
                           this.backgroundRects[offset + 3] = y2;
                        }
                     } else {
                        RenderUtil.emitQuadVertices2D((double)x1, (double)y1, (double)x2, (double)y2);
                     }

                     if (this.animationsEnabled) {
                        f2 = module2.toggleAnimation.updateY();
                     }

                     f2 += (float)n4;
                  }

                  if (rounded) {
                     float unitsPerPixel = flag2 ? (float)(1.0 / this.scale.getValue()) : 1.0F;
                     this.drawRoundedBackground(
                        rectCount,
                        radius,
                        passColor,
                        unitsPerPixel,
                        n > 0,
                        flag,
                        shaderRenderPass == ShaderRenderPass.NONE && !shadowBehind
                     );
                  } else {
                     GL11.glEnd();
                  }

                  this.glStateSaver.restoreTexture2D();
               }

               if (shaderRenderPass == ShaderRenderPass.NONE || shaderRenderPass == ShaderRenderPass.SHADOW && !this.backgound.getValue()) {
                  f2 = (float)((int)((float)((double)(GuiIngameHook.hudTopOffsetY != 0.0F ? 1 : 0) + (double)GuiIngameHook.hudTopOffsetY * (1.0 / this.scale.getValue()))));

                  for (Module module3 : (Iterable<Module>)(this.visibleModules)) {
                     int colorInt2 = this.customColor.getColorInt(n3);
                     int n7 = 0;
                     if (!flag) {
                        n7 = (int)((double)n7 - module3.getFullDisplayWidth());
                     }

                     if (this.animationsEnabled) {
                        if (flag) {
                           module3.toggleAnimation.setBounds((float)((double)n7 - module3.getFullDisplayWidth()), f2 - (float)n4, (float)n7, f2);
                        } else {
                           module3.toggleAnimation.setBounds((float)((double)n7 + module3.getFullDisplayWidth()), f2 - (float)n4, (float)n7, f2);
                        }

                        n7 = (int)module3.toggleAnimation.updateX();
                        if (module3.toggleAnimation.getEasedProgress() == 1.0) {
                           f2 = module3.toggleAnimation.updateY();
                        }
                     }

                     if (this.randomColor.getValue()) {
                        colorInt2 = module3.getColor().getRGB();
                     }

                     if (this.line.getValue()) {
                        GlStateManager.resetColor();
                        int n8 = colorInt2;
                        if (this.customLineColor.getValue()) {
                           n8 = this.lineColor.getColorInt(n3);
                        }

                        n8 = this.blurShadowSettings.resolvePassColor(shaderRenderPass, n8, n3);
                        if (flag) {
                           RenderUtil.drawRect3(
                              n7 - 3,
                              (int)f2 - value2 + n2,
                              n7 + n - 3,
                              (int)f2 + (int)module3.getDisplayHeight() + value2 - n2,
                              n8
                           );
                        } else {
                           RenderUtil.drawRect3(
                              n7 + (int)module3.getFullDisplayWidth() + 3,
                              (int)f2 - value2 + n2,
                              n7 + (int)module3.getFullDisplayWidth() - n + 3,
                              (int)f2 + (int)module3.getDisplayHeight() + value2 - n2,
                              n8
                           );
                        }
                     }

                     int n9 = flag ? n : -n;
                     n7 += n9;
                     GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
                     if (flag2) {
                        if (flag3) {
                           this.fontRenderer
                              .drawStringFiltered(
                                 this.bold.getValue() ? "§l" + module3.getDisplayName() : module3.getDisplayName(),
                                 (float)n7,
                                 f2 + 1.0F,
                                 this.blurShadowSettings.resolvePassColor(shaderRenderPass, colorInt2, n3),
                                 this.fontShadow.getValue(),
                                 false,
                                 true
                              );
                           String formattedSuffix2 = module3.getFormattedSuffix();
                           if (!formattedSuffix2.isEmpty()) {
                              this.fontRenderer.drawStringFiltered(this.bold.getValue() ? "§l" + formattedSuffix2 : formattedSuffix2, (float)((double)n7 + module3.getNameWidth()), f2 + 1.0F, this.blurShadowSettings.resolvePassColor(shaderRenderPass, this.suffixColor.getColorInt(n3), n3), this.fontShadow.getValue(), false, true);
                           }
                        } else {
                           this.fontRenderer
                              .drawStringFiltered(
                                 this.bold.getValue() ? "§l" + module3.getFullDisplayName() : module3.getFullDisplayName(),
                                 (float)n7,
                                 f2 + 1.0F,
                                 this.blurShadowSettings.resolvePassColor(shaderRenderPass, colorInt2, n3),
                                 this.fontShadow.getValue(),
                                 false,
                                 true
                              );
                        }
                     } else if (flag3) {
                        DynamicFontUtil customFont3 = this.customFont;
                        String displayName2 = module3.getDisplayName();
                        double d = (double)n7;
                        double d2 = (double)((int)f2);
                        int n10 = this.blurShadowSettings.resolvePassColor(shaderRenderPass, colorInt2, n3);
                        customFont3.drawString(displayName2, d, d2, n10, this.fontShadow.getValue());
                        String formattedSuffix3 = module3.getFormattedSuffix();
                        if (!formattedSuffix3.isEmpty()) {
                           customFont3 = this.customFont;
                           d = (double)n7 + module3.getNameWidth();
                           d2 = (double)((int)f2);
                           n10 = this.blurShadowSettings.resolvePassColor(shaderRenderPass, this.suffixColor.getColorInt(n3), n3);
                           customFont3.drawString(formattedSuffix3, d, d2, n10, this.fontShadow.getValue());
                        }
                     } else {
                        this.customFont.drawString(module3.getFullDisplayName(), (double)n7, (double)((int)f2), this.blurShadowSettings.resolvePassColor(shaderRenderPass, colorInt2, n3), this.fontShadow.getValue());
                     }

                     n3++;
                     if (this.animationsEnabled) {
                        f2 = module3.toggleAnimation.updateY();
                     }

                     f2 += (float)n4;
                  }
               }

               GuiIngameHook.arrayListBottomY = f2 + (float)((int)(this.yPos.getValue() / 100.0 * (double)mc.displayHeight));
               GL11.glPopMatrix();
            }
         );
      }

      RenderUtil.resetGlColorState();
   }

   public void recalculateModuleDimensions() {

      for (Module module : (Iterable<Module>)(ClientManagers.moduleManager.getSortedModules())) {
         module.updateDisplayName();
      }

      ClientManagers.moduleManager.sortModules();
   }

   public void updateSelectedFont() {
      switch (this.font.getSelectedValue()) {
         case "Verdana":
            this.customFont = FontManager.verdanaArrayList;
            break;
         case "Roboto":
            this.customFont = FontManager.robotoArrayList;
            break;
         case "Arial":
            this.customFont = FontManager.arialArrayList;
            break;
         case "Comfortaa":
            this.customFont = FontManager.comfortaaArrayList;
            break;
         case "Esp":
            this.customFont = FontManager.espArrayList;
            break;
         case "GoldBil":
            this.customFont = FontManager.goldBillArrayList;
            break;
         case "Jello":
            this.customFont = FontManager.jelloArrayList;
            break;
         case "ProductSans":
            this.customFont = FontManager.productSansArrayList;
            break;
         case "MuseoSans":
            this.customFont = FontManager.museoSansArrayList;
            break;
         case "Borel":
            this.customFont = FontManager.borelArrayList;
            break;
         case "Rubik":
            this.customFont = FontManager.rubikArrayList;
            break;
         case "RubikBold":
            this.customFont = FontManager.rubikBoldArrayList;
            break;
         case "Tahoma":
            this.customFont = FontManager.tahomaArrayList;
            break;
         case "TahomaBold":
            this.customFont = FontManager.tahomaBoldArrayList;
            break;
         default:
            DynamicFontUtil customDynamicFont = FontManager.getCustomDynamicFont(this.font.getSelectedValue());
            if (customDynamicFont != null) {
               this.customFont = customDynamicFont;
            }
      }

      ClientManagers.moduleManager.sortModules();
      this.customFont.setFontSize((int)this.fontSize.getValue());
      this.recalculateModuleDimensions();
   }

   public DynamicFontUtil getCustomFont() {
      return this.customFont;
   }

   private void refreshFontOptions() {
      HashSet set = new HashSet<>(Arrays.asList(this.font.getOptions()));
      set.addAll(new java.util.ArrayList(FontManager.customDynamicFonts.keySet()));
      java.util.ArrayList list2 = new java.util.ArrayList(set);
      Collections.sort(list2);
      this.font.setOptions((String[])list2.toArray(new String[0]));
   }

   private boolean isAnimationTimeVisible() {
      return !this.toggleAnimation2.getSelectedValue().equals("None");
   }

   private boolean isFontSizeVisible() {
      return !this.font.getSelectedValue().equals("Minecraft");
   }

   private boolean isMinecraftScaleVisible() {
      return this.font.getSelectedValue().equals("Minecraft");
   }

   private static void openCustomFontsFolder() {
      ClientFileUtil.openFolder(FontManager.CLIENT_DATA_DIR + File.separator + "fonts");
   }

   private boolean isLineColorVisible() {
      return this.line.getValue() && this.customLineColor.getValue();
   }

   private boolean isCustomColorVisible() {
      return !this.randomColor.getValue();
   }

   private boolean isSuffixColorVisible() {
      return !this.suffix.getSelectedValue().equals("None");
   }

   private boolean isSuffixCasingVisible() {
      return !this.suffix.getSelectedValue().equals("None");
   }

   private boolean isCustomSuffixVisible() {
      return this.suffix.getSelectedValue().equals("Custom");
   }

   static {
      for (int segments = 1; segments <= MAX_ARC_SEGMENTS; segments++) {
         ARC_COS[segments] = new float[segments + 1];
         ARC_SIN[segments] = new float[segments + 1];

         for (int k = 0; k <= segments; k++) {
            double angle = Math.PI / 2.0 * (double)k / (double)segments;
            ARC_COS[segments][k] = (float)Math.cos(angle);
            ARC_SIN[segments][k] = (float)Math.sin(angle);
         }
      }
   }

   private void drawRoundedBackground(
      int count, float radius, int color, float unitsPerPixel, boolean lineShown, boolean leftSide, boolean antialias
   ) {
      if (count == 0) {
         return;
      }

      float red = (float)(color >> 16 & 0xFF) / 255.0F;
      float green = (float)(color >> 8 & 0xFF) / 255.0F;
      float blue = (float)(color & 0xFF) / 255.0F;
      float alpha = (float)(color >>> 24) / 255.0F;
      float[] rects = this.backgroundRects;
      Tessellator tessellator = Tessellator.getInstance();
      WorldRenderer buffer = tessellator.getWorldRenderer();
      buffer.begin(4, DefaultVertexFormats.POSITION_COLOR);

      for (int i = 0; i < count; i++) {
         int offset = i * 4;
         float x1 = rects[offset];
         float y1 = rects[offset + 1];
         float x2 = rects[offset + 2];
         float y2 = rects[offset + 3];
         boolean above = i > 0 && Math.abs(rects[offset - 1] - y1) < 0.5F;
         boolean below = i + 1 < count && Math.abs(rects[offset + 5] - y2) < 0.5F;
         float max = Math.min(radius, Math.min(x2 - x1, y2 - y1) / 2.0F);
         float topLeft = cornerRadius(above ? rects[offset - 4] - x1 : max, max);
         float topRight = cornerRadius(above ? x2 - rects[offset - 2] : max, max);
         float bottomLeft = cornerRadius(below ? rects[offset + 4] - x1 : max, max);
         float bottomRight = cornerRadius(below ? x2 - rects[offset + 6] : max, max);
         if (lineShown) {
            if (leftSide) {
               topLeft = 0.0F;
               bottomLeft = 0.0F;
            } else {
               topRight = 0.0F;
               bottomRight = 0.0F;
            }
         }

         this.emitRoundedRect(buffer, x1, y1, x2, y2, topLeft, topRight, bottomRight, bottomLeft, unitsPerPixel, antialias, red, green, blue, alpha);
      }

      this.glStateSaver.setAlpha(false);
      this.glStateSaver.setCull(false);
      GlStateManager.shadeModel(7425);
      tessellator.draw();
      GlStateManager.shadeModel(7424);
      this.glStateSaver.restoreCull();
      this.glStateSaver.restoreAlpha();
      GlStateManager.resetColor();
   }

   private static float cornerRadius(float protrusion, float max) {
      return protrusion < 0.5F ? 0.0F : Math.min(protrusion, max);
   }

   private void emitRoundedRect(
      WorldRenderer buffer,
      float x1,
      float y1,
      float x2,
      float y2,
      float topLeft,
      float topRight,
      float bottomRight,
      float bottomLeft,
      float feather,
      boolean antialias,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      float[] outline = this.backgroundOutline;
      float inset = antialias ? feather * 0.5F : 0.0F;
      int length = appendCorner(outline, 0, x1 + topLeft, y1 + topLeft, topLeft, 0, x1, y1, feather, inset);
      length = appendCorner(outline, length, x2 - topRight, y1 + topRight, topRight, 1, x2, y1, feather, inset);
      length = appendCorner(outline, length, x2 - bottomRight, y2 - bottomRight, bottomRight, 2, x2, y2, feather, inset);
      length = appendCorner(outline, length, x1 + bottomLeft, y2 - bottomLeft, bottomLeft, 3, x1, y2, feather, inset);
      double centerX = (double)((x1 + x2) * 0.5F);
      double centerY = (double)((y1 + y2) * 0.5F);
      int points = length / 2;

      for (int i = 0; i < points; i++) {
         int next = (i + 1) % points * 2;
         buffer.pos(centerX, centerY, 0.0).color(red, green, blue, alpha).endVertex();
         buffer.pos((double)outline[i * 2], (double)outline[i * 2 + 1], 0.0).color(red, green, blue, alpha).endVertex();
         buffer.pos((double)outline[next], (double)outline[next + 1], 0.0).color(red, green, blue, alpha).endVertex();
      }

      if (antialias) {
         emitCornerFeather(buffer, x1 + topLeft, y1 + topLeft, topLeft, 0, feather, red, green, blue, alpha);
         emitCornerFeather(buffer, x2 - topRight, y1 + topRight, topRight, 1, feather, red, green, blue, alpha);
         emitCornerFeather(buffer, x2 - bottomRight, y2 - bottomRight, bottomRight, 2, feather, red, green, blue, alpha);
         emitCornerFeather(buffer, x1 + bottomLeft, y2 - bottomLeft, bottomLeft, 3, feather, red, green, blue, alpha);
      }
   }

   private static int arcSegments(float radius, float unitsPerPixel) {
      return Math.max(2, Math.min(MAX_ARC_SEGMENTS, (int)Math.ceil((double)(radius / unitsPerPixel / 1.5F))));
   }

   private static float arcX(int corner, float cos, float sin) {
      return corner == 0 ? -cos : (corner == 1 ? sin : (corner == 2 ? cos : -sin));
   }

   private static float arcY(int corner, float cos, float sin) {
      return corner == 0 ? -sin : (corner == 1 ? -cos : (corner == 2 ? sin : cos));
   }

   private static int appendCorner(
      float[] outline,
      int length,
      float centerX,
      float centerY,
      float radius,
      int corner,
      float x,
      float y,
      float unitsPerPixel,
      float inset
   ) {
      if (radius <= 0.0F) {
         outline[length] = x;
         outline[length + 1] = y;
         return length + 2;
      }

      int segments = arcSegments(radius, unitsPerPixel);
      float[] cos = ARC_COS[segments];
      float[] sin = ARC_SIN[segments];
      float inner = Math.max(0.0F, radius - inset);
      if (inset > 0.0F) {
         outline[length++] = centerX + arcX(corner, cos[0], sin[0]) * radius;
         outline[length++] = centerY + arcY(corner, cos[0], sin[0]) * radius;
      }

      for (int k = 0; k <= segments; k++) {
         outline[length++] = centerX + arcX(corner, cos[k], sin[k]) * inner;
         outline[length++] = centerY + arcY(corner, cos[k], sin[k]) * inner;
      }

      if (inset > 0.0F) {
         outline[length++] = centerX + arcX(corner, cos[segments], sin[segments]) * radius;
         outline[length++] = centerY + arcY(corner, cos[segments], sin[segments]) * radius;
      }

      return length;
   }

   private static void emitCornerFeather(
      WorldRenderer buffer,
      float centerX,
      float centerY,
      float radius,
      int corner,
      float feather,
      float red,
      float green,
      float blue,
      float alpha
   ) {
      if (radius <= 0.0F) {
         return;
      }

      int segments = arcSegments(radius, feather);
      float[] cos = ARC_COS[segments];
      float[] sin = ARC_SIN[segments];
      float half = feather * 0.5F;
      float innerRadius = Math.max(0.0F, radius - half);
      float outer = radius + half;

      for (int k = 0; k < segments; k++) {
         float dx0 = arcX(corner, cos[k], sin[k]);
         float dy0 = arcY(corner, cos[k], sin[k]);
         float dx1 = arcX(corner, cos[k + 1], sin[k + 1]);
         float dy1 = arcY(corner, cos[k + 1], sin[k + 1]);
         double innerX0 = (double)(centerX + dx0 * innerRadius);
         double innerY0 = (double)(centerY + dy0 * innerRadius);
         double innerX1 = (double)(centerX + dx1 * innerRadius);
         double innerY1 = (double)(centerY + dy1 * innerRadius);
         double outerX0 = (double)(centerX + dx0 * outer);
         double outerY0 = (double)(centerY + dy0 * outer);
         double outerX1 = (double)(centerX + dx1 * outer);
         double outerY1 = (double)(centerY + dy1 * outer);
         buffer.pos(innerX0, innerY0, 0.0).color(red, green, blue, alpha).endVertex();
         buffer.pos(outerX0, outerY0, 0.0).color(red, green, blue, 0.0F).endVertex();
         buffer.pos(outerX1, outerY1, 0.0).color(red, green, blue, 0.0F).endVertex();
         buffer.pos(innerX0, innerY0, 0.0).color(red, green, blue, alpha).endVertex();
         buffer.pos(outerX1, outerY1, 0.0).color(red, green, blue, 0.0F).endVertex();
         buffer.pos(innerX1, innerY1, 0.0).color(red, green, blue, alpha).endVertex();
      }
   }


}
