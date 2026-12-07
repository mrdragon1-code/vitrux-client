/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui;

import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vexora.client.VexoraClient;
import dev.vexora.client.renderer.Texture;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.utils.render.color.SettingColor;
import net.minecraft.resources.Identifier;

/** The looks of the client. Each one has its own artwork, drawn by {@code tools/MakeTextures.java}, and its own GUI colours. */
public enum VexoraStyle {
    InkGold("Ink Gold", "ink-gold", 0x090706, 0xC9A45C, 0xEFE5CC,
        new SettingColor(201, 164, 92), new SettingColor(150, 118, 54), new SettingColor(130, 102, 46),
        new SettingColor(214, 180, 112), new SettingColor(228, 198, 134), Surfaces.NEUTRAL),
    NightTeal("Night Teal", "night-teal", 0x020507, 0x00C8AA, 0xE6F7F4,
        new SettingColor(0, 200, 170), new SettingColor(0, 200, 170), new SettingColor(0, 130, 112),
        new SettingColor(30, 215, 186), new SettingColor(60, 228, 200), Surfaces.NEUTRAL),
    SlateRed("Slate Red", "slate-red", 0x0C0D0F, 0xC9604A, 0xEAE0D5,
        new SettingColor(201, 96, 74), new SettingColor(160, 70, 54), new SettingColor(138, 58, 45),
        new SettingColor(214, 114, 92), new SettingColor(226, 134, 112), Surfaces.NEUTRAL),
    Sakura("Sakura", "sakura", 0x161416, 0xE8A0B8, 0xF2EDF0,
        new SettingColor(232, 160, 184), new SettingColor(32, 28, 32), new SettingColor(190, 124, 148),
        new SettingColor(238, 178, 198), new SettingColor(244, 196, 212), Surfaces.PLUM);

    private final String title;
    private final String id;

    /** Base, line and highlight colour of the artwork, as 0xRRGGBB. */
    public final int dark, line, light;
    /** Colours of the GUI theme. Copy them before handing them to a setting: settings are edited in place. */
    public final SettingColor accent, header, sliderLeft, hovered, pressed;
    public final Identifier background, ring, wordmark, panel;
    /** Colours of the panels and texts of the GUI under this style. */
    public final Surfaces surfaces;

    private Texture panelTexture;

    VexoraStyle(String title, String id, int dark, int line, int light, SettingColor accent, SettingColor header, SettingColor sliderLeft, SettingColor hovered, SettingColor pressed, Surfaces surfaces) {
        this.surfaces = surfaces;
        this.title = title;
        this.id = id;
        this.dark = dark;
        this.line = line;
        this.light = light;
        this.accent = accent;
        this.header = header;
        this.sliderLeft = sliderLeft;
        this.hovered = hovered;
        this.pressed = pressed;

        background = texture(id, "background");
        ring = texture(id, "ring");
        wordmark = texture(id, "wordmark");
        panel = texture(id, "panel");
    }

    private static Identifier texture(String id, String name) {
        return VexoraClient.identifier("textures/themes/" + id + "/" + name + ".png");
    }

    public static VexoraStyle current() {
        Config config = Config.get();
        return config == null ? Sakura : config.style.get();
    }

    public VexoraStyle next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** The panel pattern as a texture that repeats, for the GUI renderer. Call on the render thread. */
    public Texture panelTexture() {
        if (panelTexture == null) panelTexture = Texture.readResource("/assets/vexora-client/textures/themes/" + id + "/panel.png", false, FilterMode.NEAREST);
        return panelTexture;
    }

    @Override
    public String toString() {
        return title;
    }

    /** The neutral colours of a style: panels, edges and texts. Copy them like the other colours. */
    public record Surfaces(
        SettingColor background, SettingColor backgroundHovered, SettingColor backgroundPressed, SettingColor module,
        SettingColor outline, SettingColor outlineHovered, SettingColor outlinePressed,
        SettingColor text, SettingColor textSecondary, SettingColor placeholder,
        SettingColor separatorCenter, SettingColor separatorEdges,
        SettingColor scrollbar, SettingColor scrollbarHovered, SettingColor scrollbarPressed, SettingColor sliderRight
    ) {
        static final Surfaces NEUTRAL = new Surfaces(
            new SettingColor(20, 20, 20, 200), new SettingColor(30, 30, 30, 200), new SettingColor(40, 40, 40, 200), new SettingColor(50, 50, 50),
            new SettingColor(0, 0, 0), new SettingColor(10, 10, 10), new SettingColor(20, 20, 20),
            new SettingColor(255, 255, 255), new SettingColor(150, 150, 150), new SettingColor(255, 255, 255, 20),
            new SettingColor(255, 255, 255), new SettingColor(225, 225, 225, 150),
            new SettingColor(30, 30, 30, 200), new SettingColor(40, 40, 40, 200), new SettingColor(50, 50, 50, 200), new SettingColor(50, 50, 50)
        );

        static final Surfaces PLUM = new Surfaces(
            new SettingColor(32, 28, 32, 235), new SettingColor(44, 38, 44, 240), new SettingColor(56, 49, 56, 245), new SettingColor(52, 44, 51),
            new SettingColor(52, 45, 52), new SettingColor(96, 80, 90), new SettingColor(128, 98, 114),
            new SettingColor(242, 237, 240), new SettingColor(181, 172, 178), new SettingColor(141, 132, 139),
            new SettingColor(181, 172, 178), new SettingColor(141, 132, 139, 90),
            new SettingColor(64, 55, 63, 230), new SettingColor(84, 71, 81, 230), new SettingColor(104, 87, 99, 230), new SettingColor(64, 55, 63)
        );
    }
}
