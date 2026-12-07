/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.utils.network;

import dev.vexora.client.utils.PreInit;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class VexoraExecutor {
    public static ExecutorService executor;
    private static ExecutorService scanner;
    private static ExecutorService writer;

    private VexoraExecutor() {
    }

    @PreInit
    public static void init() {
        AtomicInteger threadNumber = new AtomicInteger(1);

        executor = Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.setName("Vexora-Executor-" + threadNumber.getAndIncrement());
            return thread;
        });

        AtomicInteger scanNumber = new AtomicInteger(1);
        int scanThreads = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 2);

        scanner = Executors.newFixedThreadPool(scanThreads, task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            thread.setName("Vexora-Scanner-" + scanNumber.getAndIncrement());
            return thread;
        });

        writer = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task);
            thread.setDaemon(true);
            thread.setName("Vexora-Writer");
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
