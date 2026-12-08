/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.seedxray.OreFilter;
import dev.vitrux.client.systems.modules.render.seedxray.SeedXray;
import dev.vitrux.client.utils.network.ViaCompat;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Test run on a real server: joins it, lets Seed XRay predict the ores and compares them with the blocks the server sent.
 * Runs only when the game is started with -Dvitrux.oretest=true and the file vitrux-client/run-oretest exists, with lines "server=host:port", "seed=...", optional "version=1.21.11" and "exit".
 * The result goes to vitrux-client/oretest.txt.
 */
public final class RemoteOreCheck {
    private enum Phase { TITLE, JOINING, SIMULATE, DONE }

    private static final int TITLE_TIMEOUT_TICKS = 20 * 60;
    private static final int JOIN_TIMEOUT_TICKS = 20 * 60;
    private static final int SIMULATE_TIMEOUT_TICKS = 20 * 120;

    private final Map<String, String> options;
    private final List<String> report = new ArrayList<>();
    private Phase phase = Phase.TITLE;
    private int phaseTicks;
    private int idleSince;
    private int lastChunks = -1;
    private boolean wasActive;
    private String oldSeed = "";

    private RemoteOreCheck(Map<String, String> options) {
        this.options = options;
    }

    public static void installIfRequested() {
        if (!Boolean.getBoolean("vitrux.oretest")) return;
        File flag = new File(VitruxClient.FOLDER, "run-oretest");
        if (!flag.exists()) return;
        Map<String, String> options = new HashMap<>();
        try {
            for (String line : Files.readAllLines(flag.toPath())) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                int eq = trimmed.indexOf('=');
                if (eq < 0) options.put(trimmed, "true");
                else options.put(trimmed.substring(0, eq).trim(), trimmed.substring(eq + 1).trim());
            }
        } catch (IOException e) {
            VitruxClient.LOG.error("[VITRUX-ORETEST] cannot read the flag file", e);
            return;
        }
        flag.delete();
        if (!options.containsKey("server") || !options.containsKey("seed")) {
            VitruxClient.LOG.error("[VITRUX-ORETEST] the flag file needs server= and seed=");
            return;
        }
        VitruxClient.EVENT_BUS.subscribe(new RemoteOreCheck(options));
        VitruxClient.LOG.info("[VITRUX-ORETEST] installed");
    }

    private void log(String line) {
        report.add(line);
        VitruxClient.LOG.info("[VITRUX-ORETEST] {}", line);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        phaseTicks++;
        try {
            step();
        } catch (RuntimeException | LinkageError e) {
            VitruxClient.LOG.error("[VITRUX-ORETEST] failed during {}", phase, e);
            log("failed during " + phase + ": " + e);
            finish();
        }
    }

    private void step() {
        switch (phase) {
            case TITLE -> {
                if (!(mc.gui.screen() instanceof TitleScreen) || phaseTicks < 40) {
                    if (phaseTicks > TITLE_TIMEOUT_TICKS) {
                        log("the title screen never came, screen: " + (mc.gui.screen() == null ? "none" : mc.gui.screen().getTitle().getString()));
                        finish();
                    }
                    return;
                }
                String server = options.get("server");
                ServerData data = new ServerData("Vitrux ore test", server, ServerData.Type.OTHER);
                String version = options.get("version");
                if (version != null) log("ViaFabricPlus version for the server set: " + ViaCompat.setServerVersionForTest(data, version));
                log("joining " + server);
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(server), data, false, null);
                next(Phase.JOINING);
            }
            case JOINING -> {
                if (mc.level == null || mc.player == null) {
                    if (phaseTicks > JOIN_TIMEOUT_TICKS) {
                        log("could not join, screen: " + (mc.gui.screen() == null ? "none" : mc.gui.screen().getTitle().getString()));
                        finish();
                    }
                    return;
                }
                if (phaseTicks < 200) return; // let the chunks around arrive
                String translated = ViaCompat.translatedVersion();
                log("joined, ViaFabricPlus translates to: " + (translated == null ? "nothing (same version as the game)" : translated));
                SeedXray module = Modules.get().get(SeedXray.class);
                wasActive = module.isActive();
                oldSeed = module.seedText();
                if (wasActive) module.disable();
                module.setSeedText(options.get("seed"));
                module.applyPreset(OreFilter.ALL);
                module.enable();
                next(Phase.SIMULATE);
            }
            case SIMULATE -> {
                if (mc.level == null) {
                    log("left the server during the simulation");
                    finish();
                    return;
                }
                SeedXray module = Modules.get().get(SeedXray.class);
                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (snapshot.chunksPending() > 0 || snapshot.chunksReady() != lastChunks) {
                    lastChunks = snapshot.chunksReady();
                    idleSince = phaseTicks;
                }
                boolean settled = snapshot.chunksReady() >= 60 && phaseTicks - idleSince >= 100;
                if (!settled && phaseTicks < SIMULATE_TIMEOUT_TICKS) return;

                log("simulation: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", marks=" + snapshot.counts());
                log("seed verified by the world: " + module.isSeedVerified());
                for (String line : module.groundTruthReport()) log("ground truth: " + line);
                module.disable();
                module.setSeedText(oldSeed);
                if (wasActive) module.enable();
                finish();
            }
            case DONE -> {
            }
        }
    }

    private void next(Phase newPhase) {
        phase = newPhase;
        phaseTicks = 0;
    }

    private void finish() {
        next(Phase.DONE);
        log("DONE");
        try {
            Files.write(new File(VitruxClient.FOLDER, "oretest.txt").toPath(), report);
        } catch (IOException e) {
            VitruxClient.LOG.error("[VITRUX-ORETEST] cannot write the report", e);
        }
        VitruxClient.EVENT_BUS.unsubscribe(this);
        boolean exit = options.containsKey("exit");
        mc.schedule(() -> {
            if (mc.level != null) mc.disconnectFromWorld(Component.literal("Ore test done"));
            if (exit) mc.stop();
        });
    }
}
