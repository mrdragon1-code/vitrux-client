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
    private enum Phase { SETTINGS_SHOT, TITLE, JOINING, SHOW, AFTER_LEAVE, SIMULATE, PREPARE, MODULES, DONE }

    private static final int TITLE_TIMEOUT_TICKS = 20 * 60;
    private static final int JOIN_TIMEOUT_TICKS = 20 * 60;
    private static final int SIMULATE_TIMEOUT_TICKS = 20 * 120;

    private final Map<String, String> options;
    private final List<String> report = new ArrayList<>();
    private Phase phase;
    private int phaseTicks;
    private int idleSince;
    private int lastChunks = -1;
    private boolean wasActive;
    private String oldSeed = "";
    /** Modules that leave the server, talk in chat or reach outside the game by design. */
    private static final java.util.Set<String> SKIPPED = java.util.Set.of("auto-log", "auto-reconnect", "spam", "message-aura", "book-bot", "discord-presence", "notebot");
    private List<dev.vitrux.client.systems.modules.Module> sweep;
    private int sweepIndex;
    private int kicks;
    private boolean rejoining;

    private RemoteOreCheck(Map<String, String> options) {
        this.options = options;
        phase = options.containsKey("settingsshot") || options.containsKey("multiplayershot") || options.containsKey("modulesshot") ? Phase.SETTINGS_SHOT : Phase.TITLE;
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
        if (!options.containsKey("server")) {
            VitruxClient.LOG.error("[VITRUX-ORETEST] the flag file needs server=");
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
            case SETTINGS_SHOT -> {
                // The Seed XRay settings or the multiplayer screen, opened from the title screen, for a look
                if (phaseTicks < 200 && !(mc.gui.screen() instanceof TitleScreen)) return;
                if (phaseTicks < 200) phaseTicks = 200;
                boolean multiplayer = options.containsKey("multiplayershot");
                boolean modules = options.containsKey("modulesshot");
                if (phaseTicks == 201 && modules) dev.vitrux.client.gui.tabs.Tabs.get().getFirst().openScreen(dev.vitrux.client.gui.GuiThemes.get());
                else if (phaseTicks == 201) mc.gui.setScreen(multiplayer
                    ? new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(new TitleScreen())
                    : dev.vitrux.client.gui.GuiThemes.get().moduleScreen(Modules.get().get(SeedXray.class)));
                if (phaseTicks == 260) {
                    net.minecraft.client.Screenshot.grab(VitruxClient.FOLDER, modules ? "modules.png" : multiplayer ? "multiplayer.png" : "seed-xray-settings.png", mc.gameRenderer.mainRenderTarget(), 1, message -> log("settings shot: " + message.getString()));
                }
                if (phaseTicks == 300) {
                    mc.gui.setScreen(new TitleScreen());
                    finish();
                }
            }
            case TITLE -> {
                int wait = options.containsKey("pause") ? 400 : 40;
                if (!(mc.gui.screen() instanceof TitleScreen) || phaseTicks < wait) {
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
                String switchTo = options.get("switch");
                if (switchTo != null && !rejoining) {
                    log("switcher before: " + ViaCompat.chosenVersion());
                    for (int i = 0; i < 4 && !ViaCompat.chosenVersion().equals(switchTo); i++) ViaCompat.switchVersion();
                    log("switcher after: " + ViaCompat.chosenVersion());
                }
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
                if (rejoining) {
                    rejoining = false;
                    log("back on the server");
                    next(Phase.MODULES);
                    return;
                }
                String translated = ViaCompat.translatedVersion();
                log("joined, ViaFabricPlus translates to: " + (translated == null ? "nothing (same version as the game)" : translated));
                if (!options.containsKey("seed")) {
                    if (options.containsKey("switchingame")) {
                        log("in game, switcher shows: " + ViaCompat.chosenVersion() + ", switched to: " + ViaCompat.switchVersion());
                        mc.schedule(() -> {
                            mc.disconnectFromWorld(Component.literal("Switcher test"));
                            mc.gui.setScreen(new TitleScreen());
                        });
                        next(Phase.AFTER_LEAVE);
                        return;
                    }
                    if (options.containsKey("showgui")) {
                        dev.vitrux.client.gui.tabs.Tabs.get().getFirst().openScreen(dev.vitrux.client.gui.GuiThemes.get());
                        next(Phase.SHOW);
                        return;
                    }
                    finish();
                    return;
                }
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
                if (options.containsKey("modules")) next(Phase.PREPARE);
                else finish();
            }
            case AFTER_LEAVE -> {
                if (phaseTicks == 60) {
                    log("after leaving, switcher shows: " + ViaCompat.chosenVersion());
                    finish();
                }
            }
            case SHOW -> {
                if (phaseTicks >= 300) finish();
            }
            case PREPARE -> prepare();
            case MODULES -> sweepStep();
            case DONE -> {
            }
        }
    }

    private void prepare() {
        if (mc.getConnection() == null) {
            log("left the server before the module sweep");
            finish();
            return;
        }
        if (phaseTicks == 1) {
            sweep = new ArrayList<>(Modules.get().getAll());
            sweep.sort(java.util.Comparator.comparing(m -> m.name));
            for (String command : new String[]{"difficulty easy", "gamemode survival", "effect give @s resistance infinite 255 true",
                "effect give @s saturation infinite 255 true", "give @s diamond_sword", "give @s mace", "give @s bow", "give @s arrow 64",
                "give @s golden_apple 16", "give @s cobblestone 64", "give @s wind_charge 16", "give @s totem_of_undying"}) {
                mc.getConnection().sendCommand(command);
            }
            mc.getConnection().sendChat("vitrux chat check");
        }
        if (phaseTicks == 40) {
            log("module sweep: " + sweep.size() + " modules, " + SKIPPED.size() + " skipped by design: " + SKIPPED);
            next(Phase.MODULES);
        }
    }

    private static final int MODULE_TICKS = 50;

    private void sweepStep() {
        if (sweepIndex >= sweep.size()) {
            releaseKeys();
            log("module sweep done, kicks: " + kicks);
            finish();
            return;
        }
        if (mc.level == null || mc.player == null) {
            dev.vitrux.client.systems.modules.Module module = sweep.get(sweepIndex);
            kicks++;
            log("LEFT THE SERVER while " + module.name + " was on, screen: " + (mc.gui.screen() == null ? "none" : mc.gui.screen().getTitle().getString()));
            if (module.isActive()) module.toggle();
            sweepIndex++;
            releaseKeys();
            if (kicks > 15) {
                log("too many kicks, stopping the sweep");
                finish();
                return;
            }
            rejoining = true;
            mc.gui.setScreen(new TitleScreen());
            next(Phase.TITLE);
            return;
        }
        dev.vitrux.client.systems.modules.Module module = sweep.get(sweepIndex);
        if (phaseTicks == 1) {
            if (SKIPPED.contains(module.name) || module.isActive()) {
                sweepIndex++;
                phaseTicks = 0;
                return;
            }
            if (sweepIndex % 20 == 0) mc.getConnection().sendCommand("summon zombie ^ ^ ^3 {NoAI:1b,PersistenceRequired:1b}");
            VitruxClient.LOG.info("[VITRUX-ORETEST] module on: {}", module.name);
            try {
                module.toggle();
            } catch (RuntimeException | LinkageError e) {
                log("ERROR turning on " + module.name + ": " + e);
            }
        }
        boolean forward = sweepIndex % 2 == 0;
        mc.options.keyUp.setDown(forward && phaseTicks < MODULE_TICKS - 10);
        mc.options.keyDown.setDown(!forward && phaseTicks < MODULE_TICKS - 10);
        mc.options.keyJump.setDown(phaseTicks % 20 < 2);
        if (phaseTicks >= MODULE_TICKS) {
            try {
                if (module.isActive()) module.toggle();
            } catch (RuntimeException | LinkageError e) {
                log("ERROR turning off " + module.name + ": " + e);
            }
            VitruxClient.LOG.info("[VITRUX-ORETEST] module off: {}", module.name);
            releaseKeys();
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            sweepIndex++;
            phaseTicks = 0;
        }
    }

    private void releaseKeys() {
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyJump.setDown(false);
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
