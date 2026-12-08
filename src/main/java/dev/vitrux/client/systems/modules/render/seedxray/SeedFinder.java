/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the world seed from the hash the server sends on join. The client receives the first 8 bytes of the SHA-256 of
 * the seed (the biome zoom seed), which cannot be inverted; it can only be checked against candidates.
 * <p>
 * What this can find: any seed that fits in 32 bits, which covers every seed typed as text (Java hashes text to a 32-bit
 * value) and every short numeric seed. A random 64-bit seed would need about 2^64 hashes: the structure-based
 * {@link dev.vitrux.client.systems.modules.render.seedxray.crack.SeedCracker} finds those. Neither finds anything if the
 * server hides or randomises the hash.
 */
public final class SeedFinder {
    private static final int[] K = {
        0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
        0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
        0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
        0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
    };

    private static final int IV0 = 0x6a09e667;
    private static final int IV1 = 0xbb67ae85;
    private static final int IV2 = 0x3c6ef372;
    private static final int IV3 = 0xa54ff53a;
    private static final int IV4 = 0x510e527f;
    private static final int IV5 = 0x9b05688c;
    private static final int IV6 = 0x1f83d9ab;
    private static final int IV7 = 0x5be0cd19;

    private static final Pattern NUMBER = Pattern.compile("-?\\d{4,19}");
    private static final Pattern SEED_ANSWER = Pattern.compile("\\s*Seed: \\[(-?\\d{1,19})]\\s*", Pattern.CASE_INSENSITIVE);

    private SeedFinder() {
    }

    /** Same value as {@code BiomeManager.obfuscateSeed}: first 8 bytes of SHA-256 of the 8 little-endian bytes of the seed, as a little-endian long. */
    public static long hash(long seed) {
        return hash(seed, new int[64]);
    }

    /** {@link #hash(long)} with a reused work array of 64 ints, for search loops. */
    public static long hash(long seed, int[] w) {
        // One padded block: 8 message bytes, 0x80, zeros, bit length 64.
        w[0] = Integer.reverseBytes((int) seed);
        w[1] = Integer.reverseBytes((int) (seed >>> 32));
        w[2] = 0x80000000;
        for (int i = 3; i < 15; i++) w[i] = 0;
        w[15] = 64;

        for (int i = 16; i < 64; i++) {
            int x = w[i - 15];
            int y = w[i - 2];
            int s0 = Integer.rotateRight(x, 7) ^ Integer.rotateRight(x, 18) ^ (x >>> 3);
            int s1 = Integer.rotateRight(y, 17) ^ Integer.rotateRight(y, 19) ^ (y >>> 10);
            w[i] = w[i - 16] + s0 + w[i - 7] + s1;
        }

        int a = IV0, b = IV1, c = IV2, d = IV3, e = IV4, f = IV5, g = IV6, h = IV7;
        for (int i = 0; i < 64; i++) {
            int s1 = Integer.rotateRight(e, 6) ^ Integer.rotateRight(e, 11) ^ Integer.rotateRight(e, 25);
            int ch = (e & f) ^ (~e & g);
            int t1 = h + s1 + ch + K[i] + w[i];
            int s0 = Integer.rotateRight(a, 2) ^ Integer.rotateRight(a, 13) ^ Integer.rotateRight(a, 22);
            int maj = (a & b) ^ (a & c) ^ (b & c);
            int t2 = s0 + maj;
            h = g;
            g = f;
            f = e;
            e = d + t1;
            d = c;
            c = b;
            b = a;
            a = t1 + t2;
        }

        int h0 = IV0 + a;
        int h1 = IV1 + b;
        return (Integer.reverseBytes(h0) & 0xFFFFFFFFL) | ((long) Integer.reverseBytes(h1) << 32);
    }

    /**
     * True when the server sent no real hash. Plugins that hide the seed send 0; a real seed hashes to 0 with a chance of
     * one in 2^64, so a search against it could only run for nothing.
     */
    public static boolean isHidden(long serverHash) {
        return serverHash == 0;
    }

    /** True when the candidate produces exactly the hash the server sent. */
    public static boolean matches(long candidate, long serverHash) {
        return hash(candidate) == serverHash;
    }

    /** Every number of 4 to 19 digits in the text, as seed candidates. Numbers that overflow a long are skipped. */
    public static java.util.List<Long> numbersIn(String text) {
        java.util.List<Long> numbers = new java.util.ArrayList<>();
        Matcher matcher = NUMBER.matcher(text);
        while (matcher.find()) {
            try {
                numbers.add(Long.parseLong(matcher.group()));
            } catch (NumberFormatException ignored) {
                // more than 63 bits: cannot be a seed
            }
        }
        return numbers;
    }

    /** The number of a text that is exactly the vanilla {@code /seed} answer, {@code Seed: [123]}: a sender name or other words rule it out. */
    public static OptionalLong seedFromCommandAnswer(String text) {
        Matcher matcher = SEED_ANSWER.matcher(text);
        if (!matcher.matches()) return OptionalLong.empty();

        try {
            return OptionalLong.of(Long.parseLong(matcher.group(1)));
        } catch (NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    /**
     * Background search over all 32-bit seeds, nearest to zero first. Uses low-priority daemon threads and can be
     * cancelled at any time.
     */
    public static final class Search {
        public static final long TOTAL = 1L << 32;
        private static final long BLOCK = 1L << 20;

        private final long serverHash;
        private final AtomicLong nextBlock = new AtomicLong();
        private final AtomicLong checked = new AtomicLong();
        private final AtomicBoolean found = new AtomicBoolean();
        private final AtomicInteger running = new AtomicInteger();
        private volatile boolean cancelled;
        private volatile long foundSeed;

        public Search(long serverHash) {
            this.serverHash = serverHash;
        }

        public void start(int threads) {
            running.set(threads);
            for (int i = 0; i < threads; i++) {
                Thread thread = new Thread(this::work, "Vitrux seed search " + i);
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                thread.start();
            }
        }

        private void work() {
            try {
                int[] w = new int[64];
                while (!cancelled && !found.get()) {
                    long block = nextBlock.getAndIncrement();
                    long start = block * BLOCK;
                    if (start >= TOTAL) return;

                    for (long index = start; index < start + BLOCK; index++) {
                        long seed = seedAt(index);
                        if (hash(seed, w) == serverHash) {
                            foundSeed = seed;
                            found.set(true);
                            return;
                        }
                    }

                    checked.addAndGet(BLOCK);
                }
            } finally {
                running.decrementAndGet();
            }
        }

        /** 0, -1, 1, -2, 2, ... up to the 32-bit range, so short seeds are reached first. */
        static long seedAt(long index) {
            return (index & 1) == 0 ? index >>> 1 : -((index + 1) >>> 1);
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

        /** True when every thread has stopped, whether it found the seed, was cancelled or ran out of range. */
        public boolean isFinished() {
            return running.get() <= 0;
        }

        /** True when every 32-bit seed was checked; false after a thread that stopped early, as on a crash. */
        public boolean isExhausted() {
            return checked.get() >= TOTAL;
        }

        public double progress() {
            return Math.min(1.0, (double) checked.get() / TOTAL);
        }
    }
}
