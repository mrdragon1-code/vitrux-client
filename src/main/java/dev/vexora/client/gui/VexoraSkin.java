/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui;

/** How a style shapes the GUI, beyond its colours: corners, pace and faces. What it draws is in VexoraDecor. */
public enum VexoraSkin {
    /** The black and white theme: no ornaments. */
    Plain(1, 1, false, null, "Fredoka"),
    /** Sakura: blossom viewing, soft and cute. */
    Hanami(1.2, 1, false, null, "Fredoka"),
    /** Ink Gold: the study of a master, mended with gold. Nearly square and unhurried. */
    Kintsugi(0.25, 0.7, false, null, "EBGaramond"),
    /** Night Teal: a night aquarium, all pills and slow water. */
    Aquarium(1.5, 0.85, false, "Comfortaa", "Comfortaa"),
    /** Slate Red: a tidy workshop with cut corners that snaps into place. */
    Workshop(0.5, 1.7, true, "Rajdhani Medium", "JetBrains Mono"),
    /** Matcha Neko: a cat café, plump and playful. */
    Neko(1.35, 1.15, false, null, "Fredoka"),
    /** Galaxy: a night of stargazing, drifting. */
    Cosmos(1, 0.9, false, null, "Rajdhani Medium"),
    /** Snowfall: a winter night, calm and crisp. */
    Frost(0.75, 0.75, false, null, "EBGaramond");

    /** Multipliers of the corner radius and of the animation speed the player chose. */
    public final double radius, speed;
    /** Corners are cut straight instead of rounded. */
    public final boolean notched;
    /** Built-in faces used while the player keeps the default font: of the texts (null for the default) and of titles. */
    public final String font, titleFont;

    VexoraSkin(double radius, double speed, boolean notched, String font, String titleFont) {
        this.radius = radius;
        this.speed = speed;
        this.notched = notched;
        this.font = font;
        this.titleFont = titleFont;
    }
}
