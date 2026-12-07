/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui.utils;

import dev.vexora.client.utils.render.color.Color;

/**
 * The motion of the GUI: one curve that starts fast and settles. Times are in seconds, and the frame time passed in is
 * the one the theme has already scaled, so with animations switched off everything arrives at once.
 */
public final class Animation {
    /** Answering the mouse. */
    public static final double RESPONSE = 0.12;
    /** Something coming into view. */
    public static final double ENTRANCE = 0.18;
    /** Between the entrances of two windows, and the longest any of them waits. */
    public static final double STAGGER = 0.03, MAX_STAGGER = 0.3;

    private Animation() {
    }

    /** Moves a value towards its target, nearly all the way within {@code duration}. */
    public static double approach(double value, double target, double delta, double duration) {
        double next = value + (target - value) * (1 - Math.exp(-4 * delta / duration));
        return Math.abs(target - next) < 0.005 ? target : next;
    }

    public static double easeOut(double t) {
        double left = 1 - Math.max(0, Math.min(1, t));
        return 1 - left * left * left;
    }

    /** A new colour part of the way from one to another. */
    public static Color mix(Color from, Color to, double t) {
        double f = Math.max(0, Math.min(1, t));

        return new Color(
            (int) (from.r + (to.r - from.r) * f),
            (int) (from.g + (to.g - from.g) * f),
            (int) (from.b + (to.b - from.b) * f),
            (int) (from.a + (to.a - from.a) * f)
        );
    }
}
