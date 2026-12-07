/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora;

import dev.vexora.client.gui.utils.Animation;
import dev.vexora.client.gui.DefaultSettingsWidgetFactory;
import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.VexoraSkin;
import dev.vexora.client.gui.VexoraStyle;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.gui.renderer.packer.GuiTexture;
import dev.vexora.client.gui.themes.vexora.widgets.*;
import dev.vexora.client.gui.themes.vexora.widgets.input.WVexoraDropdown;
import dev.vexora.client.gui.themes.vexora.widgets.input.WVexoraSlider;
import dev.vexora.client.gui.themes.vexora.widgets.input.WVexoraTextBox;
import dev.vexora.client.gui.themes.vexora.widgets.pressable.*;
import dev.vexora.client.gui.utils.AlignmentX;
import dev.vexora.client.gui.utils.CharFilter;
import dev.vexora.client.gui.widgets.*;
import dev.vexora.client.gui.widgets.containers.WSection;
import dev.vexora.client.gui.widgets.containers.WView;
import dev.vexora.client.gui.widgets.containers.WWindow;
import dev.vexora.client.gui.widgets.input.WDropdown;
import dev.vexora.client.gui.widgets.input.WSlider;
import dev.vexora.client.gui.widgets.input.WTextBox;
import dev.vexora.client.gui.widgets.pressable.*;
import dev.vexora.client.renderer.Fonts;
import dev.vexora.client.renderer.text.TextRenderer;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.accounts.Account;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.utils.render.color.Color;
import dev.vexora.client.utils.render.color.SettingColor;
import org.apache.commons.lang3.SystemUtils;

import java.util.Arrays;
import java.util.function.Function;

import static dev.vexora.client.VexoraClient.mc;

public class VexoraGuiTheme extends GuiTheme {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgColors = settings.createGroup("Colors");
    private final SettingGroup sgTextColors = settings.createGroup("Text");
    private final SettingGroup sgBackgroundColors = settings.createGroup("Background");
    private final SettingGroup sgOutline = settings.createGroup("Outline");
    private final SettingGroup sgSeparator = settings.createGroup("Separator");
    private final SettingGroup sgScrollbar = settings.createGroup("Scrollbar");
    private final SettingGroup sgSlider = settings.createGroup("Slider");
    private final SettingGroup sgStarscript = settings.createGroup("Starscript");

    // General

    /** The style whose colours were last put on the settings: only those are replaced when the style changes. */
    private final Setting<VexoraStyle> appliedStyle = sgGeneral.add(new EnumSetting.Builder<VexoraStyle>()
        .name("applied-style")
        .description("Style the colors were last taken from.")
        .defaultValue(VexoraStyle.Sakura)
        .visible(() -> false)
        .build()
    );

    /** Set once the stock colours of earlier builds have been replaced: from then on those are the player's choice. */
    private final Setting<Boolean> migratedColors = sgGeneral.add(new BoolSetting.Builder()
        .name("migrated-colors")
        .description("The colors of earlier builds have been replaced.")
        .defaultValue(false)
        .visible(() -> false)
        .build()
    );

    public final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the GUI.")
        .defaultValue(1)
        .min(0.1)
        .sliderRange(0.1, 4)
        .onSliderRelease()
        .onChanged(_ -> {
            if (mc.gui.screen() instanceof WidgetScreen widgetScreen) widgetScreen.invalidate();
        })
        .build()
    );

    public final Setting<Integer> corners = sgGeneral.add(new IntSetting.Builder()
        .name("corner-radius")
        .description("How round the corners of the GUI are. 0 makes everything square.")
        .defaultValue(12)
        .range(0, 16)
        .sliderRange(0, 16)
        .onChanged(_ -> {
            if (mc.gui.screen() instanceof WidgetScreen widgetScreen) widgetScreen.invalidate();
        })
        .build()
    );

    public final Setting<Boolean> animations = sgGeneral.add(new BoolSetting.Builder()
        .name("animations")
        .description("Windows, switches and buttons move and fade. Switched off, everything changes at once.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Double> animationSpeed = sgGeneral.add(new DoubleSetting.Builder()
        .name("animation-speed")
        .description("How fast the animations of the GUI run.")
        .defaultValue(1)
        .range(0.25, 3)
        .sliderRange(0.25, 3)
        .visible(animations::get)
        .build()
    );

    public final Setting<AlignmentX> moduleAlignment = sgGeneral.add(new EnumSetting.Builder<AlignmentX>()
        .name("module-alignment")
        .description("How module titles are aligned.")
        .defaultValue(AlignmentX.Left)
        .build()
    );

    public final Setting<Boolean> categoryIcons = sgGeneral.add(new BoolSetting.Builder()
        .name("category-icons")
        .description("Adds item icons to module categories.")
        .defaultValue(false)
        .build()
    );

    public final Setting<Boolean> modulesHelpText = sgGeneral.add(new BoolSetting.Builder()
        .name("modules-help-text")
        .description("Toggle help text in the modules screen.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> hideHUD = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-HUD")
        .description("Hide HUD when in GUI.")
        .defaultValue(false)
        .build()
    );

    // Colors

    public final Setting<SettingColor> accentColor = color("accent", "Main color of the GUI.", new SettingColor(VexoraStyle.Sakura.accent));
    public final Setting<SettingColor> headerColor = color("header", "Color of window headers.", new SettingColor(VexoraStyle.Sakura.header));
    public final Setting<SettingColor> checkboxColor = color("checkbox", "Color of checkbox.", new SettingColor(VexoraStyle.Sakura.accent));
    public final Setting<SettingColor> plusColor = color("plus", "Color of plus button.", new SettingColor(120, 200, 140));
    public final Setting<SettingColor> minusColor = color("minus", "Color of minus button.", new SettingColor(220, 100, 100));
    public final Setting<SettingColor> favoriteColor = color("favorite", "Color of checked favorite button.", new SettingColor(250, 215, 0));

    // Text

    public final Setting<SettingColor> textColor = color(sgTextColors, "text", "Color of text.", new SettingColor(VexoraStyle.Sakura.surfaces.text()));
    public final Setting<SettingColor> textSecondaryColor = color(sgTextColors, "text-secondary-text", "Color of secondary text.", new SettingColor(VexoraStyle.Sakura.surfaces.textSecondary()));
    public final Setting<SettingColor> textHighlightColor = color(sgTextColors, "text-highlight", "Color of text highlighting.", new SettingColor(45, 125, 245, 100));
    public final Setting<SettingColor> titleTextColor = color(sgTextColors, "title-text", "Color of title text.", new SettingColor(VexoraStyle.Sakura.surfaces.text()));
    public final Setting<SettingColor> loggedInColor = color(sgTextColors, "logged-in-text", "Color of logged in account name.", new SettingColor(45, 225, 45));
    public final Setting<SettingColor> placeholderColor = color(sgTextColors, "placeholder", "Color of placeholder text.", new SettingColor(VexoraStyle.Sakura.surfaces.placeholder()));

    // Background

    public final ThreeStateColorSetting backgroundColor = new ThreeStateColorSetting(
        sgBackgroundColors,
        "background",
        new SettingColor(VexoraStyle.Sakura.surfaces.background()),
        new SettingColor(VexoraStyle.Sakura.surfaces.backgroundHovered()),
        new SettingColor(VexoraStyle.Sakura.surfaces.backgroundPressed())
    );

    public final Setting<SettingColor> moduleBackground = color(sgBackgroundColors, "module-background", "Color of module background when active.", new SettingColor(VexoraStyle.Sakura.surfaces.module()));

    // Outline

    public final ThreeStateColorSetting outlineColor = new ThreeStateColorSetting(
        sgOutline,
        "outline",
        new SettingColor(VexoraStyle.Sakura.surfaces.outline()),
        new SettingColor(VexoraStyle.Sakura.surfaces.outlineHovered()),
        new SettingColor(VexoraStyle.Sakura.surfaces.outlinePressed())
    );

    // Separator

    public final Setting<SettingColor> separatorText = color(sgSeparator, "separator-text", "Color of separator text", new SettingColor(VexoraStyle.Sakura.surfaces.text()));
    public final Setting<SettingColor> separatorCenter = color(sgSeparator, "separator-center", "Center color of separators.", new SettingColor(VexoraStyle.Sakura.surfaces.separatorCenter()));
    public final Setting<SettingColor> separatorEdges = color(sgSeparator, "separator-edges", "Color of separator edges.", new SettingColor(VexoraStyle.Sakura.surfaces.separatorEdges()));

    // Scrollbar

    public final ThreeStateColorSetting scrollbarColor = new ThreeStateColorSetting(
        sgScrollbar,
        "Scrollbar",
        new SettingColor(VexoraStyle.Sakura.surfaces.scrollbar()),
        new SettingColor(VexoraStyle.Sakura.surfaces.scrollbarHovered()),
        new SettingColor(VexoraStyle.Sakura.surfaces.scrollbarPressed())
    );

    // Slider

    public final ThreeStateColorSetting sliderHandle = new ThreeStateColorSetting(
        sgSlider,
        "slider-handle",
        new SettingColor(VexoraStyle.Sakura.accent),
        new SettingColor(VexoraStyle.Sakura.hovered),
        new SettingColor(VexoraStyle.Sakura.pressed)
    );

    public final Setting<SettingColor> sliderLeft = color(sgSlider, "slider-left", "Color of slider left part.", new SettingColor(VexoraStyle.Sakura.sliderLeft));
    public final Setting<SettingColor> sliderRight = color(sgSlider, "slider-right", "Color of slider right part.", new SettingColor(VexoraStyle.Sakura.surfaces.sliderRight()));

    // Starscript

    private final Setting<SettingColor> starscriptText = color(sgStarscript, "starscript-text", "Color of text in Starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptBraces = color(sgStarscript, "starscript-braces", "Color of braces in Starscript code.", new SettingColor(150, 150, 150));
    private final Setting<SettingColor> starscriptParenthesis = color(sgStarscript, "starscript-parenthesis", "Color of parenthesis in Starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptDots = color(sgStarscript, "starscript-dots", "Color of dots in starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptCommas = color(sgStarscript, "starscript-commas", "Color of commas in starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptOperators = color(sgStarscript, "starscript-operators", "Color of operators in Starscript code.", new SettingColor(169, 183, 198));
    private final Setting<SettingColor> starscriptStrings = color(sgStarscript, "starscript-strings", "Color of strings in Starscript code.", new SettingColor(106, 135, 89));
    private final Setting<SettingColor> starscriptNumbers = color(sgStarscript, "starscript-numbers", "Color of numbers in Starscript code.", new SettingColor(104, 141, 187));
    private final Setting<SettingColor> starscriptKeywords = color(sgStarscript, "starscript-keywords", "Color of keywords in Starscript code.", new SettingColor(204, 120, 50));
    private final Setting<SettingColor> starscriptAccessedObjects = color(sgStarscript, "starscript-accessed-objects", "Color of accessed objects (before a dot) in Starscript code.", new SettingColor(152, 118, 170));

    /** The purple sliders of earlier builds: stock colours too, so a style replaces them. */
    private static final SettingColor OLD_SLIDER_LEFT = new SettingColor(100, 35, 170);
    private static final SettingColor OLD_HANDLE = new SettingColor(130, 0, 255);
    private static final SettingColor OLD_HANDLE_HOVERED = new SettingColor(140, 30, 255);
    private static final SettingColor OLD_HANDLE_PRESSED = new SettingColor(150, 60, 255);
    /** The bright headers of earlier builds. */
    private static final SettingColor[] OLD_HEADERS = {new SettingColor(150, 118, 54), new SettingColor(0, 200, 170), new SettingColor(160, 70, 54)};

    /** The black and white theme keeps its own colours and plain panels, whatever the style. */
    private final boolean mono;

    public VexoraGuiTheme() {
        this("Vexora", false);
    }

    /** @param mono true for the black and white palette; the colour settings stay editable either way */
    public VexoraGuiTheme(String name, boolean mono) {
        super(name);
        this.mono = mono;

        settingsFactory = new DefaultSettingsWidgetFactory(this);
        if (mono) applyMonoPalette();
    }

    private void applyMonoPalette() {
        headerColor.set(new SettingColor(14, 14, 14));
        accentColor.set(new SettingColor(240, 240, 240));
        checkboxColor.set(new SettingColor(240, 240, 240));
        plusColor.set(new SettingColor(215, 215, 215));
        minusColor.set(new SettingColor(130, 130, 130));
        favoriteColor.set(new SettingColor(255, 255, 255));

        textColor.set(new SettingColor(255, 255, 255));
        textSecondaryColor.set(new SettingColor(140, 140, 140));
        textHighlightColor.set(new SettingColor(255, 255, 255, 70));
        titleTextColor.set(new SettingColor(255, 255, 255));
        loggedInColor.set(new SettingColor(225, 225, 225));
        placeholderColor.set(new SettingColor(255, 255, 255, 30));

        backgroundColor.set(new SettingColor(8, 8, 8, 225), new SettingColor(22, 22, 22, 225), new SettingColor(36, 36, 36, 225));
        moduleBackground.set(new SettingColor(58, 58, 58));
        outlineColor.set(new SettingColor(70, 70, 70), new SettingColor(120, 120, 120), new SettingColor(200, 200, 200));

        separatorText.set(new SettingColor(255, 255, 255));
        separatorCenter.set(new SettingColor(255, 255, 255));
        separatorEdges.set(new SettingColor(200, 200, 200, 120));

        scrollbarColor.set(new SettingColor(24, 24, 24, 220), new SettingColor(40, 40, 40, 220), new SettingColor(60, 60, 60, 220));
        sliderHandle.set(new SettingColor(235, 235, 235), new SettingColor(250, 250, 250), new SettingColor(255, 255, 255));
        sliderLeft.set(new SettingColor(215, 215, 215));
        sliderRight.set(new SettingColor(45, 45, 45));
    }

    @Override
    public double animationDelta(double delta) {
        return animations.get() ? delta * animationSpeed.get() * skin().speed : 1000;
    }

    @Override
    public boolean animated() {
        return animations.get();
    }

    @Override
    public VexoraSkin skin() {
        return mono ? VexoraSkin.Plain : VexoraStyle.current().skin;
    }

    @Override
    public double cornerRadius() {
        return corners.get() * skin().radius;
    }

    /** Radius of the corners of windows, in pixels. */
    public double windowRadius() {
        return scale(cornerRadius());
    }

    /** Radius of the corners of buttons, fields and rows, in pixels. */
    public double controlRadius() {
        return scale(cornerRadius() * 2 / 3);
    }

    public boolean usesStyle() {
        return !mono;
    }

    /** Puts the colours of a style on the settings that still hold a stock colour; colours the user picked stay. */
    public void applyStyle(VexoraStyle style) {
        if (mono) return;

        restyle(accentColor, style, s -> s.accent);
        restyle(checkboxColor, style, s -> s.accent);
        restyle(headerColor, style, s -> s.header, earlier(OLD_HEADERS));
        restyle(sliderLeft, style, s -> s.sliderLeft, OLD_SLIDER_LEFT);
        restyle(sliderHandle.normal, style, s -> s.accent, OLD_HANDLE);
        restyle(sliderHandle.hovered, style, s -> s.hovered, OLD_HANDLE_HOVERED);
        restyle(sliderHandle.pressed, style, s -> s.pressed, OLD_HANDLE_PRESSED);

        resurface(backgroundColor.normal, style, VexoraStyle.Surfaces::background);
        resurface(backgroundColor.hovered, style, VexoraStyle.Surfaces::backgroundHovered);
        resurface(backgroundColor.pressed, style, VexoraStyle.Surfaces::backgroundPressed);
        resurface(moduleBackground, style, VexoraStyle.Surfaces::module);
        resurface(outlineColor.normal, style, VexoraStyle.Surfaces::outline);
        resurface(outlineColor.hovered, style, VexoraStyle.Surfaces::outlineHovered);
        resurface(outlineColor.pressed, style, VexoraStyle.Surfaces::outlinePressed);
        resurface(textColor, style, VexoraStyle.Surfaces::text);
        resurface(textSecondaryColor, style, VexoraStyle.Surfaces::textSecondary);
        resurface(titleTextColor, style, VexoraStyle.Surfaces::text);
        resurface(placeholderColor, style, VexoraStyle.Surfaces::placeholder);
        resurface(separatorText, style, VexoraStyle.Surfaces::text);
        resurface(separatorCenter, style, VexoraStyle.Surfaces::separatorCenter);
        resurface(separatorEdges, style, VexoraStyle.Surfaces::separatorEdges);
        resurface(scrollbarColor.normal, style, VexoraStyle.Surfaces::scrollbar);
        resurface(scrollbarColor.hovered, style, VexoraStyle.Surfaces::scrollbarHovered);
        resurface(scrollbarColor.pressed, style, VexoraStyle.Surfaces::scrollbarPressed);
        resurface(sliderRight, style, VexoraStyle.Surfaces::sliderRight);

        appliedStyle.set(style);
        migratedColors.set(true);
    }

    private void restyle(Setting<SettingColor> setting, VexoraStyle style, Function<VexoraStyle, SettingColor> color, SettingColor... older) {
        SettingColor value = setting.get();
        // A colour is stock while it is the default or that of the style applied last; anything else was picked by the player
        boolean stock = value.equals(setting.getDefaultValue()) || value.equals(color.apply(appliedStyle.get())) || Arrays.asList(older).contains(value);
        if (stock) setting.set(new SettingColor(color.apply(style)));
    }

    private void resurface(Setting<SettingColor> setting, VexoraStyle style, Function<VexoraStyle.Surfaces, SettingColor> color) {
        restyle(setting, style, s -> color.apply(s.surfaces), earlier(color.apply(VexoraStyle.Surfaces.NEUTRAL)));
    }

    /** Stock colours of earlier builds, which only a theme saved by one of them under such a style still holds. */
    private SettingColor[] earlier(SettingColor... colors) {
        return !migratedColors.get() && appliedStyle.get() != VexoraStyle.Sakura ? colors : new SettingColor[0];
    }

    private Setting<SettingColor> color(SettingGroup group, String name, String description, SettingColor color) {
        return group.add(new ColorSetting(name + "-color", description, color, null, null, null) {
            @Override
            public void reset() {
                super.reset();
                // The stock color is the one of the default style: put the current style's in its place
                applyStyle(VexoraStyle.current());
            }
        });
    }

    private Setting<SettingColor> color(String name, String description, SettingColor color) {
        return color(sgColors, name, description, color);
    }

    // Widgets

    @Override
    public WWindow window(WWidget icon, String title) {
        return w(new WVexoraWindow(icon, title));
    }

    @Override
    public WLabel label(String text, boolean title, double maxWidth) {
        if (maxWidth == 0 && !text.contains("\n")) return w(new WVexoraLabel(text, title));
        return w(new WVexoraMultiLabel(text, title, maxWidth));
    }

    @Override
    public WHorizontalSeparator horizontalSeparator(String text) {
        return w(new WVexoraHorizontalSeparator(text));
    }

    @Override
    public WVerticalSeparator verticalSeparator() {
        return w(new WVexoraVerticalSeparator());
    }

    @Override
    protected WButton button(String text, GuiTexture texture) {
        return w(new WVexoraButton(text, texture));
    }

    @Override
    protected WConfirmedButton confirmedButton(String text, String confirmText, GuiTexture texture) {
        return w(new WVexoraConfirmedButton(text, confirmText, texture));
    }

    @Override
    public WMinus minus() {
        return w(new WVexoraMinus());
    }

    @Override
    public WConfirmedMinus confirmedMinus() {
        return w(new WVexoraConfirmedMinus());
    }

    @Override
    public WPlus plus() {
        return w(new WVexoraPlus());
    }

    @Override
    public WCheckbox checkbox(boolean checked) {
        return w(new WVexoraCheckbox(checked));
    }

    @Override
    public WSlider slider(double value, double min, double max) {
        return w(new WVexoraSlider(value, min, max));
    }

    @Override
    public WTextBox textBox(String text, String placeholder, CharFilter filter, Class<? extends WTextBox.Renderer> renderer) {
        return w(new WVexoraTextBox(text, placeholder, filter, renderer));
    }

    @Override
    public <T> WDropdown<T> dropdown(T[] values, T value) {
        return w(new WVexoraDropdown<>(values, value));
    }

    @Override
    public WTriangle triangle() {
        return w(new WVexoraTriangle());
    }

    @Override
    public WTooltip tooltip(String text) {
        return w(new WVexoraTooltip(text));
    }

    @Override
    public WView view() {
        return w(new WVexoraView());
    }

    @Override
    public WSection section(String title, boolean expanded, WWidget headerWidget) {
        return w(new WVexoraSection(title, expanded, headerWidget));
    }

    @Override
    public WAccount account(WidgetScreen screen, Account<?> account) {
        return w(new WVexoraAccount(screen, account));
    }

    @Override
    public WWidget module(Module module, String title) {
        return w(new WVexoraModule(module, title));
    }

    @Override
    public WQuad quad(Color color) {
        return w(new WVexoraQuad(color));
    }

    @Override
    public WTopBar topBar() {
        return w(new WVexoraTopBar());
    }

    @Override
    public WFavorite favorite(boolean checked) {
        return w(new WVexoraFavorite(checked));
    }

    // Colors

    @Override
    public Color textColor() {
        return textColor.get();
    }

    @Override
    public Color textSecondaryColor() {
        return textSecondaryColor.get();
    }

    //     Starscript

    @Override
    public Color starscriptTextColor() {
        return starscriptText.get();
    }

    @Override
    public Color starscriptBraceColor() {
        return starscriptBraces.get();
    }

    @Override
    public Color starscriptParenthesisColor() {
        return starscriptParenthesis.get();
    }

    @Override
    public Color starscriptDotColor() {
        return starscriptDots.get();
    }

    @Override
    public Color starscriptCommaColor() {
        return starscriptCommas.get();
    }

    @Override
    public Color starscriptOperatorColor() {
        return starscriptOperators.get();
    }

    @Override
    public Color starscriptStringColor() {
        return starscriptStrings.get();
    }

    @Override
    public Color starscriptNumberColor() {
        return starscriptNumbers.get();
    }

    @Override
    public Color starscriptKeywordColor() {
        return starscriptKeywords.get();
    }

    @Override
    public Color starscriptAccessedObjectColor() {
        return starscriptAccessedObjects.get();
    }

    // Other

    @Override
    public TextRenderer textRenderer() {
        return styled(skin().font, TextRenderer.get());
    }

    @Override
    public TextRenderer titleTextRenderer() {
        return styled(skin().titleFont, textRenderer());
    }

    /** The face of the style, unless the player plays with the game's font or picked one of their own. */
    private TextRenderer styled(String face, TextRenderer other) {
        if (face == null || TextRenderer.get() != Fonts.RENDERER || !Fonts.usingDefault()) return other;

        TextRenderer styled = Fonts.builtinRenderer(face);
        return styled != null ? styled : other;
    }

    @Override
    public double scale(double value) {
        double scaled = value * scale.get();

        if (SystemUtils.IS_OS_MAC) {
            scaled /= (double) mc.getWindow().getWidth() / mc.getWindow().getWidth();
        }

        return scaled;
    }

    @Override
    public boolean categoryIcons() {
        return categoryIcons.get();
    }

    @Override
    public boolean modulesHelpText() {
        return modulesHelpText.get();
    }

    @Override
    public boolean hideHUD() {
        return hideHUD.get();
    }

    public class ThreeStateColorSetting {
        private final Setting<SettingColor> normal, hovered, pressed;

        public ThreeStateColorSetting(SettingGroup group, String name, SettingColor c1, SettingColor c2, SettingColor c3) {
            normal = color(group, name, "Color of " + name + ".", c1);
            hovered = color(group, "hovered-" + name, "Color of " + name + " when hovered.", c2);
            pressed = color(group, "pressed-" + name, "Color of " + name + " when pressed.", c3);
        }

        public void set(SettingColor c1, SettingColor c2, SettingColor c3) {
            normal.set(c1);
            hovered.set(c2);
            pressed.set(c3);
        }

        public SettingColor get() {
            return normal.get();
        }

        public SettingColor get(boolean pressed, boolean hovered, boolean bypassDisableHoverColor) {
            if (pressed) return this.pressed.get();
            return (hovered && (bypassDisableHoverColor || !disableHoverColor)) ? this.hovered.get() : this.normal.get();
        }

        /** The colour part of the way from normal to hovered. */
        public Color blend(boolean pressed, double hover) {
            if (pressed) return this.pressed.get();
            return Animation.mix(normal.get(), hovered.get(), hover);
        }

        public SettingColor get(boolean pressed, boolean hovered) {
            return get(pressed, hovered, false);
        }
    }
}
