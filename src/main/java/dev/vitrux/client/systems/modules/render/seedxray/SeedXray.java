/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.game.GameJoinedEvent;
import dev.vitrux.client.events.game.GameLeftEvent;
import dev.vitrux.client.events.game.ReceiveMessageEvent;
import dev.vitrux.client.events.render.Render3DEvent;
import dev.vitrux.client.events.world.BlockUpdateEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.renderer.ShapeMode;
import dev.vitrux.client.settings.BoolSetting;
import dev.vitrux.client.settings.ColorSetting;
import dev.vitrux.client.settings.DoubleSetting;
import dev.vitrux.client.settings.EnumSetting;
import dev.vitrux.client.settings.IntSetting;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.settings.SettingGroup;
import dev.vitrux.client.settings.StringSetting;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.render.seedxray.crack.SeedCracker;
import dev.vitrux.client.systems.modules.render.seedxray.crack.SightingBook;
import dev.vitrux.client.systems.modules.render.seedxray.crack.StructureSighting;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.player.ChatUtils;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.render.NametagUtils;
import dev.vitrux.client.utils.render.RenderUtils;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;
import dev.vitrux.client.utils.world.Dimension;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Marks ores that the world seed says are there, whether or not the server sends them. Servers with anti-xray never
 * send the real blocks of hidden ores, so no change to rendering can reveal them; this module instead replays vanilla
 * ore generation locally ({@link OreSimulator}) and draws the result.
 */
public class SeedXray extends Module {
    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 16;
    private static final int MAX_QUEUED_CHUNKS = 24;
    private static final int SCAN_INTERVAL_TICKS = 4;
    private static final int REFRESH_INTERVAL_TICKS = 20;
    private static final int MAX_CHUNK_ATTEMPTS = 3;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");
    private final SettingGroup sgMaterials = settings.createGroup("Materials");
    private final SettingGroup sgStyles = settings.createGroup("Styles");

    private boolean applyingStoredSeed;

    private final Setting<String> seed = sgGeneral.add(new StringSetting.Builder()
        .name("seed")
        .description("World seed of the current server: a number, or text (hashed like the world creation screen does). Remembered per server.")
        .defaultValue("")
        .onChanged(value -> {
            if (!applyingStoredSeed) rememberSeed(value);
        })
        .build()
    );

    private final Setting<Boolean> useSingleplayerSeed = sgGeneral.add(new BoolSetting.Builder()
        .name("use-singleplayer-seed")
        .description("In singleplayer, read the real seed from the integrated server. Also the way to check the module against the real world.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> autoDetect = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-detect-seed")
        .description("On servers, find the seed automatically: seeds you already know, numbers seen in chat, the server's /seed answer, and a search of every 32-bit seed against the hash the server sends.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> trySeedCommand = sgGeneral.add(new BoolSetting.Builder()
        .name("try-seed-command")
        .description("Sends /seed once per join when the seed is still unknown. Only works where the server lets you use it.")
        .defaultValue(true)
        .visible(autoDetect::get)
        .build()
    );

    private final Setting<Boolean> deepSearch = sgGeneral.add(new BoolSetting.Builder()
        .name("deep-search")
        .description("Checks every 32-bit seed against the server's seed hash in the background. Finds seeds typed as text and short numeric seeds, never a random 64-bit seed.")
        .defaultValue(true)
        .visible(autoDetect::get)
        .build()
    );

    private final Setting<Boolean> crackLongSeed = sgGeneral.add(new BoolSetting.Builder()
        .name("crack-long-seed")
        .description("When the seed is a long random one, finds it from desert pyramids and swamp huts you come across. Needs at least 4 of them and a server that sends its seed hash.")
        .defaultValue(true)
        .visible(autoDetect::get)
        .build()
    );

    private final Setting<Integer> searchThreads = sgGeneral.add(new IntSetting.Builder()
        .name("search-threads")
        .description("Threads used by the deep search and the long seed crack.")
        .defaultValue(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)))
        .range(1, 8)
        .sliderRange(1, 8)
        .visible(() -> autoDetect.get() && (deepSearch.get() || crackLongSeed.get()))
        .build()
    );

    private final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("radius")
        .description("Chunk radius around you that is simulated and drawn.")
        .defaultValue(6)
        .range(MIN_RADIUS, MAX_RADIUS)
        .sliderRange(MIN_RADIUS, MAX_RADIUS)
        .build()
    );

    private final Setting<Integer> verticalRange = sgGeneral.add(new IntSetting.Builder()
        .name("vertical-range")
        .description("Only draw ores this many blocks above or below you. 0 means unlimited.")
        .defaultValue(0)
        .min(0)
        .sliderMax(320)
        .build()
    );

    private final Setting<Integer> maxMarks = sgGeneral.add(new IntSetting.Builder()
        .name("max-marks")
        .description("Most ores drawn at once, nearest first.")
        .defaultValue(2500)
        .range(100, 20000)
        .sliderRange(100, 10000)
        .build()
    );

    private final Setting<Boolean> proximityAlert = sgGeneral.add(new BoolSetting.Builder()
        .name("proximity-alert")
        .description("Tells you in chat when a hidden diamond, emerald or ancient debris is within the alert distance. Each ore is announced once.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> alertDistance = sgGeneral.add(new IntSetting.Builder()
        .name("alert-distance")
        .description("Distance in blocks for the proximity alert.")
        .defaultValue(24)
        .range(4, 128)
        .sliderRange(4, 64)
        .visible(proximityAlert::get)
        .build()
    );

    private final Setting<Boolean> showVisible = sgGeneral.add(new BoolSetting.Builder()
        .name("show-visible")
        .description("Also mark predicted ores that the client already shows as that ore. Off keeps only the hidden ones.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> simulateVeins = sgGeneral.add(new BoolSetting.Builder()
        .name("simulate-veins")
        .description("Overworld only: also run the game's terrain pass to find the large copper and iron veins. Costs more CPU per chunk.")
        .defaultValue(true)
        .onChanged(_ -> {
            if (isActive()) reset();
        })
        .build()
    );

    private final Setting<Integer> fillOpacity = sgRender.add(new IntSetting.Builder()
        .name("fill-opacity")
        .description("Opacity of the filled sides.")
        .defaultValue(45)
        .range(0, 255)
        .sliderRange(0, 255)
        .build()
    );

    private final Setting<Boolean> tracers = sgRender.add(new BoolSetting.Builder()
        .name("tracers")
        .description("Draw a line from the crosshair to every mark of every material. A material can also have its own tracer in the Styles group.")
        .defaultValue(false)
        .build()
    );

    private final Map<OreCategory, Setting<Boolean>> materialEnabled = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Setting<SettingColor>> materialColor = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Setting<ShapeMode>> materialShape = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Setting<Double>> materialSize = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Setting<Boolean>> materialTracer = new EnumMap<>(OreCategory.class);

    // Effective look of each material, rebuilt with the marks so rendering does no settings lookups.
    private final Map<OreCategory, ShapeMode> shapes = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Double> sizes = new EnumMap<>(OreCategory.class);
    private final Map<OreCategory, Boolean> tracerFlags = new EnumMap<>(OreCategory.class);

    private record Mark(BlockPos pos, OreCategory category, boolean visible, double distanceSq) {
    }

    /** A predicted ore whose block was still solid when last looked at; {@code visible} as in {@link #isShownByTheGame}. */
    private record Standing(BlockPos pos, OreCategory category, boolean visible) {
    }

    /** What the simulation of one chunk found. */
    private static final class ChunkResult {
        private final List<OreHit> hits;
        private final SeedTools.Calibration calibration;
        /** The hits as last checked against the client's blocks; main thread only. */
        private @Nullable List<Standing> standing;

        private ChunkResult(List<OreHit> hits, SeedTools.Calibration calibration) {
            this.hits = hits;
            this.calibration = calibration;
        }
    }

    /** Everything simulated since the last reset. A reset starts a new one, so a task left over from before writes where nobody reads. */
    private static final class Simulation {
        private final Map<Long, ChunkResult> results = new ConcurrentHashMap<>();
        private final Set<Long> pending = ConcurrentHashMap.newKeySet();
        private final Map<Long, Integer> failures = new ConcurrentHashMap<>();
        private volatile @Nullable String lastError;
        /** Built by the first task; only the worker thread that runs these tasks uses it. */
        private @Nullable OreSimulator simulator;
    }

    private final Map<String, String> serverSeeds = new HashMap<>();
    private final SearchedHashes searchedHashes = new SearchedHashes();
    /** Structures seen for the long seed crack, per seed hash, kept between games; the most recently used last. */
    private final LinkedHashMap<Long, SightingBook> sightingsByHash = new LinkedHashMap<>(16, 0.75f, true);
    private static final int MAX_SIGHTING_WORLDS = 8;
    /** The book of the world joined last. */
    private SightingBook sightings = new SightingBook();
    private final StructureScanner structureScanner = new StructureScanner();
    /** The world or server the text in the seed setting belongs to; empty when it was typed outside any world. */
    private String seedWorld = "";
    /** Set by a config from a build older than 1.0.0, which did not record which world its seed came from. */
    private boolean seedWorldUnrecorded;

    private volatile Simulation simulation = new Simulation();
    private final ArrayDeque<Long> recheck = new ArrayDeque<>();
    private @Nullable ExecutorService worker;

    private @Nullable ClientLevel activeLevel;
    private @Nullable Dimension activeDimension;
    private OptionalLong activeSeed = OptionalLong.empty();
    private volatile List<Mark> marks = List.of();

    private static final int FIRST_CHECKS_PER_REFRESH = 32;
    private static final long INFO_NANOS = 100_000_000L;
    private @Nullable String infoText;
    private long infoTime;
    private long hashedSeed, seedHash;
    private boolean seedHashed;
    private volatile Map<OreCategory, Integer> counts = Map.of();
    private volatile @Nullable Mark nearest;
    private final Map<OreCategory, Color[]> palette = new EnumMap<>(OreCategory.class);
    /**
     * The blocks marked in the refresh under way, as veins of neighbouring chunks can claim the same one. Kept between
     * refreshes: growing a new one each time costs more than the rest of the counting.
     */
    private final LongOpenHashSet taken = new LongOpenHashSet();
    private int tickCounter;
    private boolean warnedNoSeed;
    private boolean hintShown;

    public SeedXray() {
        super(Categories.XRay, "seed-xray", "Marks ores predicted from the world seed. Works on servers whose anti-xray hides ores from the client.", "ore-sim", "seed-esp");

        for (OreCategory category : OreCategory.values()) {
            boolean defaultOn = category == OreCategory.DIAMOND || category == OreCategory.EMERALD || category == OreCategory.ANCIENT_DEBRIS
                || category == OreCategory.GOLD || category == OreCategory.LAPIS || category == OreCategory.REDSTONE || category == OreCategory.NETHER_GOLD;

            materialEnabled.put(category, sgMaterials.add(new BoolSetting.Builder()
                .name(category.settingName)
                .description("Mark " + category.title + ".")
                .defaultValue(defaultOn)
                .build()
            ));

            materialColor.put(category, sgMaterials.add(new ColorSetting.Builder()
                .name(category.settingName + "-color")
                .description("Colour of " + category.title + " marks.")
                .defaultValue(new SettingColor((category.rgb >> 16) & 0xFF, (category.rgb >> 8) & 0xFF, category.rgb & 0xFF, 255))
                .swatch(category.texture())
                .build()
            ));

            // The rarer the material, the bigger and louder its mark: common ores are small outlines, rare ones solid and large.
            boolean common = category == OreCategory.COAL || category == OreCategory.IRON || category == OreCategory.COPPER || category == OreCategory.NETHER_QUARTZ;
            boolean rare = category == OreCategory.DIAMOND || category == OreCategory.EMERALD || category == OreCategory.ANCIENT_DEBRIS;

            materialShape.put(category, sgStyles.add(new EnumSetting.Builder<ShapeMode>()
                .name(category.settingName + "-style")
                .description("How " + category.title + " marks are drawn.")
                .defaultValue(common ? ShapeMode.Lines : ShapeMode.Both)
                .build()
            ));

            materialSize.put(category, sgStyles.add(new DoubleSetting.Builder()
                .name(category.settingName + "-size")
                .description("Size of a " + category.title + " mark, 1 is one block.")
                .defaultValue(rare ? 1.15 : common ? 0.55 : 0.8)
                .range(0.2, 1.6)
                .sliderRange(0.2, 1.6)
                .build()
            ));

            materialTracer.put(category, sgStyles.add(new BoolSetting.Builder()
                .name(category.settingName + "-tracer")
                .description("Draw a line to every " + category.title + " mark.")
                .defaultValue(category == OreCategory.ANCIENT_DEBRIS)
                .build()
            ));
        }

        VitruxClient.EVENT_BUS.subscribe(new StaticListener());
    }

    /** Listens even while the module is off, so the seed shown and edited is always the one of the world you are in. */
    private class StaticListener {
        @EventHandler
        private void onGameJoined(GameJoinedEvent event) {
            loadSeedForWorld();
        }
    }

    // Lifecycle

    @Override
    public void onActivate() {
        // This also runs on every join with the module left on: once a game is enough
        if (!hintShown) info("Seed XRay is on. Press Right Shift and open the Seed XRay tab to set the seed and choose which ores to show.");
        hintShown = true;
        worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "Vitrux SeedXray");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 2); // the game's frames come first
            return thread;
        });
        warnedNoSeed = false;
        loadSeedForWorld();
        reset();
    }

    @Override
    public void onDeactivate() {
        reset();
        if (worker != null) worker.shutdownNow();
        worker = null;
        activeLevel = null;
        activeDimension = null;
        activeSeed = OptionalLong.empty();
        detectionWorld = null;
        resetAutoDetect();
    }

    private void reset() {
        simulation = new Simulation();
        recheck.clear();
        marks = List.of();
        counts = Map.of();
        infoText = null;
        nearest = null;
        alerted.clear();
        taken.clear();
        taken.trim();
        tickCounter = 0;
    }

    // Per-server seed memory

    private void rememberSeed(String value) {
        seedWorldUnrecorded = false;
        seedWorld = Utils.canUpdate() ? Utils.getDistinctWorldName() : "";
        if (seedWorld.isEmpty()) return;

        if (value.isBlank()) serverSeeds.remove(seedWorld);
        else serverSeeds.put(seedWorld, value.trim());
    }

    /**
     * Puts in the seed setting the seed of the current world. A seed typed outside any world is kept and becomes this
     * world's seed. Runs on every join and on activation.
     */
    private void loadSeedForWorld() {
        if (!Utils.canUpdate()) return;
        if (seedWorldUnrecorded) recoverSeedWorld();

        String key = Utils.getDistinctWorldName();
        if (key.equals(seedWorld)) return;

        if (seedWorld.isEmpty() && !seed.get().isBlank()) {
            if (!key.isEmpty()) serverSeeds.put(key, seed.get().trim());
        } else {
            setSeedWithoutRemembering(serverSeeds.containsKey(key) ? serverSeeds.get(key) : takeOldSharedSeed(key));
        }
        seedWorld = key;
    }

    /**
     * Older builds kept one seed for several worlds: all singleplayer worlds under "minecraft" up to 1.0.1, all Realms
     * under "realms" up to 1.0.3. It moves to the world whose seed hash it matches.
     */
    private String takeOldSharedSeed(String key) {
        String shared = mc.isLocalServer() ? "minecraft" : key.startsWith("realms/") ? "realms" : "";
        String stored = serverSeeds.getOrDefault(shared, "");
        OptionalLong parsed = SeedTools.parseSeed(stored);
        if (parsed.isEmpty() || !SeedFinder.matches(parsed.getAsLong(), serverSeedHash(mc.level))) return "";

        serverSeeds.remove(shared);
        serverSeeds.put(key, stored);
        return stored;
    }

    /** A seed already saved for a world came from there, not from whichever world is joined first. */
    private void recoverSeedWorld() {
        String loaded = seed.get().trim();
        serverSeeds.forEach((world, stored) -> {
            if (stored.equals(loaded)) seedWorld = world;
        });
        seedWorldUnrecorded = false;
    }

    private void setSeedWithoutRemembering(String value) {
        applyingStoredSeed = true;
        try {
            seed.set(value);
        } finally {
            applyingStoredSeed = false;
        }
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = super.toTag();
        if (tag == null) return null;

        CompoundTag seeds = new CompoundTag();
        serverSeeds.forEach(seeds::putString);
        tag.put("serverSeeds", seeds);
        tag.putLongArray("searchedHashes", searchedHashes.toArray());
        CompoundTag structures = new CompoundTag();
        sightingsByHash.forEach((hash, book) -> {
            if (book.size() > 0) structures.putLongArray(Long.toString(hash), book.pack());
        });
        tag.put("structureSightings", structures);
        if (!seedWorldUnrecorded) tag.putString("seedWorld", seedWorld);
        return tag;
    }

    @Override
    public Module fromTag(CompoundTag tag) {
        CompoundTag seeds = tag.getCompoundOrEmpty("serverSeeds");
        serverSeeds.clear();
        for (String key : seeds.keySet()) serverSeeds.put(key, seeds.getStringOr(key, ""));
        searchedHashes.load(tag.getLongArray("searchedHashes").orElse(new long[0]));
        sightingsByHash.clear();
        CompoundTag structures = tag.getCompoundOrEmpty("structureSightings");
        for (String key : structures.keySet()) {
            try {
                SightingBook book = new SightingBook();
                book.load(structures.getLongArray(key).orElse(new long[0]));
                sightingsByHash.put(Long.parseLong(key), book);
            } catch (NumberFormatException ignored) {
                // not written by this module
            }
        }
        sightings = new SightingBook();
        seedWorld = tag.getStringOr("seedWorld", "");
        seedWorldUnrecorded = !tag.contains("seedWorld");

        applyingStoredSeed = true;
        try {
            super.fromTag(tag);
        } finally {
            applyingStoredSeed = false;
        }

        // A profile loaded in a world, with the module off, must not leave another world's seed in the setting.
        loadSeedForWorld();
        return this;
    }

    // Seed resolution

    private OptionalLong resolveSeed() {
        if (!localAutoDetectTest && useSingleplayerSeed.get() && mc.isLocalServer() && mc.getSingleplayerServer() != null) {
            return OptionalLong.of(mc.getSingleplayerServer().overworld().getSeed());
        }

        return SeedTools.parseSeed(seed.get());
    }

    // Simulation scheduling

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!Utils.canUpdate() || worker == null) return;

        ClientLevel level = mc.level;
        Dimension dimension = PlayerUtils.getDimension();

        if (level != activeLevel) followServer(level);
        // Switching the detection or the deep search off also ends a search under way
        if (autoState == AutoState.SEARCHING && !(autoDetectApplies() && deepSearch.get())) resetAutoDetect();
        if (autoState == AutoState.CRACKING && !(autoDetectApplies() && crackLongSeed.get())) resetAutoDetect();
        if (autoDetectApplies()) {
            if (dimension == Dimension.Overworld) scanForStructures(level);
            runAutoDetect(level);
        }

        OptionalLong resolved = resolveSeed();

        if (level != activeLevel || dimension != activeDimension || !resolved.equals(activeSeed)) {
            activeLevel = level;
            activeDimension = dimension;
            activeSeed = resolved;
            reset();
        }

        if (dimension == Dimension.End) return;

        if (resolved.isEmpty()) {
            boolean stillLooking = autoDetectApplies() && autoState != AutoState.FAILED;
            if (!warnedNoSeed && !stillLooking) {
                warning("No seed set. Enter the world seed in the module settings.");
                warnedNoSeed = true;
            }
            return;
        }

        tickCounter++;
        if (tickCounter % SCAN_INTERVAL_TICKS == 0) schedule(level, dimension, resolved.getAsLong());
        recheckSome(level);
        if (tickCounter % REFRESH_INTERVAL_TICKS == 0) refreshMarks(level, FIRST_CHECKS_PER_REFRESH);
    }

    /** A search has nothing to work for once out of the world: it starts over on the next join. */
    @EventHandler
    private void onGameLeft(GameLeftEvent event) {
        if (autoState == AutoState.SEARCHING || autoState == AutoState.CRACKING) resetAutoDetect();
    }

    // Automatic seed detection

    private enum AutoState {
        /** Waiting for the join to settle. */
        WAITING,
        /** /seed sent, waiting for the answer. */
        ASKING,
        /** Checking every 32-bit seed against the server's hash. */
        SEARCHING,
        /** Not a 32-bit seed: collecting structures, then finding the long seed from them. */
        CRACKING,
        /** The seed in use is confirmed by the server's hash, or came from the server's own /seed answer. */
        DONE,
        /** Nothing found; {@link #failure} says why. */
        FAILED
    }

    /** Why the automatic detection gave up, which decides what the player is told to do. */
    private enum Failure {
        /** The deep search is switched off. */
        NO_SEARCH("Seed not found. Switch deep-search on, or enter the seed manually."),
        /** The server sends no seed hash: nothing can be checked against it. */
        HIDDEN_HASH("This server hides its seed hash, so the seed cannot be searched. Enter it manually."),
        /** This hash was searched to the end before. */
        SEARCHED_BEFORE("This server's seed was searched before and is not a 32-bit seed. Enter it manually, or press Detect automatically to search again."),
        /** Every 32-bit seed was checked: the seed is a random 64-bit one. */
        LONG_SEED("Seed not found: it is a long random seed, which a search cannot reach. Switch crack-long-seed on, or enter it manually. On your own server, run 'seed' in its console and paste the answer."),
        /** The structures seen fit no seed with the server's hash. */
        CRACK_NO_MATCH("The structures found fit no seed with this server's hash: the server places structures its own way, or a structure was misread. Enter the seed manually, or press Detect automatically to collect them again."),
        /** The crack stopped on an error. */
        CRACK_ERROR("The long seed search stopped on an error (see the game log). Press Detect automatically to try again.");

        final String message;

        Failure(String message) {
            this.message = message;
        }
    }

    private static final int SETTLE_TICKS = 40;
    private static final int COMMAND_TIMEOUT_TICKS = 100;
    private static final int MAX_CHAT_CANDIDATES = 64;

    /** Test switch (system property vitrux.test.autodetect): run seed auto-detection even in singleplayer, ignoring the real seed. */
    private static volatile boolean localAutoDetectTest = Boolean.getBoolean("vitrux.test.autodetect");

    public static void setLocalAutoDetectTest(boolean value) {
        localAutoDetectTest = value;
    }

    private boolean autoDetectApplies() {
        return autoDetect.get() && (!mc.isLocalServer() || localAutoDetectTest);
    }

    public String autoStateName() {
        return autoState.name();
    }

    /** Test helper: forgets any typed or remembered seed so auto-detection starts from nothing. */
    public void clearSeedForTest() {
        setSeedWithoutRemembering("");
        serverSeeds.clear();
        searchedHashes.clear();
        sightingsByHash.clear();
        sightings = new SightingBook();
    }

    /** Test helper: drops the block checks, so the next refresh reads every simulated chunk again. */
    public void forgetChecksForTest() {
        for (ChunkResult result : simulation.results.values()) result.standing = null;
    }

    /** Test helper: leaves the setting as if its seed came from another world. */
    public void holdForeignSeedForTest(String foreignSeed) {
        setSeedWithoutRemembering(foreignSeed);
        seedWorld = "selftest-another-world";
    }

    public String seedText() {
        return seed.get();
    }

    public @Nullable Long activeSeedValue() {
        return activeSeed.isPresent() ? activeSeed.getAsLong() : null;
    }

    /**
     * Compares the whole prediction with the real blocks of the simulated chunks. Only meaningful where the client has the
     * real world (singleplayer): on an anti-xray server the hidden ores are not there to compare with.
     */
    public List<String> groundTruthReport() {
        List<String> lines = new ArrayList<>();
        ClientLevel level = mc.level;
        if (level == null) return List.of("no level");

        Map<Long, ChunkResult> results = simulation.results;
        Set<Long> chunkKeys = new java.util.HashSet<>(results.keySet());
        Map<Long, OreCategory> predicted = new HashMap<>();
        for (Long key : chunkKeys) {
            ChunkResult result = results.get(key);
            if (result == null) continue;
            for (OreHit hit : result.hits) {
                if (chunkKeys.contains(ChunkPos.pack(hit.pos().getX() >> 4, hit.pos().getZ() >> 4))) predicted.put(hit.pos().asLong(), hit.category());
            }
        }

        Map<Long, OreCategory> actual = new HashMap<>();
        Set<Long> actualExposed = new java.util.HashSet<>();
        ClientOreView view = new ClientOreView(level);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Long key : chunkKeys) {
            int chunkX = ChunkPos.getX(key);
            int chunkZ = ChunkPos.getZ(key);
            ChunkAccess chunk = view.chunk(chunkX, chunkZ);
            if (chunk == null) continue;

            LevelChunkSection[] sections = chunk.getSections();
            for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
                LevelChunkSection section = sections[sectionIndex];
                if (section.hasOnlyAir() || !section.maybeHas(state -> OreCategory.of(state) != null)) continue;

                int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
                for (int x = 0; x < 16; x++) {
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            OreCategory category = OreCategory.of(section.getBlockState(x, y, z));
                            if (category == null) continue;

                            int worldX = (chunkX << 4) + x;
                            int worldY = baseY + y;
                            int worldZ = (chunkZ << 4) + z;
                            long pos = BlockPos.asLong(worldX, worldY, worldZ);
                            actual.put(pos, category);
                            if (isExposedToAir(view, cursor, worldX, worldY, worldZ)) actualExposed.add(pos);
                        }
                    }
                }
            }
        }

        int truePositive = 0;
        int exposedTruePositive = 0;
        Map<OreCategory, int[]> perCategory = new java.util.EnumMap<>(OreCategory.class); // actual, predicted, true positive
        for (Map.Entry<Long, OreCategory> entry : actual.entrySet()) {
            int[] counts = perCategory.computeIfAbsent(entry.getValue(), c -> new int[3]);
            counts[0]++;
            if (predicted.get(entry.getKey()) == entry.getValue()) {
                counts[2]++;
                truePositive++;
                if (actualExposed.contains(entry.getKey())) exposedTruePositive++;
            }
        }
        for (Map.Entry<Long, OreCategory> entry : predicted.entrySet()) perCategory.computeIfAbsent(entry.getValue(), c -> new int[3])[1]++;

        lines.add("chunks compared: %d, actual ore blocks: %d (exposed %d), predicted: %d".formatted(chunkKeys.size(), actual.size(), actualExposed.size(), predicted.size()));
        lines.add("recall (actual ores that were predicted): %.1f%%  exposed-only recall: %.1f%%  precision (predicted that exist): %.1f%%".formatted(
            actual.isEmpty() ? 0.0 : 100.0 * truePositive / actual.size(),
            actualExposed.isEmpty() ? 0.0 : 100.0 * exposedTruePositive / actualExposed.size(),
            predicted.isEmpty() ? 0.0 : 100.0 * truePositive / predicted.size()));
        perCategory.forEach((category, counts) -> lines.add("  %-15s actual=%6d predicted=%6d matched=%6d".formatted(category.title, counts[0], counts[1], counts[2])));

        // Where the misses are: actual/matched per 64-block height band, for the two weakest categories.
        for (OreCategory category : new OreCategory[]{OreCategory.COAL, OreCategory.COPPER}) {
            int[][] bands = new int[8][2];
            for (Map.Entry<Long, OreCategory> entry : actual.entrySet()) {
                if (entry.getValue() != category) continue;
                int band = Math.max(0, Math.min(7, (BlockPos.getY(entry.getKey()) + 64) / 64));
                bands[band][0]++;
                if (predicted.get(entry.getKey()) == category) bands[band][1]++;
            }
            StringBuilder builder = new StringBuilder("  " + category.title + " by height band (matched/actual):");
            for (int band = 0; band < 8; band++) builder.append(" y").append(band * 64 - 64).append("=").append(bands[band][1]).append("/").append(bands[band][0]);
            lines.add(builder.toString());
        }
        return lines;
    }

    private AutoState autoState = AutoState.WAITING;
    private Failure failure = Failure.NO_SEARCH;
    private int autoTicks;
    private SeedFinder.@Nullable Search search;
    private @Nullable SeedCracker cracker;
    /** Structure sets still to try after a miss. */
    private final ArrayDeque<List<StructureSighting>> crackRetries = new ArrayDeque<>();
    /** How many structures the last full attempt used; 0 before the first. */
    private int crackedWith;
    private boolean crackMissShown;
    private final Set<Long> chatCandidates = new java.util.LinkedHashSet<>();
    private @Nullable String detectionWorld;
    private long detectionHash;
    private boolean seedCommandSent;

    /** A new level is also what a dimension change gives: only another server or another seed hash starts detection over. */
    private void followServer(ClientLevel level) {
        String world = Utils.getDistinctWorldName();
        long hash = serverSeedHash(level);
        if (world.equals(detectionWorld) && hash == detectionHash) return;

        if (!world.equals(detectionWorld)) seedCommandSent = false;
        detectionWorld = world;
        detectionHash = hash;
        structureScanner.clear();
        // Structures belong to one seed: each hash keeps its own
        sightings = sightingsByHash.computeIfAbsent(hash, _ -> new SightingBook());
        if (sightingsByHash.size() > MAX_SIGHTING_WORLDS) {
            Long oldest = sightingsByHash.keySet().iterator().next();
            sightingsByHash.remove(oldest);
        }
        resetAutoDetect();
    }

    private void resetAutoDetect() {
        if (search != null) search.cancel();
        search = null;
        stopCracker();
        autoState = AutoState.WAITING;
        autoTicks = 0;
        chatCandidates.clear();
    }

    private long serverSeedHash(ClientLevel level) {
        return level.getBiomeManager().biomeZoomSeed;
    }

    private void runAutoDetect(ClientLevel level) {
        long serverHash = serverSeedHash(level);

        if (autoState != AutoState.DONE && activeSeed.isPresent() && SeedFinder.matches(activeSeed.getAsLong(), serverHash)) {
            finishAutoDetect();
            return;
        }

        autoTicks++;

        switch (autoState) {
            case WAITING -> {
                if (autoTicks < SETTLE_TICKS) return;

                Long known = findKnownSeed(serverHash);
                if (known != null) applyDetectedSeed(known, "known seed");
                else if (trySeedCommand.get() && !seedCommandSent && serverOffersSeedCommand()) {
                    autoState = AutoState.ASKING;
                    autoTicks = 0;
                    seedCommandSent = true;
                    ChatUtils.sendPlayerMsg("/seed", false);
                } else startSearchOrFail(serverHash);
            }
            case ASKING -> {
                if (autoTicks < COMMAND_TIMEOUT_TICKS) return;

                Long known = findKnownSeed(serverHash);
                if (known != null) applyDetectedSeed(known, "chat");
                else startSearchOrFail(serverHash);
            }
            case SEARCHING -> {
                SeedFinder.Search current = search;
                if (current == null) return;

                if (current.isFound()) {
                    applyDetectedSeed(current.foundSeed(), "hash search");
                } else if (current.isFinished()) {
                    search = null;
                    // Only a search that reached the end proves the seed is not a 32-bit one
                    if (current.isExhausted()) searchedHashes.add(serverHash);
                    startCrackOrFail(serverHash, Failure.LONG_SEED);
                }
            }
            case CRACKING -> runCracker(serverHash);
            default -> {
            }
        }
    }

    /** Seeds this client already knows (other servers, current text, numbers seen in chat) that the server's hash confirms. */
    private @Nullable Long findKnownSeed(long serverHash) {
        List<Long> candidates = new ArrayList<>(chatCandidates);

        OptionalLong typed = SeedTools.parseSeed(seed.get());
        if (typed.isPresent()) candidates.add(typed.getAsLong());
        for (String stored : serverSeeds.values()) {
            OptionalLong parsed = SeedTools.parseSeed(stored);
            if (parsed.isPresent()) candidates.add(parsed.getAsLong());
        }

        for (Long candidate : candidates) {
            if (SeedFinder.matches(candidate, serverHash)) return candidate;
        }
        return null;
    }

    private void startSearchOrFail(long serverHash) {
        if (SeedFinder.isHidden(serverHash)) fail(deepSearch.get() || crackLongSeed.get() ? Failure.HIDDEN_HASH : Failure.NO_SEARCH);
        else if (!deepSearch.get()) startCrackOrFail(serverHash, Failure.NO_SEARCH);
        else if (searchedHashes.contains(serverHash)) startCrackOrFail(serverHash, Failure.SEARCHED_BEFORE);
        else {
            autoState = AutoState.SEARCHING;
            search = new SeedFinder.Search(serverHash);
            search.start(searchThreads.get());
        }
    }

    /** The seed is not a 32-bit one (or that search is off): finds it from structures, if that is on. */
    private void startCrackOrFail(long serverHash, Failure otherwise) {
        if (!crackLongSeed.get() || SeedFinder.isHidden(serverHash)) {
            fail(otherwise);
            return;
        }

        autoState = AutoState.CRACKING;
        autoTicks = 0;
        int missing = SeedCracker.MIN_SIGHTINGS - sightings.size();
        if (missing > 0) {
            info("The seed is a long random one. Explore to find desert pyramids and swamp huts: %d more needed, they are found by themselves as you pass by.", missing);
            warnedNoSeed = true;
        }
    }

    private void runCracker(long serverHash) {
        SeedCracker current = cracker;
        if (current != null) {
            if (current.isFound()) applyDetectedSeed(current.foundSeed(), "structures");
            else if (current.isFinished()) {
                cracker = null;
                if (!current.isExhausted()) fail(Failure.CRACK_ERROR);
                else if (crackRetries.isEmpty()) missedCrack();
            }
            return;
        }

        if (!crackRetries.isEmpty()) {
            startCracker(crackRetries.poll(), serverHash, true);
        } else if (crackedWith == 0) {
            if (sightings.size() < SeedCracker.MIN_SIGHTINGS) return;

            crackedWith = sightings.size();
            startCracker(sightings.list(), serverHash, false);
            info("Found %d structures, searching for the long seed. You can keep playing.", sightings.size());
        } else if (sightings.size() > crackedWith) {
            // A structure more since the miss: leaving out each one in turn drops the misread one. Only the quick pass:
            // the full one would take minutes for every structure left out
            List<StructureSighting> all = sightings.list();
            crackedWith = all.size();
            for (int skip = 0; skip < all.size(); skip++) {
                List<StructureSighting> without = new ArrayList<>(all);
                without.remove(skip);
                crackRetries.add(without);
            }
            startCracker(crackRetries.poll(), serverHash, true);
        }
    }

    private void startCracker(List<StructureSighting> used, long serverHash, boolean randomSeedsOnly) {
        SeedCracker started = new SeedCracker(used, serverHash, randomSeedsOnly);
        cracker = started;
        started.start(searchThreads.get());
    }

    /** No seed fits the structures: one was misread, or the server places them its own way. Waits for one more. */
    private void missedCrack() {
        if (sightings.isFull()) {
            fail(Failure.CRACK_NO_MATCH);
            return;
        }
        if (!crackMissShown) info("The structures found fit no seed yet, so one was probably misread. Keep exploring: the next one found is used to tell which.");
        crackMissShown = true;
    }

    private void stopCracker() {
        if (cracker != null) cracker.cancel();
        cracker = null;
        crackRetries.clear();
        crackedWith = 0;
        crackMissShown = false;
    }

    private static final int STRUCTURE_SCAN_INTERVAL_TICKS = 10;
    private static final int STRUCTURE_SCAN_CHUNKS = 48;
    private int structureScanTicks;

    /** Collects structures for the long seed crack while the seed is still unknown. */
    private void scanForStructures(ClientLevel level) {
        if (autoState == AutoState.DONE || !crackLongSeed.get() || SeedFinder.isHidden(serverSeedHash(level))) return;
        if (sightings.size() >= SightingBook.MAX || ++structureScanTicks % STRUCTURE_SCAN_INTERVAL_TICKS != 0) return;

        int radius = mc.options.getEffectiveRenderDistance();
        for (StructureSighting sighting : structureScanner.scan(level, mc.player.chunkPosition(), radius, STRUCTURE_SCAN_CHUNKS)) {
            if (!sightings.add(sighting)) continue;
            // Only worth telling once the crack is waiting for them
            if (autoState == AutoState.CRACKING && cracker == null && sightings.size() <= SeedCracker.MIN_SIGHTINGS) {
                info("Found a %s (%d of %d).", sighting.kind().title, Math.min(sightings.size(), SeedCracker.MIN_SIGHTINGS), SeedCracker.MIN_SIGHTINGS);
            }
        }
    }

    /** Gives up, and tells why once. Numbers in chat are still tried afterwards. */
    private void fail(Failure reason) {
        autoState = AutoState.FAILED;
        failure = reason;
        // Switched off on purpose: the player knows, and the module already warns that no seed is set
        if (reason == Failure.NO_SEARCH) return;

        info(reason.message);
        // The message already says to enter the seed: no second warning about it
        warnedNoSeed = true;
    }

    private void applyDetectedSeed(long detected, String source) {
        if (search != null) search.cancel();
        search = null;
        stopCracker();

        seed.set(Long.toString(detected));
        // Done before telling: the message holds the seed, and reading it back must not find it again
        finishAutoDetect();
        info("Seed found (%s): %d", source, detected);
    }

    /** A server sends only the commands the player may use: asking for any other just prints an error in chat. */
    private boolean serverOffersSeedCommand() {
        return mc.getConnection() != null && mc.getConnection().getCommands().getRoot().getChild("seed") != null;
    }

    private void finishAutoDetect() {
        if (search != null) search.cancel();
        search = null;
        stopCracker();
        autoState = AutoState.DONE;
    }

    // Before other modules rewrite the message, e.g. to add a timestamp.
    @EventHandler(priority = EventPriority.HIGHEST)
    private void onChatMessage(ReceiveMessageEvent event) {
        if (!autoDetectApplies() || mc.level == null) return;
        if (autoState == AutoState.DONE) return;

        String text = event.getMessage().getString();

        // The server's own answer to /seed is authoritative, even when the server hides its hash.
        if (autoState == AutoState.ASKING) {
            OptionalLong answer = seedAnswer(event.getMessage());
            if (answer.isPresent()) {
                applyDetectedSeed(answer.getAsLong(), "/seed");
                return;
            }
        }

        // Before the long search the numbers are kept for later; during it, or after it gave up, they are tried at once
        boolean tryNow = autoState == AutoState.SEARCHING || autoState == AutoState.CRACKING || autoState == AutoState.FAILED;
        for (Long number : SeedFinder.numbersIn(text)) {
            if (tryNow) {
                if (SeedFinder.matches(number, serverSeedHash(mc.level))) {
                    applyDetectedSeed(number, "chat");
                    return;
                }
            } else if (chatCandidates.size() < MAX_CHAT_CANDIDATES) chatCandidates.add(number);
        }
    }

    /**
     * The seed in a message that is the answer to {@code /seed}: the game's own translated message, whose words follow the
     * client language and which nobody can send as chat, or a plain text that is exactly the English one.
     */
    public static OptionalLong seedAnswer(Component message) {
        if (message.getContents() instanceof TranslatableContents contents && contents.getKey().equals("commands.seed.success")
            && contents.getArgs().length == 1 && contents.getArgs()[0] instanceof Component value) {
            return SeedFinder.seedFromCommandAnswer("Seed: " + value.getString());
        }
        return SeedFinder.seedFromCommandAnswer(message.getString());
    }

    private @Nullable String autoStatus() {
        return switch (autoState) {
            case ASKING -> "asking /seed";
            case SEARCHING -> search == null ? "searching" : "searching %d%%".formatted(Math.round(search.progress() * 100));
            case CRACKING -> cracker != null ? "cracking %d%%".formatted(Math.round(cracker.progress() * 100))
                : crackedWith > 0 ? "need 1 more structure"
                : "structures %d/%d".formatted(Math.min(sightings.size(), SeedCracker.MIN_SIGHTINGS), SeedCracker.MIN_SIGHTINGS);
            case FAILED -> "seed not found";
            default -> null;
        };
    }

    private void schedule(ClientLevel level, Dimension dimension, long worldSeed) {
        ExecutorService executor = worker;
        Simulation current = simulation;
        if (executor == null || current.pending.size() >= MAX_QUEUED_CHUNKS) return;

        ChunkPos center = mc.player.chunkPosition();
        int range = radius.get();

        // Drop results that left the area, so memory and drawing follow the player.
        current.results.keySet().removeIf(key -> Math.abs(ChunkPos.getX(key) - center.x()) > range + 1 || Math.abs(ChunkPos.getZ(key) - center.z()) > range + 1);

        List<ChunkPos> wanted = new ArrayList<>();
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                ChunkPos pos = new ChunkPos(center.x() + dx, center.z() + dz);
                long key = pos.pack();
                if (!current.results.containsKey(key) && !current.pending.contains(key) && current.failures.getOrDefault(key, 0) < MAX_CHUNK_ATTEMPTS
                    && hasLoadedNeighbourhood(level, pos)) wanted.add(pos);
            }
        }

        wanted.sort(Comparator.comparingInt(pos -> (pos.x() - center.x()) * (pos.x() - center.x()) + (pos.z() - center.z()) * (pos.z() - center.z())));

        for (ChunkPos pos : wanted) {
            if (current.pending.size() >= MAX_QUEUED_CHUNKS) break;

            long key = pos.pack();
            if (!current.pending.add(key)) continue;

            try {
                executor.execute(() -> simulate(current, level, dimension, worldSeed, pos));
            } catch (RejectedExecutionException e) {
                current.pending.remove(key);
                return;
            }
        }
    }

    /** Worker thread only. A level, dimension, seed or veins change resets, so one simulator serves a whole simulation. */
    private OreSimulator simulatorFor(Simulation target, ClientLevel level, Dimension dimension, long worldSeed, FeaturePlan plan) {
        if (target.simulator == null) {
            VeinTerrain veins = simulateVeins.get() && dimension == Dimension.Overworld ? new VeinTerrain(worldSeed, level.palettedContainerFactory()) : null;
            target.simulator = new OreSimulator(plan, worldSeed, veins);
        }
        return target.simulator;
    }

    private static boolean hasLoadedNeighbourhood(ClientLevel level, ChunkPos pos) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunk(pos.x() + dx, pos.z() + dz, ChunkStatus.FULL, false) == null) return false;
            }
        }
        return true;
    }

    private void simulate(Simulation target, ClientLevel level, Dimension dimension, long worldSeed, ChunkPos pos) {
        long key = pos.pack();

        try {
            if (target != simulation) return;

            FeaturePlan plan = FeaturePlan.get(dimension);
            if (plan == null) return;

            ClientOreView view = new ClientOreView(level);
            List<OreHit> hits = simulatorFor(target, level, dimension, worldSeed, plan).simulateChunk(view, pos.x(), pos.z());

            target.results.put(key, new ChunkResult(hits, compare(view, pos, hits)));
            target.failures.remove(key);
            target.lastError = null;
        } catch (OreSimulator.MissingTerrainException e) {
            // A neighbouring chunk unloaded while we worked; the next scan retries.
        } catch (Throwable t) {
            if (target != simulation) return;

            target.lastError = t.getClass().getSimpleName() + ": " + t.getMessage();
            if (target.failures.merge(key, 1, Integer::sum) == 1) VitruxClient.LOG.error("SeedXray simulation failed for chunk {}", pos, t);
        } finally {
            target.pending.remove(key);
        }
    }

    /**
     * Compares the real chunk with the prediction. Only ores next to air count: servers never hide those, so they are
     * the real ground truth even on anti-xray servers. Noise-based large ore veins are not simulated and show up as misses.
     */
    private static SeedTools.Calibration compare(ClientOreView view, ChunkPos pos, List<OreHit> hits) {
        ChunkAccess chunk = view.chunk(pos.x(), pos.z());
        if (chunk == null) return new SeedTools.Calibration(0, 0);

        Long2ObjectOpenHashMap<OreCategory> predicted = new Long2ObjectOpenHashMap<>();
        for (OreHit hit : hits) predicted.put(hit.pos().asLong(), hit.category());

        int seen = 0;
        int matched = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        LevelChunkSection[] sections = chunk.getSections();

        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (section.hasOnlyAir() || !section.maybeHas(state -> OreCategory.of(state) != null)) continue;

            int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        OreCategory category = OreCategory.of(section.getBlockState(x, y, z));
                        if (category == null) continue;

                        int worldX = (pos.x() << 4) + x;
                        int worldY = baseY + y;
                        int worldZ = (pos.z() << 4) + z;
                        if (!isExposedToAir(view, cursor, worldX, worldY, worldZ)) continue;

                        seen++;
                        if (predicted.get(BlockPos.asLong(worldX, worldY, worldZ)) == category) matched++;
                    }
                }
            }
        }

        return new SeedTools.Calibration(seen, matched);
    }

    private static boolean isExposedToAir(ClientOreView view, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
        int[][] offsets = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] offset : offsets) {
            BlockState neighbour = view.blockState(x + offset[0], y + offset[1], z + offset[2]);
            if (neighbour != null && neighbour.isAir()) return true;
        }
        return false;
    }

    // Marks

    /**
     * Whether the player can already see this ore without help: it is the predicted ore and it touches open space. An ore
     * that is only inside rock counts as hidden even when the client has its real block (singleplayer, or a server without
     * anti-xray), so Seed XRay behaves the same everywhere: it marks what you cannot see.
     */
    private static boolean isShownByTheGame(ClientLevel level, BlockPos pos, BlockState current, OreCategory predicted) {
        if (OreCategory.of(current) != predicted) return false;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
            BlockState neighbour = level.getBlockState(cursor.setWithOffset(pos, direction));
            if (neighbour.isAir() || !neighbour.getFluidState().isEmpty()) return true;
        }
        return false;
    }

    private boolean isShownMaterial(OreCategory category) {
        return materialEnabled.get(category).get();
    }

    /** The preset whose materials are exactly the ones switched on, or {@link OreFilter#CUSTOM} when none matches. */
    public OreFilter currentPreset() {
        for (OreFilter preset : OreFilter.values()) {
            if (preset == OreFilter.CUSTOM) continue;

            boolean same = true;
            for (OreCategory category : OreCategory.values()) {
                if (preset.allows(category) != materialEnabled.get(category).get()) {
                    same = false;
                    break;
                }
            }
            if (same) return preset;
        }
        return OreFilter.CUSTOM;
    }

    /** Switches on exactly the materials of the preset and everything else off. {@link OreFilter#CUSTOM} changes nothing. */
    public void applyPreset(OreFilter preset) {
        if (preset == OreFilter.CUSTOM) return;

        for (OreCategory category : OreCategory.values()) materialEnabled.get(category).set(preset.allows(category));
        refreshNow();
    }

    /** Recomputes the marks right away instead of waiting for the next refresh, e.g. after the materials changed. */
    public void refreshNow() {
        if (isActive() && Utils.canUpdate() && mc.level != null) refreshMarks(mc.level, Integer.MAX_VALUE);
    }

    /**
     * Applies filter text: a preset name ("rare", "nether", "debris", "gold", "all"...) or a list of materials, which
     * switches exactly those on and everything else off.
     *
     * @return a sentence telling what happened, or {@code null} with the problem in {@code error[0]}
     */
    public String applyFilterText(String text, String[] error) {
        String trimmed = text.trim();
        OreFilter preset = OreFilter.parse(trimmed);
        if (preset != null) {
            applyPreset(preset);
            return preset == OreFilter.CUSTOM ? "Keeping the materials you switched on." : "Showing: " + preset.title + ".";
        }

        List<OreCategory> chosen = new ArrayList<>();
        OreCategory whole = OreCategory.parse(trimmed);
        String[] tokens = whole != null ? new String[]{trimmed} : trimmed.split("[,;]+|\\s+");
        for (String token : tokens) {
            if (token.isBlank()) continue;

            OreCategory category = OreCategory.parse(token);
            if (category == null) {
                error[0] = "I don't know \"" + token.trim() + "\" as a material or a filter.";
                return null;
            }
            if (!chosen.contains(category)) chosen.add(category);
        }

        if (chosen.isEmpty()) {
            error[0] = "Name at least one material or a filter.";
            return null;
        }

        for (OreCategory category : OreCategory.values()) materialEnabled.get(category).set(chosen.contains(category));
        refreshNow();
        return "Showing only: " + String.join(", ", chosen.stream().map(c -> c.title).toList()) + ".";
    }

    private static List<Standing> check(ClientLevel level, ChunkResult result) {
        List<Standing> standing = new ArrayList<>();
        for (OreHit hit : result.hits) {
            BlockState current = level.getBlockState(hit.pos());
            if (current.isAir() || !current.getFluidState().isEmpty()) continue;

            standing.add(new Standing(hit.pos(), hit.category(), isShownByTheGame(level, hit.pos(), current, hit.category())));
        }
        return standing;
    }

    /** A changed block makes the chunks it can affect be read again at the next refresh, without waiting for their turn. */
    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        Map<Long, ChunkResult> results = simulation.results;
        int x = event.pos.getX();
        int z = event.pos.getZ();

        // An ore just across a chunk border can become visible too
        for (int chunkX = (x - 1) >> 4; chunkX <= (x + 1) >> 4; chunkX++) {
            for (int chunkZ = (z - 1) >> 4; chunkZ <= (z + 1) >> 4; chunkZ++) {
                ChunkResult result = results.get(ChunkPos.pack(chunkX, chunkZ));
                if (result != null) result.standing = null;
            }
        }
    }

    /**
     * Looks again at the blocks of a few chunks each tick, so that changes are picked up about once per refresh interval
     * without reading everything in one frame.
     */
    private void recheckSome(ClientLevel level) {
        Map<Long, ChunkResult> results = simulation.results;
        if (recheck.isEmpty()) recheck.addAll(results.keySet());

        int budget = Math.ceilDiv(results.size(), REFRESH_INTERVAL_TICKS);
        while (budget > 0 && !recheck.isEmpty()) {
            ChunkResult next = results.get(recheck.poll());
            if (next == null) continue; // dropped since it was queued, e.g. after a teleport: costs nothing

            next.standing = check(level, next);
            budget--;
        }
    }

    /** @param firstChecks how many chunks not read yet may be read now; the rest follow, a few each tick */
    private void refreshMarks(ClientLevel level, int firstChecks) {
        palette.clear();
        for (OreCategory category : OreCategory.values()) {
            Color line = new Color(materialColor.get(category).get());
            Color side = new Color(line).a(fillOpacity.get());
            palette.put(category, new Color[]{side, line});

            shapes.put(category, materialShape.get(category).get());
            sizes.put(category, materialSize.get(category).get());
            tracerFlags.put(category, tracers.get() || materialTracer.get(category).get());
        }

        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();
        int vertical = verticalRange.get();
        boolean includeVisible = showVisible.get();
        ChunkPos center = mc.player.chunkPosition();
        int range = radius.get();
        int limit = maxMarks.get();
        double alertSq = proximityAlert.get() ? (double) alertDistance.get() * alertDistance.get() : -1;

        // Farthest on top: only the nearest marks are kept, so a large radius never sorts everything.
        PriorityQueue<Mark> closest = new PriorityQueue<>(Comparator.comparingDouble(Mark::distanceSq).reversed());
        List<Mark> alerts = new ArrayList<>();
        int[] tally = new int[OreCategory.values().length];
        taken.clear();

        for (Map.Entry<Long, ChunkResult> chunk : simulation.results.entrySet()) {
            long key = chunk.getKey();
            if (Math.abs(ChunkPos.getX(key) - center.x()) > range || Math.abs(ChunkPos.getZ(key) - center.z()) > range) continue;

            ChunkResult result = chunk.getValue();
            if (result.standing == null) {
                // Reading every new chunk in one frame is a hitch when many arrive at once
                if (firstChecks <= 0) continue;
                firstChecks--;
                result.standing = check(level, result);
            }

            for (Standing ore : result.standing) {
                if (!isShownMaterial(ore.category()) || (ore.visible() && !includeVisible)) continue;

                BlockPos pos = ore.pos();
                if (vertical > 0 && Math.abs(pos.getY() - py) > vertical) continue;
                if (!taken.add(pos.asLong())) continue;

                double dx = pos.getX() + 0.5 - px;
                double dy = pos.getY() + 0.5 - py;
                double dz = pos.getZ() + 0.5 - pz;
                double distanceSq = dx * dx + dy * dy + dz * dz;
                tally[ore.category().ordinal()]++;

                boolean alert = distanceSq <= alertSq && !ore.visible() && RARE.contains(ore.category());
                if (!alert && closest.size() >= limit && distanceSq >= closest.element().distanceSq()) continue;

                Mark mark = new Mark(pos, ore.category(), ore.visible(), distanceSq);
                if (alert) alerts.add(mark);
                closest.add(mark);
                if (closest.size() > limit) closest.remove();
            }
        }

        List<Mark> next = new ArrayList<>(closest);
        next.sort(Comparator.comparingDouble(Mark::distanceSq));
        alerts.sort(Comparator.comparingDouble(Mark::distanceSq));

        Map<OreCategory, Integer> counted = new EnumMap<>(OreCategory.class);
        for (OreCategory category : OreCategory.values()) {
            if (tally[category.ordinal()] > 0) counted.put(category, tally[category.ordinal()]);
        }

        counts = counted;
        nearest = next.isEmpty() ? null : next.getFirst();
        announceNearby(alerts);
        marks = List.copyOf(next);
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        List<Mark> current = marks;
        if (current.isEmpty()) return;

        boolean drawTracers = tracers.get();

        for (Mark mark : current) {
            Color[] colors = palette.get(mark.category());
            if (colors == null) continue;

            ShapeMode mode = shapes.getOrDefault(mark.category(), ShapeMode.Both);
            double half = sizes.getOrDefault(mark.category(), 0.8) / 2;
            double x = mark.pos().getX() + 0.5;
            double y = mark.pos().getY() + 0.5;
            double z = mark.pos().getZ() + 0.5;

            if (NametagUtils.inView(x, y, z, 1)) {
                event.renderer.box(x - half, y - half, z - half, x + half, y + half, z + half, colors[0], colors[1], mode, 0);
            }

            if (drawTracers || tracerFlags.getOrDefault(mark.category(), false)) {
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z, x, y, z, colors[1]);
            }
        }
    }

    /** The state of the module in plain words: a headline, what to do about it, and a colour for it. */
    public record StatusView(String title, String hint, int rgb) {
    }

    private static final int GREEN = 0x3DDC84;
    private static final int YELLOW = 0xFFD54A;
    private static final int RED = 0xFF5252;
    private static final int GREY = 0x9A9A9A;

    public StatusView statusView() {
        if (!isActive()) return new StatusView("Seed XRay is off", "Turn it on with the switch above.", GREY);
        if (activeDimension == Dimension.End) return new StatusView("No ores in the End", "Seed XRay works in the Overworld and the Nether.", GREY);

        String error = simulation.lastError;
        if (error != null) return new StatusView("Something went wrong", error, RED);

        if (hashMatches()) return new StatusView("Seed confirmed", "The server confirmed the seed. Marks appear within a few seconds.", GREEN);

        if (activeSeed.isEmpty() || autoState != AutoState.FAILED) {
            switch (autoState) {
                case ASKING -> {
                    if (activeSeed.isEmpty()) return new StatusView("Asking the server for the seed...", "Using /seed. If the server refuses, a search starts by itself.", YELLOW);
                }
                case SEARCHING -> {
                    return new StatusView("Searching for the seed... %d%%".formatted(Math.round(searchProgress() * 100)),
                        "Checks simple seeds against the hash the server sent. It can take a few minutes and you can keep playing.", YELLOW);
                }
                case CRACKING -> {
                    SeedCracker current = cracker;
                    if (current != null) {
                        return new StatusView("Finding the long seed... %d%%".formatted(Math.round(current.progress() * 100)),
                            "Works out the seed from the structures found. Usually seconds; a seed typed as a long number can take many minutes. You can keep playing.", YELLOW);
                    }
                    if (crackedWith > 0) {
                        return new StatusView("Looking for one more structure",
                            "The structures found fit no seed, so one was probably misread. The next desert pyramid or swamp hut found tells which.", YELLOW);
                    }
                    return new StatusView("Looking for structures: %d of %d".formatted(Math.min(sightings.size(), SeedCracker.MIN_SIGHTINGS), SeedCracker.MIN_SIGHTINGS),
                        "A long random seed. Explore deserts and swamps: desert pyramids and swamp huts are found by themselves as you pass by.", YELLOW);
                }
                default -> {
                }
            }
        }

        if (activeSeed.isEmpty()) {
            if (autoState == AutoState.FAILED) {
                return switch (failure) {
                    case NO_SEARCH -> new StatusView("Seed not found", "Deep search is off. Switch it on in the module settings, or type the seed below and press Set.", RED);
                    case HIDDEN_HASH -> new StatusView("Seed hidden by the server", "Nothing to search against. Type the seed below and press Set, or ask the owner.", RED);
                    case SEARCHED_BEFORE, LONG_SEED -> new StatusView("Seed not found", "A long random seed. Switch crack-long-seed on to find it from structures. Your server: run seed in its console, paste the answer below, press Set.", RED);
                    case CRACK_NO_MATCH -> new StatusView("Seed not found", "The structures found fit no seed: the server places them its own way, or one was misread. Press Detect automatically to collect them again.", RED);
                    case CRACK_ERROR -> new StatusView("Seed not found", "The long seed search stopped on an error. Press Detect automatically to try again.", RED);
                };
            }
            return new StatusView("No seed yet", "Press Detect automatically, or type the seed below and press Set.", RED);
        }

        SeedTools.Calibration calibration = totalCalibration();
        int percent = (int) Math.round(calibration.ratio() * 100);
        return switch (calibration.status()) {
            case UNKNOWN -> new StatusView("Checking the seed...", "Waiting for enough visible ores to compare. Walk around a little.", YELLOW);
            case LIKELY_MATCH -> new StatusView("Seed looks right (%d%%)".formatted(percent), "Most ores you can see match the prediction.", GREEN);
            case DOUBTFUL -> new StatusView("Seed may be wrong (%d%%)".formatted(percent), "Only some ores match. Check the seed and that the server runs the same Minecraft version.", YELLOW);
            case MISMATCH -> new StatusView("Seed looks wrong (%d%%)".formatted(percent), "Almost nothing matches. Check the seed, and that you are in the right dimension.", RED);
        };
    }

    // Status

    /** One predicted ore with its distance to the player, for commands and the Seed XRay tab. */
    public record NearbyOre(BlockPos pos, OreCategory category, double distance, boolean visible) {
    }

    /**
     * The nearest predicted ores, optionally of one material, nearest first. Looks at everything simulated, not only what is
     * drawn, so it still answers when the vertical range or the material switches hide the marks. Blocks that are gone
     * (mined, or air) are skipped.
     */
    public List<NearbyOre> nearest(@Nullable OreCategory category, int limit) {
        return nearestWhere(found -> category == null || found == category, limit);
    }

    /** Like {@link #nearest}, but only the materials that are switched on. */
    public List<NearbyOre> nearestShown(int limit) {
        return nearestWhere(this::isShownMaterial, limit);
    }

    private List<NearbyOre> nearestWhere(Predicate<OreCategory> wanted, int limit) {
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) return List.of();

        double px = mc.player.getX();
        double py = mc.player.getY();
        double pz = mc.player.getZ();

        // Farthest on top, so only the best ones are kept and blocks are read only for hits that can still get in.
        PriorityQueue<NearbyOre> best = new PriorityQueue<>(Comparator.comparingDouble(NearbyOre::distance).reversed());
        LongOpenHashSet taken = new LongOpenHashSet();
        for (ChunkResult result : simulation.results.values()) {
            for (OreHit hit : result.hits) {
                if (!wanted.test(hit.category())) continue;

                BlockPos pos = hit.pos();
                double dx = pos.getX() + 0.5 - px;
                double dy = pos.getY() + 0.5 - py;
                double dz = pos.getZ() + 0.5 - pz;
                double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (best.size() >= limit && distance >= best.element().distance()) continue;

                BlockState current = level.getBlockState(pos);
                if (current.isAir() || !current.getFluidState().isEmpty() || !taken.add(pos.asLong())) continue;

                best.add(new NearbyOre(pos, hit.category(), distance, isShownByTheGame(level, pos, current, hit.category())));
                if (best.size() > limit) best.remove();
            }
        }

        List<NearbyOre> found = new ArrayList<>(best);
        found.sort(Comparator.comparingDouble(NearbyOre::distance));
        return found;
    }

    public boolean isMaterialEnabled(OreCategory category) {
        return materialEnabled.get(category).get();
    }

    /** Height limit in blocks around the player; 0 means no limit. */
    public int verticalRange() {
        return verticalRange.get();
    }

    public void setVerticalRange(int blocks) {
        verticalRange.set(Math.max(0, blocks));
    }

    /** Chunks around the player that are simulated and drawn. */
    public int radius() {
        return radius.get();
    }

    /** Does not recompute the marks, so a dragged slider stays smooth: call {@link #refreshNow()} when the value is final. */
    public void setRadius(int chunks) {
        radius.set(Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, chunks)));
    }

    public void setMaterialEnabled(OreCategory category, boolean enabled) {
        materialEnabled.get(category).set(enabled);
        refreshNow();
    }

    /** Switches every material off with a single refresh. */
    public void disableAllMaterials() {
        for (OreCategory category : OreCategory.values()) materialEnabled.get(category).set(false);
        refreshNow();
    }

    public int materialCount(OreCategory category) {
        return counts.getOrDefault(category, 0);
    }

    public int materialRgb(OreCategory category) {
        SettingColor color = materialColor.get(category).get();
        return (color.r << 16) | (color.g << 8) | color.b;
    }

    /** Sets the seed as if typed in the settings (a number, or text hashed like the world creation screen does). */
    public void setSeedText(String text) {
        seed.set(text.trim());
    }

    /** Forgets the detection state so the automatic seed detection runs again from the start. */
    public void restartAutoDetect() {
        // Asked for by the player: a hash searched before is searched again
        if (detectionWorld != null) searchedHashes.remove(detectionHash);
        // The structures fit no seed: one of them was misread, so they are collected again
        if (autoState == AutoState.FAILED && failure == Failure.CRACK_NO_MATCH) {
            sightings.clear();
            structureScanner.clear();
        }
        seedCommandSent = false;
        resetAutoDetect();
        warnedNoSeed = false;
    }

    public double searchProgress() {
        SeedFinder.Search current = search;
        return current == null ? 0 : current.progress();
    }

    public boolean isSeedVerified() {
        return hashMatches();
    }

    private static final Set<OreCategory> RARE = java.util.EnumSet.of(OreCategory.DIAMOND, OreCategory.EMERALD, OreCategory.ANCIENT_DEBRIS);

    /** @param rareNearby hidden rare ores within the alert distance, nearest first */
    private void announceNearby(List<Mark> rareNearby) {
        int announced = 0;
        for (Mark mark : rareNearby) {
            if (!alerted.add(mark.pos().asLong())) continue;

            info("%s %d blocks away at %d %d %d".formatted(mark.category().title, Math.round(Math.sqrt(mark.distanceSq())), mark.pos().getX(), mark.pos().getY(), mark.pos().getZ()));
            if (++announced >= 3) break;
        }
    }

    private final Set<Long> alerted = new java.util.HashSet<>();

    private SeedTools.Calibration totalCalibration() {
        SeedTools.Calibration total = new SeedTools.Calibration(0, 0);
        for (ChunkResult result : simulation.results.values()) total = total.plus(result.calibration);
        return total;
    }

    /**
     * Servers send the biome zoom seed, which is a hash of the world seed. If it equals the hash of the seed in use, the
     * seed is right with certainty. A different value only means "wrong seed or the server hides the hash".
     */
    private boolean hashMatches() {
        if (activeSeed.isEmpty() || mc.level == null) return false;

        // The hash is a SHA-256, and this is asked several times a frame
        long current = activeSeed.getAsLong();
        if (!seedHashed || hashedSeed != current) {
            seedHash = BiomeManager.obfuscateSeed(current);
            hashedSeed = current;
            seedHashed = true;
        }
        return mc.level.getBiomeManager().biomeZoomSeed == seedHash;
    }

    /** What the HUD shows; every field is read from the render thread, so the snapshot is immutable. */
    public record HudSnapshot(boolean active, String status, int statusRgb, int chunksReady, int chunksPending,
                              Map<OreCategory, Integer> counts, @Nullable OreCategory nearest, double nearestDistance) {
    }

    public HudSnapshot snapshot() {
        Map<OreCategory, Integer> shown = counts;
        Mark closest = nearest;
        double distance = closest == null ? 0 : Math.sqrt(closest.distanceSq());
        OreCategory closestCategory = closest == null ? null : closest.category();

        if (!isActive()) return new HudSnapshot(false, "off", 0x9A9A9A, 0, 0, shown, closestCategory, distance);

        String status = getInfoString();
        int rgb;
        if (status == null || status.equals("checking")) rgb = 0xFFD54A;
        else if (status.startsWith("seed ok") || status.equals("seed verified")) rgb = 0x3DDC84;
        else if (status.startsWith("seed?") || status.startsWith("searching") || status.startsWith("asking")) rgb = 0xFFD54A;
        else rgb = 0xFF5252;

        return new HudSnapshot(true, status == null ? "" : status, rgb, simulation.results.size(), simulation.pending.size(), shown, closestCategory, distance);
    }

    /** The HUD asks for the status many times a frame: work it out ten times a second. */
    @Override
    public String getInfoString() {
        long now = System.nanoTime();
        if (infoText == null || now - infoTime > INFO_NANOS) {
            infoText = describeSeed();
            infoTime = now;
        }
        return infoText;
    }

    private String describeSeed() {
        if (activeDimension == Dimension.End) return "no ores";
        if (simulation.lastError != null) return "error";
        if (hashMatches()) return "seed verified";

        String auto = autoStatus();
        if (auto != null && (activeSeed.isEmpty() || autoState != AutoState.FAILED)) return auto;
        if (activeSeed.isEmpty()) return "no seed";

        SeedTools.Calibration calibration = totalCalibration();
        return switch (calibration.status()) {
            case UNKNOWN -> "checking";
            case LIKELY_MATCH -> "seed ok %d%%".formatted(Math.round(calibration.ratio() * 100));
            case DOUBTFUL -> "seed? %d%%".formatted(Math.round(calibration.ratio() * 100));
            case MISMATCH -> "seed wrong %d%%".formatted(Math.round(calibration.ratio() * 100));
        };
    }
}
