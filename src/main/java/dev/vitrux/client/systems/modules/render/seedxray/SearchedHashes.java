/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Seed hashes whose search over every 32-bit seed ended without a match. Searching one again would take minutes of CPU on
 * every join and find nothing, so it is skipped until the player asks for it. Kept by hash, not by server: a server that
 * changes its seed sends another hash and is searched again.
 */
public final class SearchedHashes {
    /** Oldest entries go first past this many. */
    static final int LIMIT = 64;

    private final Set<Long> hashes = new LinkedHashSet<>();

    public boolean contains(long hash) {
        return hashes.contains(hash);
    }

    public void add(long hash) {
        hashes.remove(hash);
        hashes.add(hash);

        Iterator<Long> oldest = hashes.iterator();
        while (hashes.size() > LIMIT) {
            oldest.next();
            oldest.remove();
        }
    }

    public void remove(long hash) {
        hashes.remove(hash);
    }

    public void clear() {
        hashes.clear();
    }

    public long[] toArray() {
        return hashes.stream().mapToLong(Long::longValue).toArray();
    }

    public void load(long[] stored) {
        hashes.clear();
        for (long hash : stored) add(hash);
    }
}
