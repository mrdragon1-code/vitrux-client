/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure helpers for the seed input and the seed check, kept free of game classes. */
public final class SeedTools {
    /**
     * A seed as the game and a server console print it: {@code [123]}, or a whole line ending in {@code Seed: [123]}.
     * Only the colon is asked for, as the word before it is translated.
     */
    private static final Pattern PRINTED = Pattern.compile("(?:.*:\\s*)?\\[\\s*(-?\\d+)\\s*]");

    private SeedTools() {
    }

    /**
     * Parses a seed the way the world creation screen does: a number is used as is, any other text is hashed. A line
     * copied from a server console counts as the number in it, or it would silently become a different seed.
     */
    public static OptionalLong parseSeed(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return OptionalLong.empty();

        Matcher printed = PRINTED.matcher(trimmed);
        try {
            return OptionalLong.of(Long.parseLong(printed.matches() ? printed.group(1) : trimmed));
        } catch (NumberFormatException e) {
            return OptionalLong.of(trimmed.hashCode());
        }
    }

    public enum Status {
        /** Not enough exposed ores seen yet to say anything. */
        UNKNOWN,
        /** Most exposed ores the client can see were predicted. */
        LIKELY_MATCH,
        /** Some were predicted, but clearly fewer than expected. */
        DOUBTFUL,
        /** Almost none were predicted: wrong seed, wrong version, modified worldgen or a different dimension setup. */
        MISMATCH
    }

    /**
     * Result of comparing the ores the client can see (only ores next to air, which servers never hide) with the
     * simulation. The thresholds are heuristics that have not been calibrated on real worlds.
     */
    public record Calibration(int seen, int matched) {
        public static final int MIN_SAMPLES = 25;
        public static final double LIKELY_MATCH_RATIO = 0.70;
        public static final double DOUBTFUL_RATIO = 0.35;

        public double ratio() {
            return seen == 0 ? 0 : (double) matched / seen;
        }

        public Status status() {
            if (seen < MIN_SAMPLES) return Status.UNKNOWN;
            double ratio = ratio();
            if (ratio >= LIKELY_MATCH_RATIO) return Status.LIKELY_MATCH;
            if (ratio >= DOUBTFUL_RATIO) return Status.DOUBTFUL;
            return Status.MISMATCH;
        }

        public Calibration plus(Calibration other) {
            return new Calibration(seen + other.seen, matched + other.matched);
        }
    }
}
