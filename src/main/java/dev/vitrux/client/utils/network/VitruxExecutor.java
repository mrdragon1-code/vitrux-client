/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.utils.network;

import dev.vitrux.client.utils.PreInit;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class VitruxExecutor {
    public static ExecutorService executor;
    private static ExecutorService scanner;
    private static ExecutorService writer;

    private VitruxExecutor() {
    }

    @PreInit
    public static void init() {
        AtomicInteger threadNumber = new AtomicInteger(1);

        executor = Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.setName("Vitrux-Executor-" + threadNumber.getAndIncrement());
            return thread;
        });

        AtomicInteger scanNumber = new AtomicInteger(1);
        int scanThreads = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 2);

        scanner = Executors.newFixedThreadPool(scanThreads, task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.setName("Vitrux-Scanner-" + scanNumber.getAndIncrement());
            return thread;
        });

        writer = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.setName("Vitrux-Writer");
            return thread;
        });
    }

    public static void execute(Runnable task) {
        executor.execute(task);
    }

    /** For work that reads many blocks: few threads of low priority, so that it does not take the game's frames. */
    public static void scan(Runnable task) {
        scanner.execute(task);
    }

    /** For writing files off the game thread, one after the other in the order given. */
    public static Future<?> write(Runnable task) {
        return writer.submit(task);
    }
}
