/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.render.latency;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuFence;
import dev.vitrux.client.VitruxClient;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Holds each frame back until the graphics card has (nearly) finished the one before, so mouse and keys are read as late as
 * possible. Works with the OpenGL and the Vulkan backend and with any graphics card: it only uses the game's own fences.
 * Everything here runs on the render thread.
 */
public final class FramePacer {
    private static final PacingModel MODEL = new PacingModel();

    private static boolean enabled;
    /** Signalled when the card has finished the last frame handed to it. */
    private static @Nullable GpuFence previousFrame;
    private static long frameStart;
    /** Told why pacing switched itself off, so the switch shown to the user can follow. */
    private static @Nullable Consumer<String> onGiveUp;

    /** Watches frame boundaries for a measurement, whether pacing is on or not. */
    public interface Probe {
        void frameStarted();

        void frameSubmitted();
    }

    private static @Nullable Probe probe;

    private FramePacer() {
    }

    public static void setProbe(@Nullable Probe newProbe) {
        probe = newProbe;
    }

    public static void enable(PacingModel.Mode mode, long maxWaitNs, Consumer<String> giveUpListener) {
        MODEL.configure(mode, maxWaitNs);
        onGiveUp = giveUpListener;
        if (enabled) return;

        enabled = true;
        MODEL.reset();
        // Switched on in the middle of a frame: that frame's CPU time is unknown
        frameStart = 0;
    }

    public static void configure(PacingModel.Mode mode, long maxWaitNs) {
        MODEL.configure(mode, maxWaitNs);
    }

    public static void disable() {
        enabled = false;
        onGiveUp = null;
        dropFence();
    }

    public static long lastWaitNs() {
        return enabled ? MODEL.lastWaitNs() : 0;
    }

    /** Start of a frame, before input is read and the game ticks: waits for the card. */
    public static void beforeFrame() {
        if (enabled) {
            GpuFence fence = previousFrame;
            previousFrame = null;

            if (fence != null) waitFor(fence);
            frameStart = System.nanoTime();
        }
        if (probe != null) probe.frameStarted();
    }

    /** Just before the frame's commands go to the card: the fence marks the end of this frame. */
    public static void beforeSubmit() {
        if (probe != null) probe.frameSubmitted();
        if (!enabled) return;

        if (frameStart != 0) MODEL.onCpuWork(System.nanoTime() - frameStart);
        dropFence();
        try {
            previousFrame = RenderSystem.getDevice().createCommandEncoder().createFence();
        } catch (RuntimeException e) {
            giveUp("the graphics backend gave no fence", e);
        }
    }

    private static void waitFor(GpuFence fence) {
        long start = System.nanoTime();
        try {
            boolean finished = fence.awaitCompletion(MODEL.nextBudget());
            MODEL.onWaited(System.nanoTime() - start, finished);
        } catch (IllegalStateException e) {
            // The frame of this fence never reached the card (a frame cut short): nothing to wait for, and nothing learned
        } catch (RuntimeException e) {
            giveUp("waiting for the graphics card failed", e);
        } finally {
            close(fence);
        }
    }

    private static void close(GpuFence fence) {
        try {
            fence.close();
        } catch (RuntimeException e) {
            if (enabled) giveUp("the graphics backend could not release a fence", e);
        }
    }

    /** Turned off rather than failing every frame. */
    private static void giveUp(String reason, RuntimeException e) {
        VitruxClient.LOG.error("Low latency switched off: {}", reason, e);
        Consumer<String> listener = onGiveUp;
        disable();
        if (listener != null) listener.accept(reason);
    }

    private static void dropFence() {
        GpuFence fence = previousFrame;
        if (fence == null) return;

        previousFrame = null;
        close(fence);
    }
}
