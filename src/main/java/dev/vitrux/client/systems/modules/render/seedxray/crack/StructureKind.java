/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray.crack;

/**
 * Structures whose start chunk the cracker can use: placed by a linear random spread, and recognisable from blocks alone.
 * Values from the game's {@code StructureSets}; the verifySeedCracker task checks them against the running game.
 */
public enum StructureKind {
    DESERT_PYRAMID("desert pyramid", 32, 8, 14357617),
    SWAMP_HUT("swamp hut", 32, 8, 14357620);

    /** Low bits of the seed that one coordinate gives away, at most 3 so that 20 low seed bits decide them. */
    private static final int MAX_LOW_BITS = 3;

    public final String title;
    public final int spacing;
    public final int separation;
    public final int salt;
    /** Bound of the random offset inside a region, in chunks. */
    public final int limit;
    /**
     * The lowest bits of a coordinate's offset equal bits 17 and up of the random state, when the bound has that many
     * factors of two; a bound that is a power of two takes its high bits instead and gives none.
     */
    final int lowBits;

    StructureKind(String title, int spacing, int separation, int salt) {
        this.title = title;
        this.spacing = spacing;
        this.separation = separation;
        this.salt = salt;
        this.limit = spacing - separation;
        this.lowBits = Integer.bitCount(limit) == 1 ? 0 : Math.min(MAX_LOW_BITS, Integer.numberOfTrailingZeros(limit));
    }
}
