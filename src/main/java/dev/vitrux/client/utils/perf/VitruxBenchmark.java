/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.perf;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.game.GameLeftEvent;
import dev.vitrux.client.events.render.Render3DEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.ESP;
import dev.vitrux.client.systems.modules.render.Nametags;
import dev.vitrux.client.systems.modules.render.StorageESP;
import dev.vitrux.client.systems.modules.render.Tracers;
import dev.vitrux.client.systems.modules.render.TunnelESP;
import dev.vitrux.client.systems.modules.render.VoidESP;
import dev.vitrux.client.systems.modules.render.Xray;
import dev.vitrux.client.systems.modules.render.seedxray.SeedXray;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.server.MinecraftServer;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Measures frame rates in the same scene every time, only when the file {@code vitrux-client/run-benchmark} exists at start.
 * Start the game with a singleplayer world: the player is put in spectator mode above one spot and turns once around during
 * every run, with vertical sync and the frame limit off. In the flight scenarios the player flies the same straight line
 * every run instead, after one pass that is not counted and generates the terrain. Each scenario is measured three times and
 * the median reported, in
 * {@code vitrux-client/bench}. Settings, modules and the player are put back afterwards, or at the next start if the game
 * died in the middle; the world is left in clear weather, around noon.
 */
public final class VitruxBenchmark {
    private record Scenario(String name, int renderDistance, List<Class<? extends Module>> modules, boolean flight) {
    }

    private static final List<Class<? extends Module>> HEAVY = List.of(SeedXray.class, ESP.class, Tracers.class, Nametags.class, StorageESP.class);
    private static final List<Class<? extends Module>> SCANNING = List.of(SeedXray.class, StorageESP.class, TunnelESP.class, VoidESP.class);

    private static final List<Scenario> SCENARIOS = List.of(
        new Scenario("modules off", 12, List.of(), false),
        new Scenario("heavy modules", 12, HEAVY, false),
        new Scenario("xray", 12, List.of(Xray.class), false),
        new Scenario("flight, modules off", 12, List.of(), true),
        new Scenario("flight, scanning modules", 12, SCANNING, true),
        new Scenario("modules off", 32, List.of(), false),
        new Scenario("heavy modules", 32, HEAVY, false)
    );

    private static final int RUNS = 3;
    private static final int FIRST_WARMUP_TICKS = 20 * 30;
    private static final int WARMUP_TICKS = 20 * 10;
    private static final int MEASURE_TICKS = 20 * 45;
    private static final long TURN_NANOS = MEASURE_TICKS * 50_000_000L;
    private static final float SPOT_X = 0.5f, SPOT_Y = 140, SPOT_Z = 0.5f, PITCH = 20;
    private static final double FLIGHT_BLOCKS_PER_TICK = 1.5;
    private static final float FLIGHT_YAW = -90; // towards positive x

    private final FrameTimes frames = new FrameTimes(1 << 19);
    private final List<FrameTimes.Summary> runs = new ArrayList<>();
    private final List<String> csv = new ArrayList<>();
    private final List<String> report = new ArrayList<>();
    private final boolean exitWhenDone;

    private boolean started;
    private boolean finished;
    private boolean measuring;
    private boolean rehearsed;
    private long measureStart;
    private int scenario;
    private int ticks;
    private BenchSnapshot saved;

    private VitruxBenchmark(boolean exitWhenDone) {
        this.exitWhenDone = exitWhenDone;
    }

    public static void installIfRequested() {
        BenchSnapshot.recover();

        File flag = new File(VitruxClient.FOLDER, "run-benchmark");
        if (!flag.exists()) return;

        boolean exit = false;
        try {
            exit = Files.readString(flag.toPath()).contains("exit");
        } catch (IOException e) {
            VitruxClient.LOG.warn("[VITRUX-BENCH] could not read the flag file", e);
        }
        flag.delete();
        VitruxClient.EVENT_BUS.subscribe(new VitruxBenchmark(exit));
        VitruxClient.LOG.info("[VITRUX-BENCH] installed");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (finished || mc.level == null || mc.player == null) return;
        ticks++;

        if (!started) {
            if (ticks < 100) return;
            if (mc.getSingleplayerServer() == null) {
                log("not a singleplayer world, nothing measured");
                finish();
                return;
            }
            if (BenchSnapshot.waitingWorld() != null) {
                log("the player of an interrupted measurement is still to be put back: open the world '" + BenchSnapshot.waitingWorld()
                    + "' first, or delete vitrux-client/bench-restore.properties");
                finish();
                return;
            }
            begin();
            return;
        }

        int warmup = runs.isEmpty() ? FIRST_WARMUP_TICKS : WARMUP_TICKS;

        // A screen over the game changes what is drawn, and Minecraft slows a window that is minimised or has lost
        // exclusive fullscreen: start the run again afterwards
        if (mc.gui.screen() != null || mc.getFramerateLimitTracker().getThrottleReason() != FramerateLimitTracker.FramerateThrottleReason.NONE) {
            if (measuring) log("run interrupted by a screen or a slowed window, it starts again");
            measuring = false;
            ticks = 0;
            returnToSpot();
            return;
        }

        if (!measuring && ticks >= warmup) {
            frames.clear();
            measureStart = System.nanoTime();
            measuring = true;
            ticks = 0;
        } else if (measuring && ticks >= MEASURE_TICKS) {
            measuring = false;
            ticks = 0;
            endRun();
        } else if (measuring && SCENARIOS.get(scenario).flight()) {
            mc.player.setDeltaMovement(0, 0, 0);
            mc.player.setPos(mc.player.getX() + FLIGHT_BLOCKS_PER_TICK, SPOT_Y, SPOT_Z);
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!started || finished) return;

        long now = System.nanoTime();
        float turned = measuring ? (float) (360.0 * Math.min(now - measureStart, TURN_NANOS) / TURN_NANOS) : 0;
        mc.player.setYRot(SCENARIOS.get(scenario).flight() ? FLIGHT_YAW : turned);
        mc.player.setXRot(PITCH);
        if (measuring) frames.frame(now);
    }

    /** Before the systems save and the modules let go, so that they see everything as it was. */
    @EventHandler(priority = EventPriority.HIGHEST)
    private void onLeft(GameLeftEvent event) {
        if (finished) return;

        log("stopped: the world was left before the end");
        restore();
        write();
        finished = true;
    }

    private void begin() {
        saved = BenchSnapshot.capture();
        started = true;

        mc.options.pauseOnLostFocus = false;
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260); // the top of the slider: unlimited
        mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
        command("gamemode spectator @a");
        returnToSpot();
        command("weather clear 999999");

        log("Minecraft " + SharedConstants.getCurrentVersion().name() + ", Java " + System.getProperty("java.version")
            + ", window " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", mods: " + mods());
        log("each run: " + MEASURE_TICKS / 20 + " s, one turn or one flight; vertical sync and frame limit off");
        csv.add("scenario,render_distance,run,frames,average_fps,low_1_fps,low_01_fps,p99_ms,worst_ms");
        prepareScenario();
    }

    private void prepareScenario() {
        Scenario current = SCENARIOS.get(scenario);
        mc.options.renderDistance().set(current.renderDistance());
        mc.options.broadcastOptions();
        for (Module module : List.copyOf(Modules.get().getActive())) module.disable();
        for (Class<? extends Module> type : current.modules()) Modules.get().get(type).enable();
        Hud.get().active = !current.modules().isEmpty();
        returnToSpot();
        command("time set noon");
        runs.clear();
        rehearsed = false;
        ticks = 0;
    }

    private void endRun() {
        Scenario current = SCENARIOS.get(scenario);
        returnToSpot();
        if (current.flight() && !rehearsed) {
            rehearsed = true;
            return;
        }
        FrameTimes.Summary run = frames.summary();
        runs.add(run);
        csv.add(String.format(Locale.ROOT, "%s,%d,%d,%d,%.1f,%.1f,%.1f,%.2f,%.2f", current.name(), current.renderDistance(), runs.size(),
            run.frames(), run.averageFps(), run.low1Fps(), run.low01Fps(), run.p99Millis(), run.worstMillis()));
        log(current.name() + " at " + current.renderDistance() + " chunks, run " + runs.size() + ": " + line(run.averageFps(), run.low1Fps(), run.low01Fps(), run.p99Millis()));
        if (runs.size() < RUNS) {
            command("time set noon"); // every run in the same light
            return;
        }

        log("MEDIAN " + current.name() + " at " + current.renderDistance() + " chunks: " + line(median(FrameTimes.Summary::averageFps),
            median(FrameTimes.Summary::low1Fps), median(FrameTimes.Summary::low01Fps), median(FrameTimes.Summary::p99Millis)));
        if (++scenario < SCENARIOS.size()) prepareScenario();
        else finish();
    }

    private void returnToSpot() {
        command("execute in minecraft:overworld run tp @a " + SPOT_X + " " + SPOT_Y + " " + SPOT_Z + " 0 " + PITCH);
    }

    private static String line(double average, double low1, double low01, double p99) {
        return String.format(Locale.ROOT, "average %.0f fps, 1%% low %.0f, 0.1%% low %.0f, 99th percentile frame %.2f ms", average, low1, low01, p99);
    }

    private double median(ToDoubleFunction<FrameTimes.Summary> value) {
        return runs.stream().sorted(Comparator.comparingDouble(value)).map(value::applyAsDouble).toList().get(runs.size() / 2);
    }

    private static String mods() {
        return String.join(" ", FabricLoader.getInstance().getAllMods().stream()
            .filter(mod -> mod.getContainingMod().isEmpty())
            .map(mod -> mod.getMetadata().getId() + "-" + mod.getMetadata().getVersion().getFriendlyString())
            .sorted()
            .toList());
    }

    private void finish() {
        restore();
        log("DONE");
        write();
        finished = true;
        if (exitWhenDone) mc.stop();
    }

    private void restore() {
        if (saved == null) return;

        saved.restoreSettings();
        if (saved.restorePlayer()) BenchSnapshot.delete();
        else saved.awaitPlayer();
        saved = null;
    }

    private void command(String command) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) BenchSnapshot.runAndWait(server, command);
    }

    private void log(String line) {
        report.add(line);
        VitruxClient.LOG.info("[VITRUX-BENCH] {}", line);
    }

    private void write() {
        try {
            File folder = new File(VitruxClient.FOLDER, "bench");
            folder.mkdirs();
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            Files.write(new File(folder, stamp + ".csv").toPath(), csv);
            Files.write(new File(folder, stamp + ".txt").toPath(), report);
            Files.write(new File(folder, "last.txt").toPath(), report);
        } catch (IOException e) {
            VitruxClient.LOG.error("[VITRUX-BENCH] could not write the results", e);
        }
    }
}
