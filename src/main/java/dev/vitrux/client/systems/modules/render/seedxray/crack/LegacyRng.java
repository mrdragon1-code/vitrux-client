/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray.crack;

/** The game's {@code LegacyRandomSource} (the same generator as {@link java.util.Random}), without its thread checks. */
final class LegacyRng {
    static final long MULTIPLIER = 0x5DEECE66DL;
    static final long INCREMENT = 0xBL;
    static final long MASK = (1L << 48) - 1;
    /** Inverse of {@link #MULTIPLIER} modulo 2^48, to step the generator backwards. */
    static final long INVERSE_MULTIPLIER = 0xDFE05BCB1365L;

    private long state;

    static long scramble(long seed) {
        return (seed ^ MULTIPLIER) & MASK;
    }

    static long step(long state) {
        return state * MULTIPLIER + INCREMENT & MASK;
    }

    static long stepBack(long state) {
        return (state - INCREMENT) * INVERSE_MULTIPLIER & MASK;
    }

    void setSeed(long seed) {
        state = scramble(seed);
    }

    int next(int bits) {
        state = step(state);
        return (int) (state >>> (48 - bits));
    }

    /** {@code BitRandomSource.nextInt(int)}. */
    int nextInt(int bound) {
        if ((bound & bound - 1) == 0) return (int) ((long) bound * next(31) >> 31);

        int sample;
        int modulo;
        do {
            sample = next(31);
            modulo = sample % bound;
        } while (sample - modulo + (bound - 1) < 0);
        return modulo;
    }
}
