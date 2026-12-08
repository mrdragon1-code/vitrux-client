/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.game.GameJoinedEvent;
import dev.vitrux.client.events.game.GameLeftEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.commands.Commands;
import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.gui.VitruxStyle;
import dev.vitrux.client.gui.tabs.Tabs;
import dev.vitrux.client.gui.tabs.builtin.SeedXrayTab;
import dev.vitrux.client.gui.themes.vitrux.VitruxGuiTheme;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.misc.DiscordPresence;
import dev.vitrux.client.systems.modules.render.Xray;
import dev.vitrux.client.systems.modules.render.seedxray.OreCategory;
import dev.vitrux.client.systems.modules.render.seedxray.OreFilter;
import dev.vitrux.client.systems.modules.render.seedxray.SeedXray;
import dev.vitrux.client.utils.files.SharedWorldData;
import dev.vitrux.client.utils.perf.BenchSnapshot;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.world.Dimension;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Stream;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Automatic in-game check, only active with {@code -Dvitrux.selftest=true}. It joins nothing by itself: start the game with
 * a singleplayer world (quick play). It then tests the seed auto-detection, compares the ore prediction with the real
 * blocks of the world, takes screenshots to check that the HUD, the menu watermark and the block X-ray really draw something, and
 * tries Base Finder on bases it builds and removes again. Results go
 * to the log lines starting with {@code [VITRUX-TEST]} and to {@code vitrux-client/selftest.txt}. At the end it shows every
 * style in the Vitrux GUI, leaves the world and photographs the title screen at several GUI scales and window shapes, then
 * the options. Whatever it changed is put back, also when the world is left in the middle of the test; only the weather and
 * the time stay clear and around noon.
 */
public final class VitruxSelfTest {
    private enum Phase {
        WAIT_WORLD, AUTO_DETECT, SIMULATE, GROUND_TRUTH, WIDE_RADIUS,
        SHOT_HUD_ON, SHOT_HUD_OFF, SHOT_PAUSE_OFF, SHOT_PAUSE_ON, SHOT_OPTIONS_OFF, SHOT_OPTIONS_ON, SHOT_TAB, SHOT_GUI, NETHER_GO, NETHER_SIM, NETHER_BACK, XRAY, BASE_FINDER, FEATURES, WORLD_CHECKS, STYLE_GUI, GUI_USE, TITLE, OPTIONS, FINISH
    }

    /** One look at the title screen; a width of 0 keeps the window as it is. */
    private record TitleShot(String name, VitruxStyle style, boolean artwork, int guiScale, int width, int height) {
    }

    private static final List<TitleShot> TITLE_SHOTS = List.of(
        new TitleShot("ink-gold", VitruxStyle.InkGold, true, 2, 0, 0),
        new TitleShot("night-teal", VitruxStyle.NightTeal, true, 2, 0, 0),
        new TitleShot("slate-red", VitruxStyle.SlateRed, true, 2, 0, 0),
        new TitleShot("sakura", VitruxStyle.Sakura, true, 2, 0, 0),
        new TitleShot("matcha-neko", VitruxStyle.MatchaNeko, true, 2, 0, 0),
        new TitleShot("galaxy", VitruxStyle.Galaxy, true, 2, 0, 0),
        new TitleShot("snowfall", VitruxStyle.Snowfall, true, 2, 0, 0),
        new TitleShot("scale-1", VitruxStyle.NightTeal, true, 1, 0, 0),
        new TitleShot("scale-3", VitruxStyle.NightTeal, true, 3, 0, 0),
        new TitleShot("scale-4", VitruxStyle.NightTeal, true, 4, 0, 0),
        new TitleShot("wide-21-9", VitruxStyle.SlateRed, true, 2, 1680, 720),
        new TitleShot("small-16-9", VitruxStyle.InkGold, true, 3, 1280, 720),
        new TitleShot("vanilla", VitruxStyle.NightTeal, false, 2, 1280, 720)
    );

    private static final int SIMULATE_TIMEOUT_TICKS = 20 * 240;
    private static final int AUTO_DETECT_TIMEOUT_TICKS = 20 * 20;

    private final List<String> report = new ArrayList<>();
    private Phase phase = Phase.WAIT_WORLD;
    private int phaseTicks;
    private int worldTicks;
    private volatile int[] lastShot;
    private volatile int shotWidth;
    private volatile int shotHeight;
    private int[] hudOn;
    private int[] hudOff;
    private int[] pauseOff;
    private int[] pauseOn;
    private int[] optionsOff;
    private boolean shotRequested;
    private int resolvedAt = -1;
    private int chunksSimulated = -1;
    private static boolean exitWhenDone;
    private int shotIndex;
    private int waitTicks;
    private VitruxStyle originalStyle;
    private Integer originalCorners;
    private String originalThemeName;
    private boolean originalMainMenu;
    private int originalGuiScale;
    private int originalWidth;
    private int originalHeight;
    private boolean originalFullscreen;
    private Boolean originalPauseOnLostFocus;
    private Boolean originalMenuWatermark;
    private Boolean originalXrayActive;
    private Boolean originalHudActive;
    private Boolean originalBlockXray;
    private int[] xrayOff;
    private BaseFinderCheck baseFinderCheck;
    private GuiCheck guiCheck;
    private FeatureCheck featureCheck;
    private static boolean featuresOnly;

    private static String readFlag(File flag) {
        try {
            return Files.readString(flag.toPath());
        } catch (IOException e) {
            return "";
        }
    }

    public static void installIfRequested() {
        File flag = new File(VitruxClient.FOLDER, "run-selftest");
        boolean requested = Boolean.getBoolean("vitrux.selftest") || flag.exists();
        if (!requested) return;
        exitWhenDone = Boolean.getBoolean("vitrux.selftest.exit") || (flag.exists() && readFlag(flag).contains("exit"));
        featuresOnly = flag.exists() && readFlag(flag).contains("features");
        flag.delete();
        VitruxClient.EVENT_BUS.subscribe(new VitruxSelfTest());
        VitruxClient.LOG.info("[VITRUX-TEST] self test installed");
    }

    void log(String line) {
        report.add(line);
        VitruxClient.LOG.info("[VITRUX-TEST] {}", line);
    }

    @EventHandler
    private void onJoin(GameJoinedEvent event) {
        worldTicks = 0;
    }

    /** Leaving the world in the middle of the test ends it; the game stays open for whoever left. */
    @EventHandler(priority = EventPriority.HIGHEST)
    private void onLeft(GameLeftEvent event) {
        if (phase == null || outsideWorld()) return;

        log("stopped: the world was left during " + phase);
        if (playerIsAway()) restorePlayer();
        // Now: after a crash there is no next tick, and the systems are about to save
        restore(Modules.get().get(SeedXray.class));
        exitWhenDone = false;
        next(Phase.FINISH);
    }

    private boolean playerIsAway() {
        return phase == Phase.NETHER_SIM || phase == Phase.NETHER_BACK || phase == Phase.XRAY || phase == Phase.BASE_FINDER || phase == Phase.FEATURES;
    }

    private boolean outsideWorld() {
        return phase.ordinal() >= Phase.TITLE.ordinal();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (phase == null) return;
        if (!outsideWorld() && (mc.level == null || mc.player == null)) return;

        try {
            step();
        } catch (RuntimeException e) {
            // A mistake of the test must not take the game down with it
            VitruxClient.LOG.error("[VITRUX-TEST] failed during {}", phase, e);
            log("failed during " + phase + ": " + e);
            if (playerIsAway()) restorePlayer();
            if (phase == Phase.FINISH) phase = null;
            else next(Phase.FINISH);
        }
    }

    private void step() {
        worldTicks++;
        phaseTicks++;
        SeedXray module = Modules.get().get(SeedXray.class);

        switch (phase) {
            case WAIT_WORLD -> {
                if (worldTicks < 100) return;
                originalPauseOnLostFocus = mc.options.pauseOnLostFocus;
                originalMenuWatermark = Config.get().menuWatermark.get();
                originalXrayActive = module.isActive();
                originalHudActive = Hud.get().active;
                Hud.get().active = true;
                mc.options.pauseOnLostFocus = false;
                log("world ready: singleplayer=" + mc.isLocalServer() + ", dimension=" + mc.level.dimension().identifier());
                if (featuresOnly) {
                    rememberPlayer();
                    next(Phase.FEATURES);
                    return;
                }
                if (module.isActive()) module.disable();
                module.clearSeedForTest();
                SeedXray.setLocalAutoDetectTest(true);
                module.enable();
                next(Phase.AUTO_DETECT);
            }
            case AUTO_DETECT -> {
                if (phaseTicks % 40 == 0) log("auto-detect: state=" + module.autoStateName() + ", status=" + module.getInfoString() + ", seed=" + module.activeSeedValue() + ", seedText='" + module.seedText() + "'");

                boolean resolved = "DONE".equals(module.autoStateName());
                if (resolved && resolvedAt < 0) resolvedAt = phaseTicks;
                if ((resolved && phaseTicks >= resolvedAt + 10) || phaseTicks >= AUTO_DETECT_TIMEOUT_TICKS) {
                    Long found = module.activeSeedValue();
                    Long real = mc.getSingleplayerServer() != null ? mc.getSingleplayerServer().overworld().getSeed() : null;
                    log("auto-detect result: state=" + module.autoStateName() + ", detected=" + found + ", real=" + real + ", match=" + (found != null && found.equals(real)));
                    module.disable();
                    SeedXray.setLocalAutoDetectTest(false);
                    module.enable();
                    next(Phase.SIMULATE);
                }
            }
            case SIMULATE -> {
                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (phaseTicks % 100 == 0) log("simulating: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", queued=" + snapshot.chunksPending());

                if (simulationSettled(snapshot) || phaseTicks >= SIMULATE_TIMEOUT_TICKS) {
                    log("simulation finished: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", marks by material=" + snapshot.counts());
                    next(Phase.GROUND_TRUTH);
                }
            }
            case GROUND_TRUTH -> {
                long start = System.nanoTime();
                for (String line : module.groundTruthReport()) log("ground truth: " + line);
                log("ground truth computed in " + (System.nanoTime() - start) / 1_000_000 + " ms");
                int fullRadius = module.radius();
                module.setRadius(SeedXray.MIN_RADIUS);
                module.refreshNow();
                int narrowMarks = module.snapshot().counts().values().stream().mapToInt(Integer::intValue).sum();
                module.setRadius(fullRadius);
                List<OreCategory> switchedOn = Arrays.stream(OreCategory.values()).filter(module::isMaterialEnabled).toList();
                module.applyPreset(OreFilter.ALL);
                long refreshStart = System.nanoTime();
                module.refreshNow();
                log("refresh with every material at radius " + fullRadius + ": " + (System.nanoTime() - refreshStart) / 1_000_000 + " ms");
                for (OreCategory category : OreCategory.values()) module.setMaterialEnabled(category, switchedOn.contains(category));
                int wideMarks = module.snapshot().counts().values().stream().mapToInt(Integer::intValue).sum();
                log("radius: " + narrowMarks + " marks at radius " + SeedXray.MIN_RADIUS + ", " + wideMarks + " at radius " + fullRadius + " -> " + (narrowMarks < wideMarks ? "FOLLOWS THE SLIDER" : "NO CHANGE"));
                for (String command : new String[]{"seed", "ores diamante", "ores ancient debris", "ores debris", "ores nether", "ores quarzo", "ores diam", "ores nonsense"}) {
                    try {
                        Commands.dispatch(command);
                    } catch (Exception e) {
                        log("command ." + command + " threw " + e);
                    }
                }
                checkSeedAnswer();
                checkNearest(module);
                checkMinedMark(module);
                originalRadius = module.radius();
                originalRenderDistance = mc.options.renderDistance().get();
                mc.options.renderDistance().set(Math.max(originalRenderDistance, SeedXray.MAX_RADIUS + 2));
                mc.options.broadcastOptions();
                module.setRadius(SeedXray.MAX_RADIUS);
                next(Phase.WIDE_RADIUS);
            }
            case WIDE_RADIUS -> {
                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (phaseTicks % 200 == 0) log("wide radius: chunks=" + snapshot.chunksReady() + ", queued=" + snapshot.chunksPending());

                if (snapshot.chunksPending() > 0) idleSince = phaseTicks;
                boolean settled = phaseTicks - idleSince >= 200;
                if (settled || phaseTicks >= SIMULATE_TIMEOUT_TICKS) {
                    measureRefresh(module);
                    restoreRadius(module);
                    next(Phase.SHOT_HUD_ON);
                }
            }
            case SHOT_HUD_ON -> {
                if (phaseTicks == 20) shoot("hud-on");
                if (shotReady()) {
                    hudOn = take();
                    module.disable();
                    next(Phase.SHOT_HUD_OFF);
                }
            }
            case SHOT_HUD_OFF -> {
                if (phaseTicks == 20) shoot("hud-off");
                if (shotReady()) {
                    hudOff = take();
                    log("hud: pixels that changed in the top-left area when the module turns on: " + diff(hudOn, hudOff, 0.0, 0.0, 0.32, 0.5));
                    Config.get().menuWatermark.set(false);
                    mc.gui.setScreen(new PauseScreen(true));
                    next(Phase.SHOT_PAUSE_OFF);
                }
            }
            case SHOT_PAUSE_OFF -> {
                if (phaseTicks == 20) shoot("pause-watermark-off");
                if (shotReady()) {
                    pauseOff = take();
                    Config.get().menuWatermark.set(true);
                    next(Phase.SHOT_PAUSE_ON);
                }
            }
            case SHOT_PAUSE_ON -> {
                if (phaseTicks == 20) shoot("pause-watermark-on");
                if (shotReady()) {
                    pauseOn = take();
                    log("watermark on the game menu (large, centred): pixels that changed in the centre area: " + diff(pauseOn, pauseOff, 0.2, 0.05, 0.8, 0.95));
                    Config.get().menuWatermark.set(false);
                    mc.gui.setScreen(new OptionsScreen(new PauseScreen(true), mc.options));
                    next(Phase.SHOT_OPTIONS_OFF);
                }
            }
            case SHOT_OPTIONS_OFF -> {
                if (phaseTicks == 20) shoot("options-watermark-off");
                if (shotReady()) {
                    optionsOff = take();
                    Config.get().menuWatermark.set(true);
                    next(Phase.SHOT_OPTIONS_ON);
                }
            }
            case SHOT_OPTIONS_ON -> {
                if (phaseTicks == 20) shoot("options-watermark-on");
                if (shotReady()) {
                    int[] optionsOn = take();
                    log("watermark on options: pixels that changed in the centre area: " + diff(optionsOn, optionsOff, 0.25, 0.2, 0.75, 0.8));
                    Tabs.get(SeedXrayTab.class).openScreen(GuiThemes.get());
                    log("seed xray tab opened");
                    next(Phase.SHOT_TAB);
                }
            }
            case SHOT_TAB -> {
                if (phaseTicks == 20) shoot("seed-xray-tab");
                if (shotReady()) {
                    int[] tabShot = take();
                    log("seed xray tab: screenshot taken, " + tabShot.length + " pixels");
                    mc.gui.setScreen(null);
                    next(Phase.SHOT_GUI);
                }
            }            case SHOT_GUI -> {
                if (phaseTicks == 2) {
                    log("font in use: " + Config.get().font.get());
                    GuiThemes.get();
                    Tabs.get().getFirst().openScreen(GuiThemes.get());
                }
                if (phaseTicks == 50) shoot("gui-backdrop");
                if (shotReady()) {
                    int[] guiShot = take();
                    log("gui backdrop: pixels that differ from the plain world view: " + diff(guiShot, hudOff, 0.0, 0.0, 1.0, 1.0));
                    log("gui backdrop: corner brightness (top-left, bottom-right) = " + brightness(guiShot, 0.02, 0.02) + ", " + brightness(guiShot, 0.97, 0.97) + " versus the world " + brightness(hudOff, 0.02, 0.02) + ", " + brightness(hudOff, 0.97, 0.97));
                    mc.gui.setScreen(null);
                    next(Phase.NETHER_GO);
                }
            }            case NETHER_GO -> {
                if (mc.getSingleplayerServer() == null) {
                    log("nether: skipped, not a singleplayer world");
                    next(Phase.FINISH);
                    return;
                }
                rememberPlayer();
                runServerCommand("gamemode spectator @a");
                runServerCommand("execute in minecraft:the_nether run tp @a 0 70 0");
                log("nether: teleporting (spectator, so the test cannot hurt the player)");
                next(Phase.NETHER_SIM);
            }
            case NETHER_SIM -> {
                if (PlayerUtils.getDimension() != Dimension.Nether) {
                    if (phaseTicks > 20 * 30) {
                        log("nether: the teleport did not happen");
                        next(Phase.NETHER_BACK);
                    }
                    return;
                }

                if (!module.isActive()) {
                    module.enable();
                    phaseTicks = 0;
                    return;
                }

                SeedXray.HudSnapshot snapshot = module.snapshot();
                if (phaseTicks % 100 == 0) log("nether: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady() + ", queued=" + snapshot.chunksPending());

                if (simulationSettled(snapshot) || phaseTicks >= SIMULATE_TIMEOUT_TICKS) {
                    log("nether: simulation finished: status=" + snapshot.status() + ", chunks=" + snapshot.chunksReady());
                    for (String line : module.groundTruthReport()) log("nether ground truth: " + line);
                    module.refreshNow(); // the simulation can finish before the first periodic refresh
                    log("nether: marks by material=" + module.snapshot().counts());
                    for (String command : new String[]{"ores debris", "ores quarzo"}) {
                        try {
                            Commands.dispatch(command);
                        } catch (Exception e) {
                            log("command ." + command + " threw " + e);
                        }
                    }
                    next(Phase.NETHER_BACK);
                }
            }
            case NETHER_BACK -> {
                module.disable();
                restorePlayer();
                next(Phase.XRAY);
            }
            case XRAY -> checkXray();
            case BASE_FINDER -> {
                if (baseFinderCheck == null) {
                    runServerCommand("gamemode spectator @a");
                    baseFinderCheck = new BaseFinderCheck(this);
                }
                if (!baseFinderCheck.tick()) return;
                restoreBaseFinder();
                restorePlayer();
                next(Phase.FEATURES);
            }
            case FEATURES -> {
                if (featureCheck == null) featureCheck = new FeatureCheck(this);
                if (!featureCheck.tick()) return;
                restorePlayer();
                next(featuresOnly ? Phase.FINISH : Phase.WORLD_CHECKS);
            }
            case WORLD_CHECKS -> {
                checkSeedPerWorld(module);
                checkWorldDataCopy();
                originalStyle = Config.get().style.get();
                originalThemeName = GuiThemes.get().name;
                originalMainMenu = Config.get().mainMenu.get();
                originalGuiScale = mc.options.guiScale().get();
                originalWidth = mc.getWindow().getScreenWidth();
                originalHeight = mc.getWindow().getScreenHeight();
                originalFullscreen = mc.options.fullscreen().get();
                next(Phase.STYLE_GUI);
            }
            case STYLE_GUI -> styleGui();
            case GUI_USE -> {
                if (guiCheck == null) guiCheck = new GuiCheck(this);
                if (!guiCheck.tick()) return;
                checkDiscordWithoutId();
                restoreTheme();
                shotIndex = 0;
                next(Phase.TITLE);
                // Not from inside this tick event: the modules still waiting for it would run with no player
                mc.schedule(() -> mc.disconnectFromWorld(Component.literal("Vitrux self-test")));
            }
            case TITLE -> titleShot();
            case OPTIONS -> options();
            case FINISH -> {
                restore(module);
                log("DONE");
                try {
                    File file = new File(VitruxClient.FOLDER, "selftest.txt");
                    Files.write(file.toPath(), report);
                } catch (IOException e) {
                    VitruxClient.LOG.error("[VITRUX-TEST] could not write the report", e);
                }
                if (exitWhenDone) mc.stop();
                phase = null;
            }
            default -> {
            }
        }
    }

    /** The Vitrux GUI in each style, then with square corners and in black and white. */
    private void styleGui() {
        int styles = VitruxStyle.values().length;
        boolean square = shotIndex == styles, mono = shotIndex == styles + 1;
        VitruxStyle style = shotIndex < styles ? VitruxStyle.values()[shotIndex] : VitruxStyle.Sakura;
        String name = square ? "square" : mono ? "mono" : style.name();

        if (phaseTicks == 100) {
            if (mono) GuiThemes.select("Vitrux Mono");
            Config.get().style.set(style);
            if (square && GuiThemes.get() instanceof VitruxGuiTheme theme) {
                originalCorners = theme.corners.get();
                theme.corners.set(0);
            }
            Tabs.get().getFirst().openScreen(GuiThemes.get());
        }
        if (phaseTicks == 150) shoot("gui-" + name);
        if (!shotReady()) return;

        take();
        if (GuiThemes.get() instanceof VitruxGuiTheme theme) log("style " + name + ": theme " + GuiThemes.get().name + ", accent=" + theme.accentColor.get() + ", slider=" + theme.sliderLeft.get());
        mc.gui.setScreen(null);
        restoreTheme();

        next(++shotIndex < styles + 2 ? Phase.STYLE_GUI : Phase.GUI_USE);
    }

    /** With the application ID taken out the presence must switch itself off. */
    private void checkDiscordWithoutId() {
        DiscordPresence presence = Modules.get().get(DiscordPresence.class);
        if (presence.isActive()) {
            log("discord presence: switched on here, not touched");
            return;
        }

        Setting<?> id = presence.settings.get("application-id");
        String own = (String) id.get();
        id.parse("");
        presence.enable();
        log("discord presence without an ID: active=" + presence.isActive() + " -> " + (presence.isActive() ? "WRONG" : "SWITCHED ITSELF OFF"));
        id.parse(own);
    }

    private boolean onTitleScreen() {
        if (mc.level == null && mc.gui.screen() instanceof TitleScreen) return true;

        if (mc.level == null && ++waitTicks > 200) mc.gui.setScreen(new TitleScreen());
        phaseTicks = 0;
        return false;
    }

    private void titleShot() {
        if (!onTitleScreen()) return;

        TitleShot shot = TITLE_SHOTS.get(shotIndex);
        if (phaseTicks == 10) {
            Config.get().style.set(shot.style());
            Config.get().mainMenu.set(shot.artwork());
            if (shot.width() > 0) mc.getWindow().setWindowed(shot.width(), shot.height());
            mc.options.guiScale().set(shot.guiScale());
        }
        if (phaseTicks == 30) {
            mc.resizeGui();
            mc.gui.setScreen(new TitleScreen());
        }
        if (phaseTicks == 80) shoot("title-" + shot.name());
        if (!shotReady()) return;

        take();
        log("title " + shot.name() + ": window " + shotWidth + "x" + shotHeight + ", GUI scale " + mc.getWindow().getGuiScale() + ", buttons: " + buttonLabels());
        if (++shotIndex < TITLE_SHOTS.size()) next(Phase.TITLE);
        else next(Phase.OPTIONS);
    }

    /**
     * The title screen's Discord button (not pressed: it would open the browser), the options in the style and Vitrux's two
     * buttons there, then the same options with the vanilla look.
     */
    private void options() {
        if (phaseTicks == 10) {
            Config.get().style.set(VitruxStyle.SlateRed);
            Config.get().mainMenu.set(true);
            mc.options.guiScale().set(2);
            mc.resizeGui();
            mc.gui.setScreen(new TitleScreen());
        }
        if (phaseTicks == 30) {
            log("title icon buttons: " + mc.gui.screen().children().stream()
                .filter(child -> child instanceof SpriteIconButton)
                .map(child -> (SpriteIconButton) child)
                .map(button -> "'" + button.getMessage().getString() + "' at " + button.getX() + "," + button.getY())
                .toList());
            mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options));
        }
        if (phaseTicks == 60) shoot("options");
        if (phaseTicks == 80) {
            take();
            VitruxStyle before = Config.get().style.get();
            press("Theme: ");
            log("options theme button: " + before + " -> " + Config.get().style.get() + ", buttons: " + buttonLabels());
        }
        if (phaseTicks == 100) shoot("options-next-style");
        if (phaseTicks == 120) {
            take();
            press("Vitrux GUI");
            log("options GUI button opened " + screenName());
        }
        if (phaseTicks == 160) shoot("options-vitrux-gui");
        if (phaseTicks == 180) {
            take();
            mc.gui.screen().onClose();
        }
        if (phaseTicks == 200) {
            log("closing the GUI returns to " + screenName());
            mc.gui.setScreen(new VideoSettingsScreen(mc.gui.screen(), mc, mc.options));
        }
        if (phaseTicks == 230) shoot("options-video");
        if (phaseTicks == 250) {
            take();
            Config.get().mainMenu.set(false);
            mc.gui.setScreen(new OptionsScreen(new TitleScreen(), mc.options));
        }
        if (phaseTicks == 280) shoot("options-vanilla");
        if (phaseTicks == 300) {
            take();
            Config.get().style.set(VitruxStyle.InkGold);
            Config.get().mainMenu.set(true);
            mc.gui.setScreen(new WidgetGallery());
        }
        if (phaseTicks == 330) shoot("widgets");
        if (phaseTicks == 350) {
            take();
            CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()));
        }
        if (phaseTicks == 450) shoot("create-world");
        if (phaseTicks == 470) {
            take();
            log("tabs photographed on " + screenName());
            next(Phase.FINISH);
        }
    }

    /** One of each widget the style redraws, enabled and not, so that one screenshot shows them all. */
    private static final class WidgetGallery extends Screen {
        private WidgetGallery() {
            super(Component.literal("Vitrux widgets"));
        }

        @Override
        protected void init() {
            int left = width / 2 - 155;
            int right = width / 2 + 5;
            addRenderableWidget(Button.builder(Component.literal("Enabled button"), _ -> {}).bounds(left, 40, 150, 20).build());
            Button disabled = Button.builder(Component.literal("Disabled button"), _ -> {}).bounds(right, 40, 150, 20).build();
            disabled.active = false;
            addRenderableWidget(disabled);

            addRenderableWidget(slider(left, 70, "Label across the handle"));
            AbstractSliderButton off = slider(right, 70, "Disabled slider");
            off.active = false;
            addRenderableWidget(off);

            addRenderableWidget(Checkbox.builder(Component.literal("Ticked"), font).pos(left, 100).selected(true).build());
            addRenderableWidget(Checkbox.builder(Component.literal("Not ticked"), font).pos(right, 100).build());

            LockIconButton locked = new LockIconButton(left, 130, _ -> {});
            locked.setLocked(true);
            addRenderableWidget(locked);
            addRenderableWidget(new LockIconButton(left + 30, 130, _ -> {}));
        }

        private static AbstractSliderButton slider(int x, int y, String label) {
            return new AbstractSliderButton(x, y, 150, 20, Component.literal(label), 0.5) {
                @Override
                protected void updateMessage() {
                }

                @Override
                protected void applyValue() {
                }
            };
        }
    }

    private String screenName() {
        return mc.gui.screen() == null ? "no screen" : mc.gui.screen().getClass().getSimpleName();
    }

    private void restoreRadius(SeedXray module) {
        if (originalRenderDistance == 0) return;

        module.setRadius(originalRadius);
        mc.options.renderDistance().set(originalRenderDistance);
        mc.options.broadcastOptions();
        originalRenderDistance = 0;
    }

    private void rememberPlayer() {
        originalMode = mc.gameMode.getPlayerMode().getName();
        originalX = mc.player.getX();
        originalY = mc.player.getY();
        originalZ = mc.player.getZ();
        originalYaw = mc.player.getYRot();
        originalPitch = mc.player.getXRot();
    }

    private void restorePlayer() {
        var server = mc.getSingleplayerServer();
        boolean back = server != null
            && BenchSnapshot.runAndWait(server, "execute in minecraft:overworld run tp @a " + originalX + " " + originalY + " " + originalZ + " " + originalYaw + " " + originalPitch)
            && BenchSnapshot.runAndWait(server, "gamemode " + originalMode + " @a");
        log("player back in " + originalMode + " in the overworld: " + back + (back ? "" : " (put it back by hand)"));
    }

    /** The block X-ray seen from straight above the same spot: with it on, the ground has to give way to what is under it. */
    private void checkXray() {
        Xray xray = Modules.get().get(Xray.class);

        if (phaseTicks == 1) {
            if (mc.getSingleplayerServer() == null) {
                next(Phase.WORLD_CHECKS);
                return;
            }
            originalMode = mc.gameMode.getPlayerMode().getName();
            originalX = mc.player.getX();
            originalY = mc.player.getY();
            originalZ = mc.player.getZ();
            originalYaw = mc.player.getYRot();
            originalPitch = mc.player.getXRot();
            originalBlockXray = xray.isActive();
            xray.disable();
            Hud.get().active = false;
            runServerCommand("gamemode spectator @a");
            runServerCommand("execute in minecraft:overworld run tp @a 0.5 110 0.5 0 90");
            runServerCommand("weather clear 999999");
            runServerCommand("time set noon");
            xrayOff = null;
        }

        if (phaseTicks >= 200) shoot(xrayOff == null ? "xray-off" : "xray-on");
        if (!shotReady()) return;

        if (xrayOff == null) {
            xrayOff = take();
            xray.enable();
            phaseTicks = 1; // the same wait again, for the chunks to be built anew
            return;
        }

        log("xray: pixels that change when it is switched on, seen from above: " + diff(take(), xrayOff, 0.0, 0.0, 1.0, 1.0));
        if (!originalBlockXray) xray.disable();
        Hud.get().active = true;
        restorePlayer();
        next(Phase.BASE_FINDER);
    }

    private void restoreBaseFinder() {
        if (baseFinderCheck == null) return;

        baseFinderCheck.restore();
        baseFinderCheck = null;
    }

    /** Puts back whatever the test has changed so far. */
    private void restore(SeedXray module) {
        SeedXray.setLocalAutoDetectTest(false);
        restoreBaseFinder();
        restoreRadius(module);
        if (originalPauseOnLostFocus != null) mc.options.pauseOnLostFocus = originalPauseOnLostFocus;
        if (originalMenuWatermark != null) Config.get().menuWatermark.set(originalMenuWatermark);
        if (originalXrayActive != null && module.isActive() != originalXrayActive) module.toggle();
        if (originalHudActive != null) Hud.get().active = originalHudActive;
        Xray xray = Modules.get().get(Xray.class);
        if (originalBlockXray != null && xray.isActive() != originalBlockXray) xray.toggle();

        if (guiCheck != null) guiCheck.restore();
        restoreTheme();

        if (originalStyle != null) {
            Config.get().style.set(originalStyle);
            Config.get().mainMenu.set(originalMainMenu);
            mc.options.guiScale().set(originalGuiScale);
            if (originalFullscreen) mc.getWindow().setFullscreen(true);
            else mc.getWindow().setWindowed(originalWidth, originalHeight);
            mc.resizeGui();
        }

        mc.options.save();
    }

    /** Puts back the corners and the theme that the GUI shots changed. */
    private void restoreTheme() {
        if (originalCorners != null && GuiThemes.get() instanceof VitruxGuiTheme theme) theme.corners.set(originalCorners);
        originalCorners = null;
        if (originalThemeName != null && !GuiThemes.get().name.equals(originalThemeName)) GuiThemes.select(originalThemeName);
    }

    private List<String> buttonLabels() {
        return mc.gui.screen().children().stream()
            .filter(child -> child instanceof Button)
            .map(child -> ((Button) child).getMessage().getString())
            .filter(label -> label.startsWith("Vitrux") || label.startsWith("Theme"))
            .toList();
    }

    private void press(String label) {
        for (var child : List.copyOf(mc.gui.screen().children())) {
            if (child instanceof Button button && button.getMessage().getString().startsWith(label)) {
                button.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
                return;
            }
        }
        log("no button starting with '" + label + "'");
    }

    /** Only the vanilla /seed answer may set the seed: a chat line that merely contains it must not. */
    private void checkSeedAnswer() {
        Component vanilla = Component.translatable("commands.seed.success", ComponentUtils.copyOnClickText("-42"));
        boolean accepted = SeedXray.seedAnswer(vanilla).equals(OptionalLong.of(-42))
            && SeedXray.seedAnswer(Component.literal("Seed: [123]")).equals(OptionalLong.of(123));
        boolean refused = SeedXray.seedAnswer(Component.literal("<Steve> Seed: [123]")).isEmpty()
            && SeedXray.seedAnswer(Component.literal("my seed is [123]")).isEmpty();
        log("seed answer: vanilla accepted=" + accepted + ", chat refused=" + refused);
    }

    /** The tab lists only switched-on materials, and no block is listed twice. */
    private void checkNearest(SeedXray module) {
        List<SeedXray.NearbyOre> shown = module.nearestShown(500);
        List<SeedXray.NearbyOre> every = module.nearest(null, 500);
        boolean onlyShown = shown.stream().allMatch(ore -> module.isMaterialEnabled(ore.category()));
        boolean unique = every.stream().map(SeedXray.NearbyOre::pos).distinct().count() == every.size();
        log("nearest: " + shown.size() + " of switched-on materials only=" + onlyShown + ", " + every.size() + " of all without repeats=" + unique);
    }

    /** A mined ore must leave the marks at the next refresh, without waiting for the chunk's turn to be checked. */
    private void checkMinedMark(SeedXray module) {
        SeedXray.NearbyOre ore = module.nearestShown(500).stream().filter(found -> !found.visible()).findFirst().orElse(null);
        if (ore == null) {
            log("mined ore: no hidden ore to mine");
            return;
        }

        module.refreshNow();
        int before = module.snapshot().counts().getOrDefault(ore.category(), 0);
        BlockState original = mc.level.getBlockState(ore.pos());
        mc.level.setBlock(ore.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        module.refreshNow();
        int after = module.snapshot().counts().getOrDefault(ore.category(), 0);
        mc.level.setBlock(ore.pos(), original, Block.UPDATE_ALL);
        log("mined ore: " + before + " marks before, " + after + " after -> " + (after < before ? "MARK GONE" : "STILL MARKED"));
    }

    /** Worlds that shared the "minecraft" files get a copy each; own files, originals and later worlds are left alone. */
    private void checkWorldDataCopy() {
        try {
            Path root = Files.createTempDirectory("vitrux-world-data");
            Path client = root.resolve("client");
            Path saves = root.resolve("saves");
            Files.createDirectories(saves.resolve("First World"));
            Files.createDirectories(saves.resolve("Second"));
            Path waypoints = Files.createDirectories(client.resolve("waypoints"));
            Path stashes = Files.createDirectories(client.resolve("stashes").resolve("minecraft"));
            Files.writeString(waypoints.resolve("minecraft.nbt"), "shared");
            Files.writeString(waypoints.resolve("Second.nbt"), "own");
            Files.writeString(stashes.resolve("stashes.json"), "[]");
            Path profile = Files.createDirectories(client.resolve("profiles").resolve("pvp"));
            Files.writeString(profile.resolve("minecraft.nbt"), "profile");

            SharedWorldData.copyToWorlds(client, saves);
            Files.createDirectories(saves.resolve("Later"));
            SharedWorldData.copyToWorlds(client, saves);

            boolean copied = Files.readString(waypoints.resolve("First_World.nbt")).equals("shared")
                && Files.exists(client.resolve("stashes").resolve("First_World").resolve("stashes.json"))
                && Files.readString(profile.resolve("First_World.nbt")).equals("profile");
            boolean kept = Files.readString(waypoints.resolve("Second.nbt")).equals("own")
                && Files.readString(waypoints.resolve("minecraft.nbt")).equals("shared");
            boolean laterEmpty = !Files.exists(waypoints.resolve("Later.nbt"));
            log("world data: copied=" + copied + ", own and shared files kept=" + kept + ", later world empty=" + laterEmpty);

            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        } catch (IOException e) {
            log("world data: check threw " + e);
        }
    }

    /** Cost of the marks with every material at the largest radius: reading all blocks at once, against a normal refresh. */
    private void measureRefresh(SeedXray module) {
        List<OreCategory> switchedOn = Arrays.stream(OreCategory.values()).filter(module::isMaterialEnabled).toList();
        module.applyPreset(OreFilter.ALL);
        module.forgetChecksForTest();
        long start = System.nanoTime();
        module.refreshNow();
        long full = System.nanoTime() - start;
        start = System.nanoTime();
        for (int i = 0; i < 10; i++) module.refreshNow();
        long normal = (System.nanoTime() - start) / 10;
        int marks = module.snapshot().counts().values().stream().mapToInt(Integer::intValue).sum();
        log("radius " + SeedXray.MAX_RADIUS + ", every material: chunks=" + module.snapshot().chunksReady() + ", marks=" + marks
            + ", refresh reading every block=" + full / 1_000_000 + " ms, normal refresh=" + normal / 1_000_000 + " ms, block checks per tick about " + full / 20 / 100_000 / 10.0 + " ms");
        for (OreCategory category : OreCategory.values()) module.setMaterialEnabled(category, switchedOn.contains(category));
    }

    /** The setting holds another world's seed: activating the module must put this world's own seed back. */
    private void checkSeedPerWorld(SeedXray module) {
        boolean wasActive = module.isActive();
        if (wasActive) module.disable();
        module.enable();
        String own = module.seedText();
        module.disable();
        module.holdForeignSeedForTest("12345");
        log("name of this world: " + Utils.getWorldName());
        module.enable();
        log("seed per world: own='" + own + "', after another world='" + module.seedText() + "' -> " + (own.equals(module.seedText()) ? "RESTORED" : "WRONG"));
        checkOldConfig(module);
        checkOldSharedSeed(module);
        if (!wasActive) module.disable();
    }

    /** The seed builds up to 1.0.1 shared between all singleplayer worlds goes only to the world it belongs to. */
    private void checkOldSharedSeed(SeedXray module) {
        if (mc.getSingleplayerServer() == null) return;

        CompoundTag saved = module.toTag();
        module.disable();
        String real = Long.toString(mc.getSingleplayerServer().overworld().getSeed());
        for (String shared : new String[]{real, "12345"}) {
            CompoundTag old = module.toTag();
            CompoundTag seeds = new CompoundTag();
            seeds.putString("minecraft", shared);
            old.put("serverSeeds", seeds);
            old.putString("seedWorld", "minecraft");
            module.fromTag(old);
            String expected = shared.equals(real) ? real : "";
            log("seed shared by older builds, " + (shared.equals(real) ? "of this world" : "of another") + ": here='" + module.seedText() + "' -> " + (module.seedText().equals(expected) ? "RIGHT" : "WRONG"));
        }
        module.fromTag(saved);
        module.enable();
    }

    /** A config without the world of the seed, whose seed is saved for another world, must not hand it to this one. */
    private void checkOldConfig(SeedXray module) {
        CompoundTag saved = module.toTag();
        module.disable();
        String own = module.seedText();
        module.holdForeignSeedForTest("12345");
        CompoundTag old = module.toTag();
        old.remove("seedWorld");
        CompoundTag seeds = new CompoundTag();
        seeds.putString("selftest-old-world", "12345");
        old.put("serverSeeds", seeds);
        module.fromTag(old);
        module.enable();
        String after = module.seedText();
        log("config from an older build: seed here after loading='" + after + "' -> " + (after.equals("12345") ? "WRONG" : "KEPT TO ITS WORLD"));
        module.disable();
        module.fromTag(saved);
        log("config restored: seed='" + module.seedText() + "', was '" + own + "'");
    }

    private int originalRadius;
    private int originalRenderDistance;
    private int idleSince;
    private String originalMode = "survival";
    private double originalX;
    private double originalY;
    private double originalZ;
    private float originalYaw;
    private float originalPitch;

    void runServerCommand(String command) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
    }
    private int brightness(int[] shot, double fx, double fy) {
        // -1 when there is no shot, or the window changed size since it was taken
        if (shot.length == 0 || shot.length != shotWidth * shotHeight) return -1;
        int x = (int) (shotWidth * fx);
        int y = (int) (shotHeight * fy);
        int p = shot[y * shotWidth + x];
        return (((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255)) / 3;
    }
    /** Chunks can still arrive after the first ones are simulated: the comparison waits until their number stops growing. */
    private boolean simulationSettled(SeedXray.HudSnapshot snapshot) {
        if (snapshot.chunksPending() > 0 || snapshot.chunksReady() != chunksSimulated) {
            chunksSimulated = snapshot.chunksReady();
            idleSince = phaseTicks;
        }
        return snapshot.chunksReady() >= 60 && phaseTicks - idleSince >= 100;
    }

    private void next(Phase newPhase) {
        phase = newPhase;
        phaseTicks = 0;
        chunksSimulated = -1;
        lastShot = null;
        shotRequested = false;
    }

    void shoot(String name) {
        if (shotRequested) return;
        shotRequested = true;
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (NativeImage copy = image) {
                shotWidth = copy.getWidth();
                shotHeight = copy.getHeight();
                File dir = new File(VitruxClient.FOLDER, "selftest");
                dir.mkdirs();
                copy.writeToFile(new File(dir, name + ".png"));
                lastShot = copy.makePixelArray();
            } catch (IOException e) {
                VitruxClient.LOG.error("[VITRUX-TEST] screenshot failed", e);
                lastShot = new int[0];
            }
        });
    }

    boolean shotReady() {
        return lastShot != null;
    }

    int[] take() {
        int[] shot = lastShot;
        lastShot = null;
        shotRequested = false;
        return shot == null ? new int[0] : shot;
    }

    /** Counts pixels that differ noticeably between two shots inside a region given as fractions of the width and height. */
    private String diff(int[] a, int[] b, double x0, double y0, double x1, double y1) {
        if (a.length == 0 || a.length != b.length) return "no data";

        int w = shotWidth;
        int h = shotHeight;
        int changed = 0;
        int total = 0;
        for (int y = (int) (h * y0); y < (int) (h * y1); y++) {
            for (int x = (int) (w * x0); x < (int) (w * x1); x++) {
                int i = y * w + x;
                int pa = a[i];
                int pb = b[i];
                int delta = Math.abs(((pa >> 16) & 255) - ((pb >> 16) & 255)) + Math.abs(((pa >> 8) & 255) - ((pb >> 8) & 255)) + Math.abs((pa & 255) - (pb & 255));
                total++;
                if (delta > 12) changed++;
            }
        }
        return "%d of %d (%.2f%%) -> %s".formatted(changed, total, total == 0 ? 0.0 : 100.0 * changed / total, changed > total / 200 ? "DRAWS" : "NOTHING VISIBLE");
    }
}
