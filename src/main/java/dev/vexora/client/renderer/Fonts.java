/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.renderer;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.vexora.CustomFontChangedEvent;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.renderer.text.BuiltinFontFace;
import dev.vexora.client.renderer.text.CustomTextRenderer;
import dev.vexora.client.renderer.text.FontFace;
import dev.vexora.client.renderer.text.FontFamily;
import dev.vexora.client.renderer.text.FontInfo;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.utils.PreInit;
import dev.vexora.client.utils.render.FontUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static dev.vexora.client.VexoraClient.mc;

public class Fonts {
    public static final String[] BUILTIN_FONTS = {"JetBrains Mono", "Comfortaa", "Rajdhani Medium", "Nunito"};
    /** The face of window titles. It goes with the default font and cannot be picked on its own. */
    private static final String TITLE_FONT = "Fredoka";

    public static String DEFAULT_FONT_FAMILY;
    public static FontFace DEFAULT_FONT;

    public static final List<FontFamily> FONT_FAMILIES = new ArrayList<>();
    public static CustomTextRenderer RENDERER;
    private static CustomTextRenderer titleRenderer;

    private Fonts() {
    }

    @PreInit
    public static void refresh() {
        FONT_FAMILIES.clear();

        for (String builtinFont : BUILTIN_FONTS) {
            FontUtils.loadBuiltin(FONT_FAMILIES, builtinFont);
        }

        for (String fontPath : FontUtils.getSearchPaths()) {
            FontUtils.loadSystem(FONT_FAMILIES, new File(fontPath));
        }

        FONT_FAMILIES.sort(Comparator.comparing(FontFamily::getName));

        VexoraClient.LOG.info("Found {} font families.", FONT_FAMILIES.size());

        // Vexora's own face is Nunito; Comfortaa is the fallback if it cannot be read.
        FontInfo defaultInfo = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[3]);
        if (defaultInfo == null) defaultInfo = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[1]);

        DEFAULT_FONT_FAMILY = defaultInfo.family();
        DEFAULT_FONT = getFamily(DEFAULT_FONT_FAMILY).get(FontInfo.Type.Regular);

        loadTitleFont();

        Config config = Config.get();
        load(config != null ? config.font.get() : DEFAULT_FONT);
    }

    public static void load(FontFace fontFace) {
        if (RENDERER != null) {
            if (RENDERER.fontFace.equals(fontFace)) return;
            else RENDERER.destroy();
        }

        try {
            RENDERER = new CustomTextRenderer(fontFace);
            VexoraClient.EVENT_BUS.post(CustomFontChangedEvent.get());
        } catch (Exception e) {
            if (fontFace.equals(DEFAULT_FONT)) {
                throw new RuntimeException("Failed to load default font: " + fontFace, e);
            }

            VexoraClient.LOG.error("Failed to load font: {}", fontFace, e);
            load(Fonts.DEFAULT_FONT);
        }

        if (mc.gui.screen() instanceof WidgetScreen widgetScreen && Config.get().customFont.get()) {
            widgetScreen.invalidate();
        }
    }

    /** The renderer of titles, or null when the player picked a font of their own, which titles then use too. */
    public static CustomTextRenderer titleRenderer() {
        // Compared by name: a reload makes new face objects, while the renderer and the setting may keep the old one
        return RENDERER != null && RENDERER.fontFace.info.equals(DEFAULT_FONT.info) ? titleRenderer : null;
    }

    private static void loadTitleFont() {
        if (titleRenderer != null) return;

        FontInfo info = FontUtils.getBuiltinFontInfo(TITLE_FONT);
        if (info == null) return;

        try {
            titleRenderer = new CustomTextRenderer(new BuiltinFontFace(info, TITLE_FONT));
        } catch (Exception e) {
            VexoraClient.LOG.error("Failed to load the title font", e);
        }
    }

    public static FontFamily getFamily(String name) {
        for (FontFamily fontFamily : Fonts.FONT_FAMILIES) {
            if (fontFamily.getName().equalsIgnoreCase(name)) {
                return fontFamily;
            }
        }

        return null;
    }
}
