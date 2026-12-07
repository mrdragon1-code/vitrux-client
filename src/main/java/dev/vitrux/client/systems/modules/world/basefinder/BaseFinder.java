/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world.basefinder;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.render.Render2DEvent;
import dev.vitrux.client.events.render.Render3DEvent;
import dev.vitrux.client.events.world.BlockUpdateEvent;
import dev.vitrux.client.events.world.ChunkDataEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.pathing.NopPathManager;
import dev.vitrux.client.pathing.PathManagers;
import dev.vitrux.client.renderer.Renderer2D;
import dev.vitrux.client.renderer.ShapeMode;
import dev.vitrux.client.renderer.text.TextRenderer;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Area;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Hidden;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Place;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Terrain;
import dev.vitrux.client.systems.modules.world.basefinder.BaseScanner.ChunkHits;
import dev.vitrux.client.systems.modules.world.basefinder.BaseScanner.Kind;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.misc.text.RunnableClickEvent;
import dev.vitrux.client.utils.player.ChatUtils;
import dev.vitrux.client.utils.render.NametagUtils;
import dev.vitrux.client.utils.render.RenderUtils;
import dev.vitrux.client.utils.render.VitruxToast;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;
import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Looks through the chunks around the player for the blocks a base is made of, tells where each possible base is, whether it
 * is underground, on the surface or in the sky, and warns once about every new one. It only knows what the server sends.
 */
public class BaseFinder extends Module {
    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 32;
    /** A place with a block this close to an ignored spot is not reported. */
    public static final int IGNORE_RANGE = 48;

    private static final long SCAN_BUDGET_NANOS = 1_000_000;
    private static final int QUIET_TICKS = 20;
    private static final int MAX_WAIT_TICKS = 100;
    private static final int REFRESH_TICKS = 200;
    private static final int SAVE_TICKS = 600;
    private static final int SAME_ALERT_RANGE = 32;
    /** A new place is announced once the chunks this close to it are read, so that a village bell is not missed. */
    private static final int SETTLE_CHUNKS = 6;
    private static final int CHAT_ALERTS = 3;
    private static final int DRAWN = 50;
    private static final int POINTED_AT = 5;
    private static final int HIGHLIGHTED = 500;
    private static final double TITLE_SCALE = 1.5;
    /** A new place is announced once no chunk near it has arrived for this long. */
    private static final int SETTLE_TICKS = 60;
    /** Chunks keep coming in ahead of a player on the move: a place waits for them no longer than this after its own. */
    private static final int PATIENCE_TICKS = 120;
    /** Blocks of natural ground over a spot that make it underground: a roof has fewer. */
    private static final int COVER_BLOCKS = 3;
    /** Spots this close are about the same place. */
    private static final int SAME_PLACE_RANGE = 16;
    private static final int WRITE_TIMEOUT_SECONDS = 10;

    /** One thread for grouping and for writing, which also keeps the writes in order. */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Vitrux BaseFinder");
        thread.setDaemon(true);
        return thread;
    });

    private static final Color BANNER = new Color(200, 28, 28, 225);
    private static final Color BANNER_EDGE = new Color(255, 90, 90, 255);
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color PALE = new Color(255, 215, 215);
    private static final Color LABEL = new Color(255, 70, 70);

    /** How many of the three main groups, storage, furnaces and beds, a place needs. */
    public enum Requirement {
        TwoOfThree("2 of 3", 2),
        AllThree("All 3", 3);

        private final String title;
        private final int groups;

        Requirement(String title, int groups) {
            this.title = title;
            this.groups = groups;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgCounts = settings.createGroup("What counts");
    private final SettingGroup sgAlerts = settings.createGroup("Alerts");
    private final SettingGroup sgRender = settings.createGroup("Render");

    public final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("radius")
        .description("How many chunks around you are searched. The server only sends what is within its view distance.")
        .defaultValue(8)
        .range(MIN_RADIUS, MAX_RADIUS)
        .sliderRange(MIN_RADIUS, MAX_RADIUS)
        .build()
    );

    public final Setting<Requirement> requirement = sgGeneral.add(new EnumSetting.Builder<Requirement>()
        .name("a-base-needs")
        .description("How many of the three main groups, storage, furnaces and beds, a place needs to be reported.")
        .defaultValue(Requirement.TwoOfThree)
        .onChanged(_ -> reevaluate = true)
        .build()
    );

    public final Setting<Boolean> hideVillages = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-villages")
        .description("Leaves out places near a village bell, unless they have a shulker box or an enchanting table, or are underground or in the sky.")
        .defaultValue(true)
        .onChanged(_ -> reevaluate = true)
        .build()
    );

    public final Setting<Boolean> hideStructures = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-generated-structures")
        .description("Leaves out abandoned camps, trial chambers, ancient cities, igloos and spawner rooms.")
        .defaultValue(true)
        .onChanged(_ -> reevaluate = true)
        .build()
    );

    private final Map<Kind, Setting<Boolean>> counted = new LinkedHashMap<>();

    public final Setting<Boolean> alertOnScreen = sgAlerts.add(new BoolSetting.Builder()
        .name("on-screen-alert")
        .description("Shows a red \"possible base\" banner and a notification for every new place.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> alertChat = sgAlerts.add(new BoolSetting.Builder()
        .name("chat-alert")
        .description("Writes every new place in chat, with buttons to go there or to ignore it.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> bannerSeconds = sgAlerts.add(new IntSetting.Builder()
        .name("banner-seconds")
        .description("How long the red banner stays on screen.")
        .defaultValue(8)
        .range(2, 30)
        .sliderRange(2, 30)
        .visible(alertOnScreen::get)
        .build()
    );

    private final Setting<Boolean> boxes = sgRender.add(new BoolSetting.Builder()
        .name("boxes")
        .description("Draws a box around every possible base and marks its exact spot.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> highlight = sgRender.add(new BoolSetting.Builder()
        .name("highlight-nearest")
        .description("Marks every block found in the nearest possible base.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> tracers = sgRender.add(new BoolSetting.Builder()
        .name("tracers")
        .description("Draws a line to the exact spot of the nearest possible bases.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> labels = sgRender.add(new BoolSetting.Builder()
        .name("labels")
        .description("Writes the distance over the nearest possible bases.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> color = sgRender.add(new ColorSetting.Builder()
        .name("color")
        .description("Color of the boxes and lines.")
        .defaultValue(new SettingColor(255, 40, 40, 220))
        .build()
    );

    private final LongLinkedOpenHashSet pending = new LongLinkedOpenHashSet();
    private final LongOpenHashSet scanned = new LongOpenHashSet();
    /** Chunks received lately, with the tick they came in, oldest first. */
    private final Long2LongLinkedOpenHashMap arrivals = new Long2LongLinkedOpenHashMap();
    private final Color fill = new Color();
    private final Color mark = new Color();

    private BaseStore store = new BaseStore();
    /** Where the store of the current world and dimension is kept; null while there is none. */
    private @Nullable Path file;
    private @Nullable ChunkPos center;
    private int scannedRadius;

    private List<Area> bases = new ArrayList<>();
    private int hiddenVillages, hiddenStructures, ignoredPlaces;
    private int version;
    private int listed;
    private long now;
    private @Nullable Future<BaseAreas.Found> grouping;
    private @Nullable Future<Boolean> writing;

    private boolean changed, reevaluate, unsaved;
    private int quiet, waited, sinceRead, sinceSave;
    private long worstScanNanos;

    private @Nullable Area banner;
    private int bannerOthers;
    private long bannerUntil;

    public BaseFinder() {
        super(Categories.XRay, "base-finder", "Finds possible player bases around you from their storage, furnaces and beds.");

        count(Kind.CHEST, "chests", "Chests, trapped and copper chests.");
        count(Kind.BARREL, "barrels", "Barrels.");
        count(Kind.SHULKER, "shulker-boxes", "Shulker boxes of every color.");
        count(Kind.FURNACE, "furnaces", "Furnaces, blast furnaces and smokers.");
        count(Kind.BED, "beds", "Beds, straw beds included.");
        count(Kind.ENCHANTING, "enchanting-tables", "Enchanting tables raise the score of a place.");
        count(Kind.BOOKSHELF, "bookshelves", "Bookshelves and chiseled bookshelves raise the score of a place.");
    }

    private void count(Kind kind, String name, String description) {
        counted.put(kind, sgCounts.add(new BoolSetting.Builder()
            .name("count-" + name)
            .description(description)
            .defaultValue(true)
            .onChanged(_ -> reevaluate = true)
            .build()
        ));
    }

    @Override
    public void onActivate() {
        forget();
        worstScanNanos = 0;
    }

    @Override
    public void onDeactivate() {
        flush();
        forget();
    }

    // What the tab shows and does

    /** The kinds the user can switch on and off, with their settings. */
    public Map<Kind, Setting<Boolean>> counted() {
        return Collections.unmodifiableMap(counted);
    }

    /** The possible bases, nearest first. */
    public List<Area> bases() {
        return Collections.unmodifiableList(bases);
    }

    public int pendingChunks() {
        return pending.size();
    }

    public int hiddenVillages() {
        return hiddenVillages;
    }

    public int hiddenStructures() {
        return hiddenStructures;
    }

    public int ignoredPlaces() {
        return ignoredPlaces;
    }

    /** Changes whenever the list of possible bases is read again. */
    public int version() {
        return version;
    }

    /** The place the red banner is about, while it is on screen. */
    public @Nullable Area banner() {
        return System.currentTimeMillis() < bannerUntil ? banner : null;
    }

    /** The longest a tick has spent reading chunks since the module was switched on. */
    public double worstScanMillis() {
        return worstScanNanos / 1_000_000.0;
    }

    /** The buttons of the tab work on what is remembered for this world, which is only there while the module is on. */
    private boolean hasResults() {
        if (file == null) warning("Switch Base Finder on first.");
        return file != null;
    }

    public void ignore(BlockPos spot) {
        if (!hasResults()) return;

        store.ignored.add(spot.asLong());
        if (banner != null && BaseAreas.isCloseTo(banner, store.ignored, IGNORE_RANGE)) banner = null;
        reevaluate = true;
        unsaved = true;
        save();
    }

    public void ignoreHere() {
        if (mc.player != null) ignore(mc.player.blockPosition());
    }

    public void resetIgnored() {
        if (!hasResults()) return;

        store.ignored.clear();
        reevaluate = true;
        unsaved = true;
        save();
    }

    /** Forgets everything found in this dimension and reads the chunks around again. */
    public void clearResults() {
        if (!hasResults()) return;

        store.chunks.clear();
        store.places.clear();
        store.alerted.clear();
        scanned.clear();
        center = null;
        banner = null;
        // A grouping under way is about what has just been thrown away
        grouping = null;
        bases = new ArrayList<>();
        listed = 0;
        version++;
        contentChanged();
        reevaluate = true;
        save();
    }

    /** Whether Goto can walk there by itself, which needs Baritone. */
    public static boolean canPath() {
        return !(PathManagers.get() instanceof NopPathManager);
    }

    /** Paths to the exact spot, or copies its coordinates when there is nothing that paths. */
    public void goTo(Area area) {
        if (canPath()) {
            PathManagers.get().moveTo(area.point(), false);
            return;
        }

        String coordinates = coordinates(area.point());
        mc.keyboardHandler.setClipboard(coordinates);
        info("Coordinates copied: %s. Walking there by itself needs Baritone.", coordinates);
    }

    public double distanceTo(Area area) {
        return mc.player == null ? 0 : Math.sqrt(area.point().distToCenterSqr(mc.player.position()));
    }

    /** What the place holds of the kinds that are counted, e.g. "6 chests, 2 furnaces, 1 bed". */
    public String contents(Area area) {
        StringJoiner text = new StringJoiner(", ");
        counted.forEach((kind, setting) -> {
            if (!setting.get()) return;

            int found = kind == Kind.BED ? area.beds() : area.count(kind);
            if (found > 0) text.add(found + " " + (found == 1 ? kind.one : kind.many));
        });
        return text.toString();
    }

    @Override
    public String getInfoString() {
        return Integer.toString(bases.size());
    }

    // Reading the chunks

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!Utils.canUpdate()) return;
        enterWorld();
        forgetOldArrivals();
        if (writing != null && writing.isDone()) collectWrite();

        ChunkPos here = mc.player.chunkPosition();
        if (!here.equals(center) || radius.get() != scannedRadius) {
            center = here;
            scannedRadius = radius.get();
            queueAround();
        }
        readPending();

        if (changed) {
            quiet++;
            waited++;
        }
        sinceRead++;
        boolean ready = changed && (pending.isEmpty() && quiet >= QUIET_TICKS || waited >= MAX_WAIT_TICKS);
        if (grouping != null) {
            if (grouping.isDone()) takeGrouping(grouping);
        } else if (reevaluate || ready || sinceRead >= REFRESH_TICKS) {
            startGrouping();
        }
        if (sinceRead % 10 == 0) sortByDistance();

        if (unsaved && ++sinceSave >= SAVE_TICKS) save();
    }

    private void forgetOldArrivals() {
        now++;
        while (!arrivals.isEmpty() && now - arrivals.get(arrivals.firstLongKey()) >= PATIENCE_TICKS) arrivals.removeFirstLong();
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        if (!Utils.canUpdate()) return;
        enterWorld();

        ChunkPos pos = event.chunk().getPos();
        scanned.remove(pos.pack());
        arrivals.putAndMoveToLast(pos.pack(), now);
        if (inRange(pos.x(), pos.z())) pending.add(pos.pack());
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (!Utils.canUpdate()) return;

        Kind before = BaseScanner.classify(event.oldState);
        Kind after = BaseScanner.classify(event.newState);
        if (before == after) return;
        enterWorld();

        long key = ChunkPos.pack(event.pos);
        // A chunk not read yet is read whole when its turn comes
        if (!scanned.contains(key)) return;

        ChunkHits old = store.chunks.get(key);
        if (old == null && after == null) return;

        ChunkHits hits = (old == null ? new ChunkHits() : old).with(event.pos.asLong(), after);
        if (hits.blocks.isEmpty()) store.chunks.remove(key);
        else store.chunks.put(key, hits);
        contentChanged();
    }

    /** Where what is found in the current world and dimension is remembered. */
    public static Path storeFile() {
        String dimension = VitruxClient.mc.level.dimension().identifier().toString().replace(':', '_').replace('/', '_');
        return VitruxClient.FOLDER.toPath().resolve("bases").resolve(Utils.toFileName(Utils.getDistinctWorldName())).resolve(dimension + ".json");
    }

    /** Switches to what is remembered about the world and dimension the player is in. */
    private void enterWorld() {
        Path current = storeFile();
        if (current.equals(file)) return;

        flush();
        forget();
        file = current;
        store = BaseStore.load(current);
        if (!store.writable) warning("What was found here before cannot be read right now. The file is left as it is, and nothing new is saved until you rejoin.");
        reevaluate = true;
    }

    private void forget() {
        store = new BaseStore();
        file = null;
        center = null;
        pending.clear();
        scanned.clear();
        arrivals.clear();
        grouping = null;
        writing = null;
        listed = 0;
        bases = new ArrayList<>();
        hiddenVillages = hiddenStructures = ignoredPlaces = 0;
        changed = reevaluate = unsaved = false;
        quiet = waited = sinceRead = sinceSave = 0;
        banner = null;
        bannerUntil = 0;
        version++;
    }

    private boolean inRange(int chunkX, int chunkZ) {
        ChunkPos here = mc.player.chunkPosition();
        return Math.max(Math.abs(chunkX - here.x()), Math.abs(chunkZ - here.z())) <= radius.get();
    }

    /** Lines up the loaded chunks in range that are not read yet, nearest first. */
    private void queueAround() {
        pending.clear();
        for (int ring = 0; ring <= radius.get(); ring++) {
            for (int x = -ring; x <= ring; x++) {
                // Only the rim of the square: the inside came with the smaller rings
                int step = Math.abs(x) == ring ? 1 : 2 * ring;
                for (int z = -ring; z <= ring; z += Math.max(step, 1)) {
                    long key = ChunkPos.pack(center.x() + x, center.z() + z);
                    if (!scanned.contains(key) && mc.level.getChunkSource().getChunkNow(center.x() + x, center.z() + z) != null) pending.add(key);
                }
            }
        }
    }

    private void readPending() {
        if (pending.isEmpty()) return;

        long start = System.nanoTime();
        do {
            long key = pending.removeFirstLong();
            int x = ChunkPos.getX(key);
            int z = ChunkPos.getZ(key);
            LevelChunk chunk = mc.level.getChunkSource().getChunkNow(x, z);
            if (chunk == null || !inRange(x, z)) continue;

            remember(key, BaseScanner.scan(chunk));
            scanned.add(key);
        } while (!pending.isEmpty() && System.nanoTime() - start < SCAN_BUDGET_NANOS);

        worstScanNanos = Math.max(worstScanNanos, System.nanoTime() - start);
    }

    private void remember(long key, ChunkHits hits) {
        ChunkHits old = store.chunks.get(key);
        if (hits.blocks.isEmpty()) {
            if (old == null) return;
            store.chunks.remove(key);
            contentChanged();
            return;
        }

        if (old != null && old.sameBlocks(hits)) return;
        store.chunks.put(key, hits);
        contentChanged();
    }

    private void contentChanged() {
        changed = true;
        unsaved = true;
        quiet = 0;
    }

    /** Hands a copy of what is remembered to the worker to be written. */
    private void save() {
        if (!unsaved || file == null || !store.writable) return;

        BaseStore.Saved copy = store.snapshot();
        Path target = file;
        writing = WORKER.submit(() -> BaseStore.write(target, copy));
        unsaved = false;
        sinceSave = 0;
    }

    /** Writes what is still unsaved and waits until it is on disk. */
    private void flush() {
        collectWrite();
        save();
        collectWrite();
    }

    /** Waits for the write under way, if any; a failed one leaves everything to be written again. */
    private void collectWrite() {
        if (writing == null) return;

        Future<Boolean> write = writing;
        writing = null;
        try {
            if (!write.get(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) unsaved = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            unsaved = true;
        } catch (ExecutionException | TimeoutException e) {
            VitruxClient.LOG.error("[VITRUX-BASES] the file was not written", e);
            unsaved = true;
        }
    }

    // Judging what was read

    private void startGrouping() {
        changed = reevaluate = false;
        waited = sinceRead = 0;

        Set<Kind> kinds = EnumSet.noneOf(Kind.class);
        counted.forEach((kind, setting) -> {
            if (setting.get()) kinds.add(kind);
        });
        if (kinds.contains(Kind.BED)) kinds.add(Kind.STRAW_BED);

        BaseAreas.Rules rules = new BaseAreas.Rules(kinds, requirement.get().groups, hideVillages.get(), hideStructures.get());
        // Remembered chunks are never changed, only replaced: a copy of the list is enough for the other thread
        List<ChunkHits> chunks = new ArrayList<>(store.chunks.values());
        grouping = WORKER.submit(() -> BaseAreas.find(chunks, rules));
    }

    private void takeGrouping(Future<BaseAreas.Found> done) {
        grouping = null;
        BaseAreas.Found found;
        try {
            found = done.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (ExecutionException e) {
            VitruxClient.LOG.error("[VITRUX-BASES] could not group the blocks found", e.getCause());
            return;
        }

        List<Area> shown = new ArrayList<>();
        hiddenVillages = hiddenStructures = ignoredPlaces = 0;
        int signature = found.rules().counted().hashCode();
        for (Area area : found.areas()) {
            BaseAreas.judge(area, placeOf(area.point()), found);

            if (BaseAreas.isCloseTo(area, store.ignored, IGNORE_RANGE)) ignoredPlaces++;
            else if (area.hidden() == Hidden.VILLAGE) hiddenVillages++;
            else if (area.hidden() != null) hiddenStructures++;
            else {
                shown.add(area);
                signature += area.signature();
            }
        }

        bases = shown;
        sortByDistance();
        announce();
        // The tab rebuilds its list for a new version, which would swallow a click: only when the list differs
        if (signature != listed) {
            listed = signature;
            version++;
        }
    }

    private void sortByDistance() {
        bases.sort(Comparator.comparingDouble(this::distanceTo));
    }

    /** What the world says about the spot, or what it said last time when its chunk is gone. */
    private Place placeOf(BlockPos spot) {
        long key = spot.asLong();
        if (!isLoaded(spot.getX(), spot.getZ())) return rememberedPlace(spot);

        Holder<Biome> biome = mc.level.getBiome(spot);
        Place place = new Place(terrainOf(spot), biome.is(BiomeTags.HAS_IGLOO), biome.is(Biomes.DEEP_DARK));
        if (!place.equals(store.places.put(key, place))) unsaved = true;
        return place;
    }

    /** What was last seen at the spot or close to it: the spot moves a little when other kinds are counted. */
    private Place rememberedPlace(BlockPos spot) {
        Place nearest = store.places.get(spot.asLong());
        if (nearest != null) return nearest;

        nearest = Place.UNKNOWN;
        double closest = SAME_PLACE_RANGE * SAME_PLACE_RANGE;
        for (Long2ObjectMap.Entry<Place> entry : store.places.long2ObjectEntrySet()) {
            double distance = BlockPos.of(entry.getLongKey()).distSqr(spot);
            if (distance <= closest) {
                closest = distance;
                nearest = entry.getValue();
            }
        }
        return nearest;
    }

    private Terrain terrainOf(BlockPos spot) {
        // Under a ceiling there is no surface to compare with
        if (mc.level.dimensionType().hasCeiling()) return Terrain.UNKNOWN;

        if (isBuried(spot)) return Terrain.UNDERGROUND;
        if (spot.getY() - 20 >= groundAround(spot.getX(), spot.getZ()) && floats(spot)) return Terrain.SKY;
        return Terrain.SURFACE;
    }

    private boolean isLoaded(int x, int z) {
        return mc.level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
    }

    /** Whether there is natural ground over the spot, and not only a roof. */
    private boolean isBuried(BlockPos spot) {
        int top = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, spot.getX(), spot.getZ());
        BlockPos.MutableBlockPos pos = spot.mutable();
        int cover = 0;
        for (int y = spot.getY() + 1; y < top; y++) {
            if (isGround(mc.level.getBlockState(pos.setY(y))) && ++cover >= COVER_BLOCKS) return true;
        }
        return false;
    }

    private static boolean isGround(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND)
            || state.is(BlockTags.TERRACOTTA) || state.is(Blocks.GRAVEL) || state.is(Blocks.END_STONE);
    }

    /**
     * A low height of the terrain on two wide circles around the spot: a quarter of the samples are lower, so that a big
     * platform over some of them does not pass for the ground. {@link Integer#MAX_VALUE} when none can be read.
     */
    private int groundAround(int x, int z) {
        int[] heights = new int[16];
        int count = 0;
        for (int i = 0; i < heights.length; i++) {
            double angle = i * Math.PI / 4;
            int distance = i < 8 ? 32 : 48;
            int sampleX = x + (int) Math.round(Math.cos(angle) * distance);
            int sampleZ = z + (int) Math.round(Math.sin(angle) * distance);
            if (isLoaded(sampleX, sampleZ)) heights[count++] = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, sampleX, sampleZ);
        }
        if (count == 0) return Integer.MAX_VALUE;

        Arrays.sort(heights, 0, count);
        return heights[count / 4];
    }

    /** Whether there is open air under the floor of the build. */
    private boolean floats(BlockPos spot) {
        BlockPos.MutableBlockPos pos = spot.mutable().move(0, -1, 0);
        for (int floor = 0; floor < 8 && !mc.level.getBlockState(pos).isAir(); floor++) pos.move(0, -1, 0);

        int air = 0;
        while (air < 10 && pos.getY() >= mc.level.getMinY() && mc.level.getBlockState(pos).isAir()) {
            air++;
            pos.move(0, -1, 0);
        }
        return air >= 10 || pos.getY() < mc.level.getMinY();
    }

    // Warning the user

    private void announce() {
        List<Area> fresh = new ArrayList<>();
        for (Area area : bases) {
            if (BaseAreas.isCloseTo(area, store.alerted, SAME_ALERT_RANGE)) continue;
            if (!isSettled(area.point())) {
                // Looked at again after another quiet moment
                changed = true;
                quiet = 0;
                continue;
            }
            store.alerted.add(area.point().asLong());
            fresh.add(area);
        }
        if (fresh.isEmpty()) return;

        unsaved = true;
        save();

        if (alertChat.get()) {
            fresh.stream().limit(CHAT_ALERTS).forEach(this::tellInChat);
            if (fresh.size() > CHAT_ALERTS) warning("%d more possible bases: see the Base Finder tab.", fresh.size() - CHAT_ALERTS);
        }
        if (alertOnScreen.get()) {
            banner = fresh.getFirst();
            bannerOthers = fresh.size() - 1;
            bannerUntil = System.currentTimeMillis() + bannerSeconds.get() * 1000L;
            mc.gui.toastManager().addToast(new VitruxToast.Builder(title).icon(Items.CHEST).text("Possible base found!").build());
        }
    }

    private boolean isSettled(BlockPos point) {
        // Forgotten arrivals are old ones
        boolean waitedEnough = !arrivals.containsKey(ChunkPos.pack(point.getX() >> 4, point.getZ() >> 4));
        for (int x = -SETTLE_CHUNKS; x <= SETTLE_CHUNKS; x++) {
            for (int z = -SETTLE_CHUNKS; z <= SETTLE_CHUNKS; z++) {
                long key = ChunkPos.pack((point.getX() >> 4) + x, (point.getZ() >> 4) + z);
                if (pending.contains(key)) return false;
                if (!waitedEnough && arrivals.containsKey(key) && now - arrivals.get(key) < SETTLE_TICKS) return false;
            }
        }
        return true;
    }

    private void tellInChat(Area area) {
        Path shownIn = file;
        BlockPos point = area.point();
        String where = area.terrain().title.isEmpty() ? "" : area.terrain().title + ", ";

        MutableComponent message = Component.empty()
            .append(Component.literal("POSSIBLE BASE ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
            .append(link(coordinates(point), canPath() ? "Path to this spot" : "Copy the coordinates", ChatFormatting.WHITE, () -> {
                if (Objects.equals(shownIn, file)) goTo(area);
            }))
            .append(Component.literal(" (" + where + Math.round(distanceTo(area)) + " blocks): " + contents(area) + " ").withStyle(ChatFormatting.RED))
            .append(link("[Ignore]", "Never report this place again", ChatFormatting.GRAY, () -> {
                // A line clicked after leaving that world must not mark the same spot in another
                if (Objects.equals(shownIn, file)) ignore(point);
            }));

        ChatUtils.sendMsg(message);
    }

    private static MutableComponent link(String text, String hover, ChatFormatting color, Runnable action) {
        return Component.literal(text).setStyle(Style.EMPTY
            .withColor(color)
            .applyFormat(ChatFormatting.UNDERLINE)
            .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover)))
            .withClickEvent(new RunnableClickEvent(action)));
    }

    public static String coordinates(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    // Drawing

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (bases.isEmpty()) return;

        Color line = color.get();
        fill.set(line).a(line.a / 10);
        mark.set(line).a(line.a / 3);

        for (int i = 0; i < Math.min(bases.size(), DRAWN); i++) {
            Area area = bases.get(i);
            BlockPos point = area.point();

            if (boxes.get()) {
                BlockPos min = area.min();
                BlockPos max = area.max();
                event.renderer.box(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1, fill, line, ShapeMode.Both, 0);
                event.renderer.box(point, mark, line, ShapeMode.Both, 0);
            }
            if (tracers.get() && i < POINTED_AT) {
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
                    point.getX() + 0.5, point.getY() + 0.5, point.getZ() + 0.5, line);
            }
        }

        if (highlight.get()) {
            LongArrayList blocks = bases.getFirst().blocks();
            for (int i = 0; i < Math.min(blocks.size(), HIGHLIGHTED); i++) {
                long packed = blocks.getLong(i);
                int x = BlockPos.getX(packed), y = BlockPos.getY(packed), z = BlockPos.getZ(packed);
                event.renderer.box(x, y, z, x + 1, y + 1, z + 1, fill, line, ShapeMode.Lines, 0);
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        TextRenderer text = TextRenderer.get();

        if (labels.get()) {
            for (int i = 0; i < Math.min(bases.size(), POINTED_AT); i++) {
                Area area = bases.get(i);
                BlockPos point = area.point();
                Vector3d pos = new Vector3d(point.getX() + 0.5, point.getY() + 1.8, point.getZ() + 0.5);
                if (!NametagUtils.to2D(pos, 1.2, false)) continue;

                NametagUtils.begin(pos, event.graphics);
                text.begin(event.graphics);
                String title = "Possible base";
                String distance = Math.round(distanceTo(area)) + " blocks";
                text.render(title, -text.getWidth(title, true) / 2, -text.getHeight(true), LABEL, true);
                text.render(distance, -text.getWidth(distance, true) / 2, 0, WHITE, true);
                text.end();
                NametagUtils.end(event.graphics);
            }
        }

        Area announced = banner();
        if (announced != null) drawBanner(event, text, announced);
    }

    private void drawBanner(Render2DEvent event, TextRenderer text, Area area) {
        String title = "POSSIBLE BASE  " + coordinates(area.point());
        StringJoiner detail = new StringJoiner("  |  ");
        detail.add(Math.round(distanceTo(area)) + " blocks");
        if (!area.terrain().title.isEmpty()) detail.add(area.terrain().title);
        detail.add(contents(area));
        if (bannerOthers > 0) detail.add(bannerOthers + " more");

        double screenWidth = mc.getWindow().getWidth();
        double top = mc.getWindow().getHeight() * 0.16;
        double pad = 12;

        text.begin(event.graphics, TITLE_SCALE, true, false);
        double titleWidth = text.getWidth(title, true);
        double titleHeight = text.getHeight(true);
        text.end();
        text.begin(event.graphics, 1, true, false);
        double detailWidth = text.getWidth(detail.toString(), true);
        double detailHeight = text.getHeight(true);
        text.end();

        double width = Math.max(titleWidth, detailWidth) + 2 * pad;
        double height = titleHeight + detailHeight + 2 * pad;
        double left = (screenWidth - width) / 2;

        Renderer2D.COLOR.begin();
        Renderer2D.COLOR.quad(left, top, width, height, BANNER);
        Renderer2D.COLOR.boxLines(left, top, width, height, BANNER_EDGE);
        Renderer2D.COLOR.render();

        text.begin(event.graphics, TITLE_SCALE);
        text.render(title, (screenWidth - titleWidth) / 2, top + pad, WHITE, true);
        text.end();
        text.begin(event.graphics);
        text.render(detail.toString(), (screenWidth - detailWidth) / 2, top + pad + titleHeight, PALE, true);
        text.end();
    }
}
