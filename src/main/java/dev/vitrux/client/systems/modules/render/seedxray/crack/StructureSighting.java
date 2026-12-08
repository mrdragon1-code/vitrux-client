/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray.crack;

import org.jetbrains.annotations.Nullable;

/** A structure seen in the world, by the chunk its placement chose. */
public record StructureSighting(StructureKind kind, int chunkX, int chunkZ) {
    private static final int COORD_BITS = 28;
    private static final long COORD_MASK = (1L << COORD_BITS) - 1;

    public StructureSighting {
        if (!isPossible(kind, chunkX, chunkZ)) throw new IllegalArgumentException("A " + kind.title + " cannot start in chunk " + chunkX + ", " + chunkZ);
    }

    /** False for a chunk the placement can never choose, which means the blocks were not this structure. */
    public static boolean isPossible(StructureKind kind, int chunkX, int chunkZ) {
        return Math.floorMod(chunkX, kind.spacing) < kind.limit && Math.floorMod(chunkZ, kind.spacing) < kind.limit;
    }

    public int regionX() {
        return Math.floorDiv(chunkX, kind.spacing);
    }

    public int regionZ() {
        return Math.floorDiv(chunkZ, kind.spacing);
    }

    public int offsetX() {
        return Math.floorMod(chunkX, kind.spacing);
    }

    public int offsetZ() {
        return Math.floorMod(chunkZ, kind.spacing);
    }

    /** One long for saving: the kind, then both chunk coordinates in 28 bits each, which covers the whole world. */
    public long pack() {
        return ((long) kind.ordinal() << (2 * COORD_BITS)) | ((chunkX & COORD_MASK) << COORD_BITS) | (chunkZ & COORD_MASK);
    }

    /** The sighting of {@link #pack()}, or null for a value no sighting packs to. */
    public static @Nullable StructureSighting unpack(long packed) {
        int ordinal = (int) (packed >>> (2 * COORD_BITS));
        StructureKind[] kinds = StructureKind.values();
        if (ordinal >= kinds.length) return null;

        int chunkX = (int) (packed << (64 - 2 * COORD_BITS) >> (64 - COORD_BITS));
        int chunkZ = (int) (packed << (64 - COORD_BITS) >> (64 - COORD_BITS));
        return isPossible(kinds[ordinal], chunkX, chunkZ) ? new StructureSighting(kinds[ordinal], chunkX, chunkZ) : null;
    }
}
