/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.gui;

import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.renderer.Texture;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.rewards.RewardTier;
import dev.vitrux.client.systems.rewards.Rewards;
import dev.vitrux.client.utils.render.color.SettingColor;
import net.minecraft.resources.Identifier;

/** The looks of the client. Each one has its own artwork, drawn by {@code tools/MakeTextures.java}, its own GUI colours and shapes. */
public enum VitruxStyle {
    InkGold("Ink Gold", "ink-gold", VitruxSkin.Kintsugi, 0x090706, 0xC9A45C, 0xEFE5CC,
        new SettingColor(201, 164, 92), new SettingColor(40, 32, 20), new SettingColor(130, 102, 46),
        new SettingColor(214, 180, 112), new SettingColor(228, 198, 134), Surfaces.INK),
    NightTeal("Night Teal", "night-teal", VitruxSkin.Aquarium, 0x020507, 0x00C8AA, 0xE6F7F4,
        new SettingColor(0, 200, 170), new SettingColor(10, 46, 56), new SettingColor(0, 130, 112),
        new SettingColor(30, 215, 186), new SettingColor(60, 228, 200), Surfaces.SEA),
    SlateRed("Slate Red", "slate-red", VitruxSkin.Workshop, 0x0C0D0F, 0xC9604A, 0xEAE0D5,
        new SettingColor(201, 96, 74), new SettingColor(40, 42, 48), new SettingColor(138, 58, 45),
        new SettingColor(214, 114, 92), new SettingColor(226, 134, 112), Surfaces.STEEL),
    Sakura("Sakura", "sakura", VitruxSkin.Hanami, 0x161416, 0xE8A0B8, 0xF2EDF0,
        new SettingColor(232, 160, 184), new SettingColor(32, 28, 32), new SettingColor(190, 124, 148),
        new SettingColor(238, 178, 198), new SettingColor(244, 196, 212), Surfaces.PLUM),
    MatchaNeko("Matcha Neko", "matcha-neko", VitruxSkin.Neko, 0x14190F, 0xA8CC80, 0xF4F0E0,
        new SettingColor(168, 204, 128), new SettingColor(42, 54, 36), new SettingColor(124, 156, 92),
        new SettingColor(186, 218, 148), new SettingColor(204, 230, 170), Surfaces.MATCHA),
    Galaxy("Galaxy", "galaxy", VitruxSkin.Cosmos, 0x07061A, 0xAA92FF, 0xECE8FA,
        new SettingColor(170, 146, 255), new SettingColor(30, 24, 58), new SettingColor(120, 98, 200),
        new SettingColor(190, 170, 255), new SettingColor(208, 192, 255), Surfaces.COSMOS),
    Snowfall("Snowfall", "snowfall", VitruxSkin.Frost, 0x0A111C, 0x96D0F4, 0xECF5FC,
        new SettingColor(150, 208, 244), new SettingColor(28, 42, 60), new SettingColor(100, 152, 196),
        new SettingColor(176, 222, 250), new SettingColor(198, 234, 255), Surfaces.FROST),
    /** A thank-you for bringing people to the Discord: kept for holders of a Supporter reward or higher. */
    Ember("Ember (Supporter)", "ember", VitruxSkin.Workshop, 0x0E0806, 0xE8743A, 0xF6E6D8,
        new SettingColor(232, 116, 58), new SettingColor(52, 26, 14), new SettingColor(150, 70, 32),
        new SettingColor(240, 140, 86), new SettingColor(248, 164, 112), Surfaces.EMBER, RewardTier.SUPPORTER);

    private final String title;
    private final String id;

    /** Base, line and highlight colour of the artwork, as 0xRRGGBB. */
    public final int dark, line, light;
    /** Colours of the GUI theme. Copy them before handing them to a setting: settings are edited in place. */
    public final SettingColor accent, header, sliderLeft, hovered, pressed;
    public final Identifier background, ring, wordmark, panel;
    /** Colours of the panels and texts of the GUI under this style. */
    public final Surfaces surfaces;
    /** Shapes, pace and faces of the GUI under this style. */
    public final VitruxSkin skin;

    /** The reward a player needs for this style; NONE for everyone. */
    public final RewardTier reward;

    private Texture panelTexture;

    VitruxStyle(String title, String id, VitruxSkin skin, int dark, int line, int light, SettingColor accent, SettingColor header, SettingColor sliderLeft, SettingColor hovered, SettingColor pressed, Surfaces surfaces) {
        this(title, id, skin, dark, line, light, accent, header, sliderLeft, hovered, pressed, surfaces, RewardTier.NONE);
    }

    VitruxStyle(String title, String id, VitruxSkin skin, int dark, int line, int light, SettingColor accent, SettingColor header, SettingColor sliderLeft, SettingColor hovered, SettingColor pressed, Surfaces surfaces, RewardTier reward) {
        this.reward = reward;
        this.skin = skin;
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
        return VitruxClient.identifier("textures/themes/" + id + "/" + name + ".png");
    }

    /** The chosen style, or Sakura while the chosen one needs a reward this account does not have. */
    public static VitruxStyle current() {
        Config config = Config.get();
        return config == null ? Sakura : config.style.get().unlocked();
    }

    public VitruxStyle unlocked() {
        return Rewards.has(reward) ? this : Sakura;
    }

    /** The next style this account can use. */
    public VitruxStyle next() {
        VitruxStyle[] all = values();
        for (int i = 1; i < all.length; i++) {
            VitruxStyle style = all[(ordinal() + i) % all.length];
            if (Rewards.has(style.reward)) return style;
        }
        return this;
    }

    /** The panel pattern as a texture that repeats, for the GUI renderer. Call on the render thread. */
    public Texture panelTexture() {
        if (panelTexture == null) panelTexture = Texture.readResource("/assets/vitrux-client/textures/themes/" + id + "/panel.png", false, FilterMode.NEAREST);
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
        /** The greys three of the styles shared before they had their own, replaced once in themes saved back then. */
        public static final Surfaces NEUTRAL = new Surfaces(
            new SettingColor(20, 20, 20, 200), new SettingColor(30, 30, 30, 200), new SettingColor(40, 40, 40, 200), new SettingColor(50, 50, 50),
            new SettingColor(0, 0, 0), new SettingColor(10, 10, 10), new SettingColor(20, 20, 20),
            new SettingColor(255, 255, 255), new SettingColor(150, 150, 150), new SettingColor(255, 255, 255, 20),
            new SettingColor(255, 255, 255), new SettingColor(225, 225, 225, 150),
            new SettingColor(30, 30, 30, 200), new SettingColor(40, 40, 40, 200), new SettingColor(50, 50, 50, 200), new SettingColor(50, 50, 50)
        );

        static final Surfaces INK = new Surfaces(
            new SettingColor(30, 25, 19, 235), new SettingColor(42, 35, 26, 240), new SettingColor(54, 45, 33, 245), new SettingColor(54, 44, 28),
            new SettingColor(66, 54, 34), new SettingColor(122, 100, 58), new SettingColor(160, 132, 76),
            new SettingColor(240, 232, 213), new SettingColor(184, 171, 142), new SettingColor(140, 128, 102),
            new SettingColor(201, 164, 92), new SettingColor(120, 100, 60, 90),
            new SettingColor(80, 66, 40, 230), new SettingColor(104, 86, 52, 230), new SettingColor(128, 106, 64, 230), new SettingColor(66, 56, 38)
        );

        static final Surfaces SEA = new Surfaces(
            new SettingColor(9, 24, 32, 232), new SettingColor(14, 36, 46, 237), new SettingColor(20, 48, 60, 242), new SettingColor(12, 52, 62),
            new SettingColor(20, 60, 70), new SettingColor(36, 110, 116), new SettingColor(52, 150, 150),
            new SettingColor(230, 247, 244), new SettingColor(148, 186, 190), new SettingColor(108, 142, 150),
            new SettingColor(0, 200, 170), new SettingColor(0, 130, 140, 90),
            new SettingColor(24, 74, 84, 230), new SettingColor(32, 96, 106, 230), new SettingColor(40, 118, 128, 230), new SettingColor(24, 60, 72)
        );

        static final Surfaces STEEL = new Surfaces(
            new SettingColor(24, 25, 28, 240), new SettingColor(34, 36, 40, 245), new SettingColor(44, 46, 52, 250), new SettingColor(48, 46, 50),
            new SettingColor(54, 57, 64), new SettingColor(96, 100, 110), new SettingColor(140, 100, 92),
            new SettingColor(234, 224, 213), new SettingColor(168, 164, 160), new SettingColor(122, 120, 120),
            new SettingColor(201, 96, 74), new SettingColor(120, 124, 132, 90),
            new SettingColor(70, 74, 82, 230), new SettingColor(90, 94, 104, 230), new SettingColor(110, 116, 128, 230), new SettingColor(62, 65, 72)
        );

        static final Surfaces MATCHA = new Surfaces(
            new SettingColor(28, 34, 26, 238), new SettingColor(38, 46, 34, 242), new SettingColor(48, 58, 42, 246), new SettingColor(46, 60, 38),
            new SettingColor(54, 68, 44), new SettingColor(100, 126, 78), new SettingColor(140, 170, 104),
            new SettingColor(244, 240, 224), new SettingColor(180, 188, 160), new SettingColor(132, 142, 116),
            new SettingColor(168, 204, 128), new SettingColor(110, 134, 84, 90),
            new SettingColor(70, 88, 54, 230), new SettingColor(90, 112, 70, 230), new SettingColor(110, 136, 86, 230), new SettingColor(58, 70, 46)
        );

        static final Surfaces COSMOS = new Surfaces(
            new SettingColor(19, 16, 36, 236), new SettingColor(30, 26, 52, 240), new SettingColor(40, 36, 68, 245), new SettingColor(42, 34, 74),
            new SettingColor(50, 44, 84), new SettingColor(94, 82, 150), new SettingColor(130, 116, 200),
            new SettingColor(236, 232, 250), new SettingColor(168, 160, 200), new SettingColor(122, 114, 158),
            new SettingColor(170, 146, 255), new SettingColor(100, 86, 170, 90),
            new SettingColor(64, 54, 108, 230), new SettingColor(84, 72, 136, 230), new SettingColor(104, 90, 164, 230), new SettingColor(48, 40, 82)
        );

        static final Surfaces FROST = new Surfaces(
            new SettingColor(22, 30, 42, 236), new SettingColor(32, 43, 58, 240), new SettingColor(42, 56, 74, 245), new SettingColor(38, 58, 80),
            new SettingColor(50, 68, 90), new SettingColor(96, 128, 160), new SettingColor(136, 174, 208),
            new SettingColor(236, 245, 252), new SettingColor(164, 186, 206), new SettingColor(118, 140, 162),
            new SettingColor(150, 208, 244), new SettingColor(90, 130, 170, 90),
            new SettingColor(60, 86, 114, 230), new SettingColor(78, 108, 140, 230), new SettingColor(96, 130, 166, 230), new SettingColor(48, 66, 86)
        );

        static final Surfaces EMBER = new Surfaces(
            new SettingColor(30, 20, 16, 238), new SettingColor(44, 29, 22, 242), new SettingColor(58, 38, 28, 246), new SettingColor(60, 34, 22),
            new SettingColor(70, 44, 32), new SettingColor(136, 78, 48), new SettingColor(184, 104, 62),
            new SettingColor(246, 230, 216), new SettingColor(192, 168, 150), new SettingColor(140, 120, 106),
            new SettingColor(232, 116, 58), new SettingColor(140, 80, 50, 90),
            new SettingColor(84, 52, 36, 230), new SettingColor(108, 66, 44, 230), new SettingColor(132, 80, 54, 230), new SettingColor(66, 42, 30)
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
