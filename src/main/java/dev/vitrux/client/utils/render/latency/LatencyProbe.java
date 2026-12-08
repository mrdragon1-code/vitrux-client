/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.render.latency;

import org.lwjgl.opengl.GL33C;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * For the self test, OpenGL only: the time from the start of a frame, when input is read, to the moment the graphics
 * card has finished drawing it, with the card's own timer. The screen's scan-out comes on top and is not seen here.
 */
public final class LatencyProbe implements FramePacer.Probe {
    private record Frame(int query, long start) {
    }

    private final Deque<Frame> pending = new ArrayDeque<>();
    private final List<Long> samples = new ArrayList<>();
    /** What to add to the card's clock to get {@link System#nanoTime}. */
    private final long offset = System.nanoTime() - GL33C.glGetInteger64(GL33C.GL_TIMESTAMP);
    private long start;
    private long firstFrame, lastFrame;

    @Override
    public void frameStarted() {
        start = System.nanoTime();
    }

    @Override
    public void frameSubmitted() {
        collect();
        if (start == 0) return;

        int query = GL33C.glGenQueries();
        GL33C.glQueryCounter(query, GL33C.GL_TIMESTAMP);
        pending.add(new Frame(query, start));
        if (firstFrame == 0) firstFrame = start;
        lastFrame = start;
        start = 0;
    }

    private void collect() {
        while (!pending.isEmpty() && GL33C.glGetQueryObjecti(pending.peek().query(), GL33C.GL_QUERY_RESULT_AVAILABLE) != 0) {
            Frame frame = pending.poll();
            samples.add(GL33C.glGetQueryObjecti64(frame.query(), GL33C.GL_QUERY_RESULT) + offset - frame.start());
            GL33C.glDeleteQueries(frame.query());
        }
    }

    /** Median and 95th percentile of the delay, and the frame rate; call once, after taking the probe off. */
    public String report() {
        collect();
        pending.forEach(frame -> GL33C.glDeleteQueries(frame.query()));
        if (samples.size() < 2) return "no samples";

        Collections.sort(samples);
        double fps = (samples.size() - 1) * 1e9 / Math.max(1, lastFrame - firstFrame);
        return String.format("delay median %.2f ms, 95%% under %.2f ms, %.0f FPS, %d frames",
            samples.get(samples.size() / 2) / 1e6, samples.get(samples.size() * 95 / 100) / 1e6, fps, samples.size());
    }
}
