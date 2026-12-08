/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray.crack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The structures seen in one world, at most one per kind and region: a region holds only one of each. */
public final class SightingBook {
    /** Far more than a crack needs; keeps the saved config small. */
    public static final int MAX = 32;

    private final Map<Long, StructureSighting> byRegion = new LinkedHashMap<>();
    /** Regions seen with two different chunks: one of them was misread and there is no telling which, so neither is used. */
    private final Set<Long> disputed = new HashSet<>();

    /** True when the sighting is new and usable. */
    public boolean add(StructureSighting sighting) {
        long key = regionKey(sighting);
        if (disputed.contains(key)) return false;

        StructureSighting known = byRegion.get(key);
        if (known != null) {
            if (!known.equals(sighting)) {
                byRegion.remove(key);
                disputed.add(key);
            }
            return false;
        }

        if (byRegion.size() >= MAX) return false;
        byRegion.put(key, sighting);
        return true;
    }

    public int size() {
        return byRegion.size();
    }

    public List<StructureSighting> list() {
        return List.copyOf(byRegion.values());
    }

    public boolean isFull() {
        return byRegion.size() >= MAX;
    }

    public void clear() {
        byRegion.clear();
        disputed.clear();
    }

    public long[] pack() {
        return byRegion.values().stream().mapToLong(StructureSighting::pack).toArray();
    }

    public void load(long[] packed) {
        clear();
        for (long value : packed) {
            StructureSighting sighting = StructureSighting.unpack(value);
            if (sighting != null) add(sighting);
        }
    }

    public int count(StructureKind kind) {
        int count = 0;
        for (StructureSighting sighting : byRegion.values()) {
            if (sighting.kind() == kind) count++;
        }
        return count;
    }

    private static long regionKey(StructureSighting sighting) {
        // Region coordinates stay far below 2^24 in a world of 30 million blocks
        return ((long) sighting.kind().ordinal() << 56) | ((sighting.regionX() & 0xFFFFFFFL) << 28) | (sighting.regionZ() & 0xFFFFFFFL);
    }

    /** For tests and messages: the sightings as text. */
    @Override
    public String toString() {
        List<String> parts = new ArrayList<>();
        for (StructureSighting sighting : byRegion.values()) parts.add(sighting.kind().title + " " + sighting.chunkX() + "," + sighting.chunkZ());
        return String.join("; ", parts);
    }
}
