/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.systems.modules.world;

import com.google.common.reflect.TypeToken;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.vexora.client.VexoraClient;
import dev.vexora.client.events.render.Render3DEvent;
import dev.vexora.client.events.world.ChunkDataEvent;
import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.WindowScreen;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.gui.widgets.containers.WHorizontalList;
import dev.vexora.client.gui.widgets.containers.WTable;
import dev.vexora.client.gui.widgets.containers.WVerticalList;
import dev.vexora.client.gui.widgets.pressable.WButton;
import dev.vexora.client.gui.widgets.pressable.WCheckbox;
import dev.vexora.client.gui.widgets.pressable.WMinus;
import dev.vexora.client.pathing.PathManagers;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.utils.Utils;
import dev.vexora.client.utils.misc.Keybind;
import dev.vexora.client.utils.misc.text.RunnableClickEvent;
import dev.vexora.client.utils.network.VexoraExecutor;
import dev.vexora.client.utils.player.ChatUtils;
import dev.vexora.client.utils.render.VexoraToast;
import dev.vexora.client.utils.render.RenderUtils;
import dev.vexora.client.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.Vec3;
import org.apache.commons.lang3.StringUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

public class StashFinder extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private static final List<Block> DEFAULT_SUPPORT_BLOCK_BLACKLIST = List.of(
        Blocks.COPPER_BLOCK.weathering().oxidized(),
        Blocks.CUT_COPPER.weathering().oxidized(),
        Blocks.TUFF_BRICKS,
        Blocks.COPPER_BLOCK.waxed().unaffected(),
        Blocks.COPPER_BLOCK.waxed().oxidized(),
        Blocks.CUT_COPPER.waxed().oxidized(),
        Blocks.BARREL,
        Blocks.COPPER_BULB.waxed().unaffected()
    );

    private final Setting<List<BlockEntityType<?>>> storageBlocks = sgGeneral.add(new StorageBlockListSetting.Builder()
        .name("storage-blocks")
        .description("Select the storage blocks to search for.")
        .defaultValue(StorageBlockListSetting.STORAGE_BLOCKS)
        .build()
    );

    private final Setting<Integer> minimumStorageCount = sgGeneral.add(new IntSetting.Builder()
        .name("minimum-storage-count")
        .description("The minimum amount of storage blocks in a chunk to record the chunk.")
        .defaultValue(4)
        .min(1)
        .sliderMin(1)
        .build()
    );

    private final Setting<List<Block>> blacklistedBlocks = sgGeneral.add(new BlockListSetting.Builder()
        .name("blacklisted-support-blocks")
        .description("Blocks that prevent counting a storage block entity when it sits on them.")
        .defaultValue(DEFAULT_SUPPORT_BLOCK_BLACKLIST)
        .build()
    );

    private final Setting<Integer> minimumDistance = sgGeneral.add(new IntSetting.Builder()
        .name("minimum-distance")
        .description("The minimum distance you must be from spawn to record a certain chunk.")
        .defaultValue(0)
        .min(0)
        .sliderMax(10000)
        .build()
    );

    private final Setting<Boolean> sendNotifications = sgGeneral.add(new BoolSetting.Builder()
        .name("notifications")
        .description("Sends Minecraft notifications when new stashes are found.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Mode> notificationMode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("notification-mode")
        .description("The mode to use for notifications.")
        .defaultValue(Mode.Both)
        .visible(sendNotifications::get)
        .build()
    );

    private final Setting<Boolean> renderTracer = sgRender.add(new BoolSetting.Builder()
        .name("render-tracer")
        .description("Renders a tracer to the last found stash.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> traceColor = sgRender.add(new ColorSetting.Builder()
        .name("tracer-color")
        .description("Color of the stash tracer.")
        .defaultValue(new SettingColor(255, 215, 0, 255))
        .visible(renderTracer::get)
        .build()
    );

    private final Setting<Integer> traceArrivalDistance = sgRender.add(new IntSetting.Builder()
        .name("tracer-hide-at-distance")
        .description("Hide the trace when you are this close to the stash.")
        .defaultValue(16)
        .min(1)
        .sliderMin(1)
        .sliderMax(50)
        .visible(renderTracer::get)
        .build()
    );

    private final Setting<Integer> traceMaxDistance = sgRender.add(new IntSetting.Builder()
        .name("tracer-max-distance")
        .description("Hide the trace when you are farther than this distance from the stash.")
        .defaultValue(2000)
        .min(10)
        .sliderMin(50)
        .sliderMax(10000)
        .visible(renderTracer::get)
        .build()
    );

    private final Setting<Boolean> renderChunkColumn = sgRender.add(new BoolSetting.Builder()
        .name("render-chunk-column")
        .description("Renders a vertical column at the center of traced chunks.")
        .defaultValue(false)
        .build()
    );

    private final Setting<SettingColor> traceColumnColor = sgRender.add(new ColorSetting.Builder()
        .name("chunk-column-color")
        .description("Color of the stash tracer column.")
        .defaultValue(new SettingColor(255, 215, 0, 100))
        .visible(renderChunkColumn::get)
        .build()
    );

    private final Setting<Keybind> clearTracesBind = sgRender.add(new KeybindSetting.Builder()
        .name("clear-traces-bind")
        .description("Keybind to clear all stash traces.")
        .defaultValue(Keybind.none())
        .build()
    );

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private record CsvField(String name, ToIntFunction<Chunk> getter, ObjIntConsumer<Chunk> setter) {
        public CsvField(String name, ToIntFunction<Chunk> getter) {
            this(name, getter, null);
        }
    }

    private static final List<CsvField> CSV_FIELDS = List.of(
        new CsvField("x", c -> c.chunkPos.x()),
        new CsvField("z", c -> c.chunkPos.z()),
        new CsvField("chests", c -> c.chests, (c, v) -> c.chests = v),
        new CsvField("barrels", c -> c.barrels, (c, v) -> c.barrels = v),
        new CsvField("shulkers", c -> c.shulkers, (c, v) -> c.shulkers = v),
        new CsvField("enderChests", c -> c.enderChests, (c, v) -> c.enderChests = v),
        new CsvField("furnaces", c -> c.furnaces, (c, v) -> c.furnaces = v),
        new CsvField("dispensersDroppers", c -> c.dispensersDroppers, (c, v) -> c.dispensersDroppers = v),
        new CsvField("hoppers", c -> c.hoppers, (c, v) -> c.hoppers = v)
    );

    private final Map<ChunkPos, Vec3> tracerPositions = new HashMap<>();
    public List<Chunk> chunks = new ArrayList<>();

    /** Where the list of the world it was loaded in is saved, or null before the first load. */
    private Path folder;
    private boolean unsaved;
    private Future<?> pendingWrite;
    /** Set by the writer thread: the list on disk is not the one last handed to it, so it is written again. */
    private volatile boolean writeFailed;
    private int saveTimer;

    public StashFinder() {
        super(Categories.XRay, "stash-finder", "Searches loaded chunks for storage blocks. Saves to <your minecraft folder>/vexora-client");
    }

    @Override
    public void onActivate() {
        load();
    }

    @Override
    public void onDeactivate() {
        // Also runs when the world is left or the game closes: wait, or the last finds are lost
        awaitWrite();
        if (unsaved || writeFailed) {
            flush();
            awaitWrite();
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        // Travelling finds chunk after chunk: write the list every few seconds, not at each of them
        if ((unsaved || writeFailed) && ++saveTimer >= 100) flush();

        if (!clearTracesBind.get().isPressed()) return;
        tracerPositions.clear();
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        // Check the distance.
        double chunkXAbs = Math.abs(event.chunk().getPos().x() * 16);
        double chunkZAbs = Math.abs(event.chunk().getPos().z() * 16);
        if (Math.sqrt(chunkXAbs * chunkXAbs + chunkZAbs * chunkZAbs) < minimumDistance.get()) return;

        Chunk chunk = new Chunk(event.chunk().getPos());

        List<Block> blockBlacklist = blacklistedBlocks.get();

        for (BlockEntity blockEntity : event.chunk().getBlockEntities().values()) {
            if (!storageBlocks.get().contains(blockEntity.getType())) continue;

            if (!blockBlacklist.isEmpty()) {
                BlockPos below = blockEntity.getBlockPos().below();
                if (blockBlacklist.contains(event.chunk().getBlockState(below).getBlock())) continue;
            }

            switch (blockEntity) {
                case ChestBlockEntity _ -> chunk.chests++;
                case BarrelBlockEntity _ -> chunk.barrels++;
                case ShulkerBoxBlockEntity _ -> chunk.shulkers++;
                case EnderChestBlockEntity _ -> chunk.enderChests++;
                case AbstractFurnaceBlockEntity _ -> chunk.furnaces++;
                case DispenserBlockEntity _ -> chunk.dispensersDroppers++;
                case HopperBlockEntity _ -> chunk.hoppers++;
                default -> {
                    // Do not track other block entities
                }
            }
        }

        if (chunk.getTotal() >= minimumStorageCount.get()) {
            Chunk prevChunk = null;
            int i = chunks.indexOf(chunk);

            if (i < 0) chunks.add(chunk);
            else prevChunk = chunks.set(i, chunk);

            if (renderTracer.get()) {
                double y = mc.player != null ? mc.player.getEyeY() : 0.0;
                tracerPositions.put(chunk.chunkPos, new Vec3(chunk.chunkPos.getMiddleBlockX(), y, chunk.chunkPos.getMiddleBlockZ()));
            }

            unsaved = true;

            if (sendNotifications.get() && (!chunk.equals(prevChunk) || !chunk.countsEqual(prevChunk))) {
                switch (notificationMode.get()) {
                    case Chat -> sendChatNotification(chunk);
                    case Toast -> {
                        VexoraToast toast = new VexoraToast.Builder(title).icon(Items.CHEST).text("Found Stash!").build();
                        mc.gui.toastManager().addToast(toast);
                    }
                    case Both -> {
                        sendChatNotification(chunk);
                        VexoraToast toast = new VexoraToast.Builder(title).icon(Items.CHEST).text("Found Stash!").build();
                        mc.gui.toastManager().addToast(toast);
                    }
                }
            }
        }
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        // Sort
        chunks.sort(Comparator.comparingInt(value -> -value.getTotal()));

        WVerticalList list = theme.verticalList();

        // Clear buttons
        WHorizontalList hl = theme.horizontalList();
        WButton clear = hl.add(theme.button("Clear Chunks")).widget();
        WButton resetTracers = hl.add(theme.button("Reset Tracers")).widget();

        list.add(hl);

        WTable table = new WTable();
        if (!chunks.isEmpty()) list.add(table);

        clear.action = () -> {
            chunks.clear();
            table.clear();
            tracerPositions.clear();

            flush();
            if (!isActive()) awaitWrite();
        };

        resetTracers.action = () -> {
            table.clear();
            tracerPositions.clear();
            fillTable(theme, table);
        };

        // Chunks
        fillTable(theme, table);

        return list;
    }

    private void fillTable(GuiTheme theme, WTable table) {
        for (Chunk chunk : chunks) {
            table.add(theme.label("Pos: " + chunk.chunkPos.getMiddleBlockX() + ", " + chunk.chunkPos.getMiddleBlockZ())).padRight(10);
            table.add(theme.label("Total: " + chunk.getTotal())).padRight(10);

            WCheckbox visible = table.add(theme.checkbox(tracerPositions.containsKey(chunk.chunkPos))).widget();
            visible.action = () -> {
                if (visible.checked) {
                    double y = mc.player != null ? mc.player.getEyeY() : 0.0;
                    tracerPositions.put(chunk.chunkPos, new Vec3(chunk.chunkPos.getMiddleBlockX(), y, chunk.chunkPos.getMiddleBlockZ()));
                } else tracerPositions.remove(chunk.chunkPos);
            };

            WButton open = table.add(theme.button("Open")).widget();
            open.action = () -> mc.gui.setScreen(new ChunkScreen(theme, chunk));

            WButton gotoBtn = table.add(theme.button("Goto")).widget();
            gotoBtn.action = () -> PathManagers.get().moveTo(new BlockPos(chunk.chunkPos.getMiddleBlockX(), 0, chunk.chunkPos.getMiddleBlockZ()), true);

            WMinus delete = table.add(theme.minus()).widget();
            delete.action = () -> {
                if (chunks.remove(chunk)) {
                    tracerPositions.remove(chunk.chunkPos);
                    table.clear();
                    fillTable(theme, table);

                    flush();
                    // Switched off, nothing else would wait for this write
                    if (!isActive()) awaitWrite();
                }
            };

            table.row();
        }
    }

    private void load() {
        // A list still being written may be the very one about to be read
        awaitWrite();
        Path world = Path.of(VexoraClient.FOLDER.getPath(), "stashes", Utils.getFileWorldName());

        // A list of this world that never reached the disk is newer than the one there: try again, and keep it if needed
        if (writeFailed && world.equals(folder)) {
            flush();
            awaitWrite();
            if (writeFailed) return;
        }
        writeFailed = false;

        // Nothing of the world left before may be carried into this one
        chunks = new ArrayList<>();
        tracerPositions.clear();
        boolean loaded = false;
        folder = world;
        unsaved = false;
        saveTimer = 0;

        // Try to load json
        Path jsonFile = folder.resolve("stashes.json");
        if (Files.exists(jsonFile)) {
            try (BufferedReader reader = Files.newBufferedReader(jsonFile)) {
                chunks = GSON.fromJson(reader, new TypeToken<List<Chunk>>() {
                }.getType());
                loaded = true;
            } catch (Exception _) {
                if (chunks == null) chunks = new ArrayList<>();
            }
        }

        // Try to load csv
        Path csvFile = folder.resolve("stashes.csv");
        if (!loaded && Files.exists(csvFile)) {
            try (BufferedReader reader = Files.newBufferedReader(csvFile)) {
                reader.readLine(); // Skip header

                String line;
                while ((line = reader.readLine()) != null) {
                    String[] values = StringUtils.split(line, ',');
                    if (values.length != CSV_FIELDS.size()) {
                        throw new IllegalStateException("Invalid CSV row length: expected " + CSV_FIELDS.size() + ", got " + values.length);
                    }

                    Chunk chunk = new Chunk(new ChunkPos(Integer.parseInt(values[0]), Integer.parseInt(values[1])));

                    for (int i = 2; i < CSV_FIELDS.size(); i++) {
                        CSV_FIELDS.get(i).setter().accept(chunk, Integer.parseInt(values[i]));
                    }

                    chunks.add(chunk);
                }
            } catch (Exception _) {
                if (chunks == null) chunks = new ArrayList<>();
            }
        }
    }

    private void flush() {
        if (folder == null) return;
        unsaved = false;
        saveTimer = 0;

        // The entries are not changed once found, so a copy of the list is enough
        List<Chunk> snapshot = new ArrayList<>(chunks);
        Path target = folder;
        pendingWrite = VexoraExecutor.write(() -> {
            try {
                Files.createDirectories(target);
                save(target.resolve("stashes.json"), writer -> GSON.toJson(snapshot, writer));
                save(target.resolve("stashes.csv"), writer -> {
                    writer.write(CSV_FIELDS.stream().map(CsvField::name).collect(Collectors.joining(",")));
                    writer.newLine();
                    for (Chunk chunk : snapshot) chunk.write(writer);
                });
                writeFailed = false;
            } catch (IOException e) {
                writeFailed = true;
                VexoraClient.LOG.error("Error while writing the stash list", e);
            }
        });
    }

    private void awaitWrite() {
        if (pendingWrite == null) return;

        try {
            pendingWrite.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            VexoraClient.LOG.error("The stash list was not written in time", e);
        }
    }

    /** Writes next to the file and then replaces it, so that a game that dies in the middle leaves the old list. */
    private static void save(Path file, Content content) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try (BufferedWriter writer = Files.newBufferedWriter(temporary)) {
            content.write(writer);
        }
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private interface Content {
        void write(BufferedWriter writer) throws IOException;
    }

    @Override
    public String getInfoString() {
        return String.valueOf(chunks.size());
    }

    private void sendChatNotification(Chunk chunk) {
        MutableComponent coords = Component.literal(chunk.chunkPos.getMiddleBlockX() + ", " + chunk.chunkPos.getMiddleBlockZ())
            .setStyle(Style.EMPTY
                .withColor(ChatFormatting.WHITE)
                .applyFormat(ChatFormatting.UNDERLINE)
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Path to stash")))
                .withClickEvent(new RunnableClickEvent(() -> PathManagers.get().moveTo(new BlockPos(chunk.chunkPos.getMiddleBlockX(), 0, chunk.chunkPos.getMiddleBlockZ()), true))));

        MutableComponent message = Component.literal("Found stash at ")
            .withStyle(ChatFormatting.GRAY)
            .append(Component.literal("[").withStyle(ChatFormatting.GRAY))
            .append(coords)
            .append(Component.literal("]").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(".").withStyle(ChatFormatting.GRAY));

        ChatUtils.sendMsg(message);
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (tracerPositions.isEmpty() || mc.player == null) return;

        double playerX = mc.player.getX();
        double playerZ = mc.player.getZ();

        tracerPositions.entrySet().removeIf(entry -> {
            Vec3 pos = entry.getValue();
            double horizontalDist = Math.hypot(pos.x - playerX, pos.z - playerZ);
            return horizontalDist <= traceArrivalDistance.get();
        });

        if (!renderTracer.get() && !renderChunkColumn.get()) return;

        for (Vec3 pos : tracerPositions.values()) {
            double horizontalDist = Math.hypot(pos.x - playerX, pos.z - playerZ);
            if (horizontalDist > traceMaxDistance.get()) continue;

            if (renderTracer.get()) {
                event.renderer.line(
                    RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z, pos.x, mc.player.getEyeY(), pos.z, traceColor.get()
                );
            }

            if (renderChunkColumn.get()) {
                double x1 = pos.x - 0.5;
                double x2 = pos.x + 0.5;
                double z1 = pos.z - 0.5;
                double z2 = pos.z + 0.5;

                int bottomY = mc.level.getMinY();
                int topY = bottomY + mc.level.dimensionType().height();

                event.renderer.line(x1, bottomY, z1, x1, topY, z1, traceColumnColor.get());
                event.renderer.line(x1, bottomY, z2, x1, topY, z2, traceColumnColor.get());
                event.renderer.line(x2, bottomY, z1, x2, topY, z1, traceColumnColor.get());
                event.renderer.line(x2, bottomY, z2, x2, topY, z2, traceColumnColor.get());
            }
        }
    }

    public enum Mode {
        Chat,
        Toast,
        Both
    }

    public static class Chunk {
        public final ChunkPos chunkPos;
        public int chests, barrels, shulkers, enderChests, furnaces, dispensersDroppers, hoppers;

        public Chunk(ChunkPos chunkPos) {
            this.chunkPos = chunkPos;
        }

        public int getTotal() {
            return chests + barrels + shulkers + enderChests + furnaces + dispensersDroppers + hoppers;
        }

        public void write(BufferedWriter writer) throws IOException {
            String line = CSV_FIELDS.stream()
                .map(field -> String.valueOf(field.getter().applyAsInt(this)))
                .collect(Collectors.joining(","));
            writer.write(line);
            writer.newLine();
        }

        public boolean countsEqual(Chunk c) {
            if (c == null) return false;
            return chests == c.chests && barrels == c.barrels && shulkers == c.shulkers && enderChests == c.enderChests && furnaces == c.furnaces && dispensersDroppers == c.dispensersDroppers && hoppers == c.hoppers;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            Chunk chunk = (Chunk) o;
            return Objects.equals(chunkPos, chunk.chunkPos);
        }

        @Override
        public int hashCode() {
            return Objects.hash(chunkPos);
        }
    }

    private static class ChunkScreen extends WindowScreen {
        private final Chunk chunk;

        public ChunkScreen(GuiTheme theme, Chunk chunk) {
            super(theme, "Chunk at " + chunk.chunkPos.getMiddleBlockX() + ", " + chunk.chunkPos.getMiddleBlockZ());

            this.chunk = chunk;
        }

        @Override
        public void initWidgets() {
            WTable t = add(theme.table()).expandX().widget();

            // Total
            t.add(theme.label("Total:"));
            t.add(theme.label(chunk.getTotal() + ""));
            t.row();

            t.add(theme.horizontalSeparator()).expandX();
            t.row();

            // Separate
            t.add(theme.label("Chests:"));
            t.add(theme.label(chunk.chests + ""));
            t.row();

            t.add(theme.label("Barrels:"));
            t.add(theme.label(chunk.barrels + ""));
            t.row();

            t.add(theme.label("Shulkers:"));
            t.add(theme.label(chunk.shulkers + ""));
            t.row();

            t.add(theme.label("Ender Chests:"));
            t.add(theme.label(chunk.enderChests + ""));
            t.row();

            t.add(theme.label("Furnaces:"));
            t.add(theme.label(chunk.furnaces + ""));
            t.row();

            t.add(theme.label("Dispensers and droppers:"));
            t.add(theme.label(chunk.dispensersDroppers + ""));
            t.row();

            t.add(theme.label("Hoppers:"));
            t.add(theme.label(chunk.hoppers + ""));
        }
    }
}
