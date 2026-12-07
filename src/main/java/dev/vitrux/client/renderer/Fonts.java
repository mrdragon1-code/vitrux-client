/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.renderer;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.vitrux.CustomFontChangedEvent;
import dev.vitrux.client.gui.WidgetScreen;
import dev.vitrux.client.renderer.text.BuiltinFontFace;
import dev.vitrux.client.renderer.text.CustomTextRenderer;
import dev.vitrux.client.renderer.text.FontFace;
import dev.vitrux.client.renderer.text.FontFamily;
import dev.vitrux.client.renderer.text.FontInfo;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.utils.PreInit;
import dev.vitrux.client.utils.render.FontUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.vitrux.client.VitruxClient.mc;

public class Fonts {
    public static final String[] BUILTIN_FONTS = {"JetBrains Mono", "Comfortaa", "Rajdhani Medium", "Nunito"};
    public static String DEFAULT_FONT_FAMILY;
    public static FontFace DEFAULT_FONT;

    public static final List<FontFamily> FONT_FAMILIES = new ArrayList<>();
    public static CustomTextRenderer RENDERER;
    /** Faces the styles of the GUI bring with them, made when first asked for. A face that cannot be read maps to null. */
    private static final Map<String, CustomTextRenderer> STYLE_RENDERERS = new HashMap<>();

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

        VitruxClient.LOG.info("Found {} font families.", FONT_FAMILIES.size());

        // Vitrux's own face is Nunito; Comfortaa is the fallback if it cannot be read.
        FontInfo defaultInfo = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[3]);
        if (defaultInfo == null) defaultInfo = FontUtils.getBuiltinFontInfo(BUILTIN_FONTS[1]);

        DEFAULT_FONT_FAMILY = defaultInfo.family();
        DEFAULT_FONT = getFamily(DEFAULT_FONT_FAMILY).get(FontInfo.Type.Regular);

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
            VitruxClient.EVENT_BUS.post(CustomFontChangedEvent.get());
        } catch (Exception e) {
            if (fontFace.equals(DEFAULT_FONT)) {
                throw new RuntimeException("Failed to load default font: " + fontFace, e);
            }

            VitruxClient.LOG.error("Failed to load font: {}", fontFace, e);
            load(Fonts.DEFAULT_FONT);
        }

        if (mc.gui.screen() instanceof WidgetScreen widgetScreen && Config.get().customFont.get()) {
            widgetScreen.invalidate();
        }
    }

    /** True while the player keeps the default font; a font of their own is used everywhere. */
    public static boolean usingDefault() {
        // Compared by name: a reload makes new face objects, while the renderer and the setting may keep the old one
        return RENDERER != null && RENDERER.fontFace.info.equals(DEFAULT_FONT.info);
    }

    /** The renderer of a face that ships with the client, or null if it cannot be read. Call on the render thread. */
    public static CustomTextRenderer builtinRenderer(String name) {
        if (!STYLE_RENDERERS.containsKey(name)) STYLE_RENDERERS.put(name, createBuiltin(name));
        return STYLE_RENDERERS.get(name);
    }

    private static CustomTextRenderer createBuiltin(String name) {
        FontInfo info = FontUtils.getBuiltinFontInfo(name);
        if (info == null) return null;

        try {
            return new CustomTextRenderer(new BuiltinFontFace(info, name));
        } catch (Exception e) {
            VitruxClient.LOG.error("Failed to load the font {}", name, e);
            return null;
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
