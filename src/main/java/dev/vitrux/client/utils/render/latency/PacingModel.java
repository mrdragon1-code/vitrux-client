/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.render.latency;

/**
 * Decides how long the CPU waits for the graphics card before it starts a frame. Free of game classes; all times in
 * nanoseconds.
 * <p>
 * When the card is the slow part, finished frames queue up in front of it and the picture shows input that is already old.
 * Waiting until the card has finished the previous frame empties that queue. {@link Mode#LOWEST} always waits that long.
 * {@link Mode#BALANCED} starts the CPU work early by about the time it takes, so the new frame is handed over just as the
 * card becomes free: almost the same latency, without leaving the card idle for the CPU part of every frame.
 */
public final class PacingModel {
    public enum Mode {
        BALANCED,
        LOWEST
    }

    /** One frame in this many waits the whole way in {@link Mode#BALANCED}, to measure how long the card really needs. */
    static final int MEASURE_EVERY = 8;
    /** Started this much later than the estimate allows: a frame handed over late costs less than a queued one. */
    static final long MARGIN_NS = 500_000L;
    private static final double SMOOTHING = 0.2;

    private Mode mode = Mode.BALANCED;
    private long maxWaitNs = 20_000_000L;

    /** How long the card still worked on the previous frame when a frame began. */
    private double gpuRemainingNs = -1;
    /** How long the CPU takes from the start of a frame to handing it to the card. */
    private double cpuNs = -1;
    /** Counts frames that waited for the card; a frame without a fence to wait on is not counted. */
    private int frame;
    private boolean measureNext;

    private long budgetNs;
    private long lastWaitNs;

    public void configure(Mode mode, long maxWaitNs) {
        this.mode = mode;
        this.maxWaitNs = Math.max(0, maxWaitNs);
    }

    public void reset() {
        gpuRemainingNs = -1;
        cpuNs = -1;
        frame = 0;
        measureNext = false;
        budgetNs = 0;
        lastWaitNs = 0;
    }

    /** Longest wait for the previous frame at the start of this one. Call once per frame, before waiting. */
    public long nextBudget() {
        frame++;
        budgetNs = measuring() ? maxWaitNs : Math.clamp(Math.round(gpuRemainingNs - cpuNs) + MARGIN_NS, 0, maxWaitNs);
        return budgetNs;
    }

    /** @param waitedNs how long the wait took; @param finished whether the card had finished the previous frame by then */
    public void onWaited(long waitedNs, boolean finished) {
        lastWaitNs = waitedNs;
        if (finished && waitedNs <= budgetNs) {
            // Finished within the budget: the card needed exactly this long
            gpuRemainingNs = smooth(gpuRemainingNs, waitedNs);
        } else if (!finished) {
            // Only known to need longer than waited. After a cut-short wait the estimate is usually already above that, so the
            // real step is to measure the full time next frame; the raise matters after a full measuring wait ran out
            gpuRemainingNs = Math.max(gpuRemainingNs, waitedNs);
            measureNext = true;
        }
    }

    public void onCpuWork(long ns) {
        cpuNs = smooth(cpuNs, ns);
    }

    public long lastWaitNs() {
        return lastWaitNs;
    }

    private boolean measuring() {
        boolean measure = measureNext || mode == Mode.LOWEST || gpuRemainingNs < 0 || cpuNs < 0 || frame % MEASURE_EVERY == 0;
        measureNext = false;
        return measure;
    }

    private static double smooth(double average, long sample) {
        return average < 0 ? sample : average + (sample - average) * SMOOTHING;
    }
}
