/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.hud.elements;

import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.hud.HudElement;
import dev.vitrux.client.systems.hud.HudElementInfo;
import dev.vitrux.client.systems.hud.HudRenderer;
import dev.vitrux.client.utils.misc.SpotifyWatcher;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;

/** The song Spotify is playing on this computer, next to a music note. */
public class SpotifyHud extends HudElement {
    public static final HudElementInfo<SpotifyHud> INFO = new HudElementInfo<>(Hud.GROUP, "spotify", "The song Spotify is playing (Windows).", SpotifyHud::new);

    private static final Color GREY = new Color(160, 160, 160);
    private static final double PADDING = 6;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> hideWhenPaused = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-when-paused")
        .description("Shows nothing while no song is playing.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> maxLength = sgGeneral.add(new IntSetting.Builder()
        .name("max-length")
        .description("Longer names are cut after this many characters.")
        .defaultValue(32)
        .min(8)
        .sliderRange(8, 64)
        .build()
    );

    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the panel.")
        .defaultValue(1)
        .min(0.5)
        .sliderRange(0.5, 3)
        .build()
    );

    private final Setting<SettingColor> noteColor = sgGeneral.add(new ColorSetting.Builder()
        .name("note-color")
        .description("Colour of the music note.")
        .defaultValue(new SettingColor(30, 215, 96))
        .build()
    );

    private final Setting<SettingColor> background = sgGeneral.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Colour of the panel.")
        .defaultValue(new SettingColor(8, 8, 8, 170))
        .build()
    );

    public SpotifyHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        SpotifyWatcher.Track track = SpotifyWatcher.get();
        if (isInEditor() && (track == null || !track.playing())) track = new SpotifyWatcher.Track("Artist", "Song name");

        double s = scale.get();
        double line = renderer.textHeight(true, s);
        double height = line * 2 + PADDING * 2 + 2;

        if (track == null || (!track.playing() && hideWhenPaused.get())) {
            setSize(height, height);
            return;
        }

        String song = track.playing() ? cut(track.song()) : "Paused";
        String artist = track.playing() ? cut(track.artist()) : "Spotify";
        double note = line * 2;
        double width = PADDING * 3 + note + Math.max(renderer.textWidth(song, true, s), renderer.textWidth(artist, true, s));
        setSize(width, height);

        renderer.background(x, y, width, height, background.get());
        note(renderer, x + PADDING, y + PADDING + 1, note);

        double textX = x + PADDING * 2 + note;
        renderer.text(song, textX, y + PADDING, Color.WHITE, true, s);
        renderer.text(artist, textX, y + PADDING + line + 2, GREY, true, s);
    }

    /** Two joined eighth notes, drawn from simple shapes in a square of the given size. */
    private void note(HudRenderer renderer, double left, double top, double size) {
        Color color = noteColor.get();
        double stem = size * 0.1;
        double head = size * 0.28;

        renderer.quad(left + size * 0.25, top + size * 0.08, size * 0.7, size * 0.16, color);
        renderer.quad(left + size * 0.25, top + size * 0.08, stem, size * 0.7, color);
        renderer.quad(left + size * 0.95 - stem, top + size * 0.08, stem, size * 0.6, color);
        renderer.quad(left + size * 0.25 + stem - head, top + size * 0.68, head, head * 0.8, color);
        renderer.quad(left + size * 0.95 - head, top + size * 0.58, head, head * 0.8, color);
    }

    private String cut(String text) {
        return text.length() <= maxLength.get() ? text : text.substring(0, maxLength.get() - 3) + "...";
    }
}
