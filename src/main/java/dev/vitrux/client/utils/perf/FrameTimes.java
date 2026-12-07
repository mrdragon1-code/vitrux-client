/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.perf;

import java.util.Arrays;

/** The frame times of one measurement, in an array made beforehand so that measuring allocates nothing. */
public final class FrameTimes {
    /**
     * @param low1Fps  frame rate of the slowest 1% of the frames, taken together
     * @param low01Fps the same for the slowest 0.1%
     */
    public record Summary(int frames, double averageFps, double low1Fps, double low01Fps, double p99Millis, double worstMillis) {
    }

    private final long[] nanos;
    private int count;
    private long previous;

    public FrameTimes(int capacity) {
        nanos = new long[capacity];
    }

    public void clear() {
        count = 0;
        previous = 0;
    }

    /** Call once per frame with {@link System#nanoTime()}; frames beyond the capacity are left out. */
    public void frame(long now) {
        if (previous != 0 && count < nanos.length) nanos[count++] = now - previous;
        previous = now;
    }

    public Summary summary() {
        if (count == 0) return new Summary(0, 0, 0, 0, 0, 0);

        long[] sorted = Arrays.copyOf(nanos, count);
        Arrays.sort(sorted);

        return new Summary(count, fps(sorted, 0), fps(sorted, count - slowest(0.01)), fps(sorted, count - slowest(0.001)),
            sorted[(int) (0.99 * (count - 1))] / 1.0e6, sorted[count - 1] / 1.0e6);
    }

    private int slowest(double part) {
        return Math.max(1, (int) Math.ceil(count * part));
    }

    private static double fps(long[] sorted, int from) {
        long total = 0;
        for (int i = from; i < sorted.length; i++) total += sorted[i];
        return (sorted.length - from) * 1.0e9 / total;
    }
}
