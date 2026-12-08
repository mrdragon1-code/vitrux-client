/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray.crack;

import dev.vitrux.client.systems.modules.render.seedxray.SeedFinder;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Finds a full 64-bit seed from structures seen in the world and the seed hash the server sends.
 * <p>
 * Where a structure starts depends only on the low 48 bits of the seed (the game's random keeps 48 bits). Each start
 * chunk gives about 9 of them, so four structures pin those 48 bits down to some ten thousand candidates, and the
 * server's hash picks the one right seed among the ways to fill the top 16 bits.
 * <ol>
 *     <li>The lowest 20 bits alone decide the low bits of every structure offset: all 2^20 are tried at once.</li>
 *     <li>For each that fits, the 28 bits above are tried against the exact placement of every structure.</li>
 *     <li>For each 48-bit match, the top 16 bits are tried against the server's hash: first as a seed the game picked at
 *     random, which is quick, then as any seed, which takes minutes.</li>
 * </ol>
 * Runs on low-priority daemon threads and can be cancelled at any time.
 */
public final class SeedCracker {
    /** Fewer structures leave so many candidates that the search would take hours. */
    public static final int MIN_SIGHTINGS = 4;

    static final int LOW_BITS = 20;
    private static final long LOW_MASK = (1L << LOW_BITS) - 1;
    private static final int HIGH_BITS = 48 - LOW_BITS;
    /** High values tried per piece of work: small enough to cancel quickly, large enough to keep counters out of the way. */
    private static final int BLOCK_BITS = 16;
    private static final long BLOCKS_PER_LOW = 1L << (HIGH_BITS - BLOCK_BITS);
    private static final int TOP_VALUES = 1 << 16;

    private final StructureSighting[] sightings;
    private final long serverHash;
    /** Skips the slow pass: for quick retries without one structure, where only the common case is worth minutes. */
    private final boolean randomSeedsOnly;

    private final AtomicLong nextWork = new AtomicLong();
    private final AtomicLong doneWork = new AtomicLong();
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicBoolean found = new AtomicBoolean();
    private final AtomicBoolean failed = new AtomicBoolean();
    private volatile boolean cancelled;
    private volatile long foundSeed;
    private volatile long[] lowCandidates;

    public SeedCracker(List<StructureSighting> sightings, long serverHash) {
        this(sightings, serverHash, false);
    }

    public SeedCracker(List<StructureSighting> sightings, long serverHash, boolean randomSeedsOnly) {
        this.randomSeedsOnly = randomSeedsOnly;
        if (sightings.size() < MIN_SIGHTINGS) throw new IllegalArgumentException("At least " + MIN_SIGHTINGS + " structures are needed");

        // Widest bounds first: they rule out the most wrong candidates after one structure
        this.sightings = sightings.stream()
            .sorted(Comparator.comparingInt((StructureSighting sighting) -> sighting.kind().limit).reversed())
            .toArray(StructureSighting[]::new);
        this.serverHash = serverHash;
    }

    public void start(int threads) {
        running.set(threads);
        for (int i = 0; i < threads; i++) {
            Thread thread = new Thread(this::work, "Vitrux seed cracker " + i);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.start();
        }
    }

    private void work() {
        try {
            long[] lows = lowCandidates();
            long perPass = lows.length * BLOCKS_PER_LOW;
            long total = totalWork(lows);
            LegacyRng rng = new LegacyRng();
            int[] hashWork = new int[64];

            while (!cancelled && !found.get()) {
                long work = nextWork.getAndIncrement();
                if (work >= total) return;

                // First pass: only seeds the game picks at random; second pass: any seed, for one typed as a number
                boolean anySeed = work >= perPass;
                long index = work % perPass;
                long low = lows[(int) (index / BLOCKS_PER_LOW)];
                long firstHigh = (index % BLOCKS_PER_LOW) << BLOCK_BITS;
                for (long high = firstHigh; high < firstHigh + (1L << BLOCK_BITS); high++) {
                    long structureSeed = (high << LOW_BITS) | low;
                    if (!fitsAll(structureSeed, rng)) continue;
                    if (anySeed ? tryTopBits(structureSeed, hashWork) : tryRandomSeed(structureSeed, hashWork)) return;
                }
                doneWork.incrementAndGet();
            }
        } catch (RuntimeException e) {
            failed.set(true);
            throw e;
        } finally {
            running.decrementAndGet();
        }
    }

    /** Step 1, done once by whichever thread gets here first. */
    private synchronized long[] lowCandidates() {
        if (lowCandidates == null) lowCandidates = lowCandidates(sightings);
        return lowCandidates;
    }

    static long[] lowCandidates(StructureSighting[] sightings) {
        long[] found = new long[16];
        int count = 0;
        for (long low = 0; low <= LOW_MASK; low++) {
            if (!lowBitsFitAll(low, sightings)) continue;
            if (count == found.length) found = Arrays.copyOf(found, count * 2);
            found[count++] = low;
        }
        return Arrays.copyOf(found, count);
    }

    private static boolean lowBitsFitAll(long low, StructureSighting[] sightings) {
        for (StructureSighting sighting : sightings) {
            int bits = sighting.kind().lowBits;
            if (bits == 0) continue;

            int mask = (1 << bits) - 1;
            long state = LegacyRng.scramble(regionSeed(low, sighting)) & LOW_MASK;
            state = LegacyRng.step(state) & LOW_MASK;
            if (((int) (state >>> 17) & mask) != (sighting.offsetX() & mask)) return false;
            state = LegacyRng.step(state) & LOW_MASK;
            if (((int) (state >>> 17) & mask) != (sighting.offsetZ() & mask)) return false;
        }
        return true;
    }

    private boolean fitsAll(long structureSeed, LegacyRng rng) {
        for (StructureSighting sighting : sightings) {
            if (!fits(structureSeed, sighting, rng)) return false;
        }
        return true;
    }

    /** The game's {@code RandomSpreadStructurePlacement.getPotentialStructureChunk} for the sighting's region. */
    static boolean fits(long structureSeed, StructureSighting sighting, LegacyRng rng) {
        rng.setSeed(regionSeed(structureSeed, sighting));
        int limit = sighting.kind().limit;
        return rng.nextInt(limit) == sighting.offsetX() && rng.nextInt(limit) == sighting.offsetZ();
    }

    private static long regionSeed(long worldSeed, StructureSighting sighting) {
        return sighting.regionX() * 341873128712L + sighting.regionZ() * 132897987541L + worldSeed + sighting.kind().salt;
    }

    /**
     * Step 3 for a seed the game picked itself ({@code WorldOptions.randomSeed}: one {@code nextLong} of a fresh legacy
     * random). Such a seed is (upper << 32) + lower of two consecutive outputs, so its low 32 bits give all but 16 bits
     * of the generator's state; each of those 65536 states gives the whole seed, and the structure seed's bits 32 to 47
     * leave about one to check against the hash. Far cheaper than 65536 hashes.
     */
    private boolean tryRandomSeed(long structureSeed, int[] hashWork) {
        int lower = (int) structureSeed;
        long upperLowBits = ((structureSeed - lower) >>> 32) & 0xFFFF;
        long lowerState = (lower & 0xFFFFFFFFL) << 16;
        for (long rest = 0; rest < 1 << 16; rest++) {
            int upper = (int) (LegacyRng.stepBack(lowerState | rest) >>> 16);
            if ((upper & 0xFFFF) != upperLowBits) continue;

            long seed = ((long) upper << 32) + lower;
            if (found(seed, hashWork)) return true;
        }
        return false;
    }

    /** Step 3 for any seed. */
    private boolean tryTopBits(long structureSeed, int[] hashWork) {
        for (long top = 0; top < TOP_VALUES; top++) {
            if (found((top << 48) | structureSeed, hashWork)) return true;
        }
        return false;
    }

    private boolean found(long seed, int[] hashWork) {
        if (SeedFinder.hash(seed, hashWork) != serverHash) return false;

        foundSeed = seed;
        found.set(true);
        return true;
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean isFound() {
        return found.get();
    }

    public long foundSeed() {
        return foundSeed;
    }

    /** True when every thread has stopped, whether it found the seed, was cancelled, ran out of work or crashed. */
    public boolean isFinished() {
        return running.get() <= 0;
    }

    /** True when the whole search ran without finding a seed: the structures or the hash do not belong to one vanilla seed. */
    public boolean isExhausted() {
        long[] lows = lowCandidates;
        return isFinished() && !found.get() && !cancelled && !failed.get() && lows != null && doneWork.get() >= totalWork(lows);
    }

    public double progress() {
        long[] lows = lowCandidates;
        if (lows == null) return 0;
        if (lows.length == 0) return 1;
        return Math.min(1.0, (double) doneWork.get() / totalWork(lows));
    }

    /** Every pass over every high value of every low candidate. */
    private long totalWork(long[] lows) {
        return (randomSeedsOnly ? 1 : 2) * lows.length * BLOCKS_PER_LOW;
    }
}
