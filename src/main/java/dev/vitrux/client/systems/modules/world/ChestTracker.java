/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.entity.player.InteractBlockEvent;
import dev.vitrux.client.events.entity.player.InteractEntityEvent;
import dev.vitrux.client.events.packets.InventoryEvent;
import dev.vitrux.client.events.render.Render3DEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.gui.GuiTheme;
import dev.vitrux.client.gui.widgets.WWidget;
import dev.vitrux.client.gui.widgets.containers.WTable;
import dev.vitrux.client.gui.widgets.containers.WVerticalList;
import dev.vitrux.client.gui.widgets.input.WTextBox;
import dev.vitrux.client.gui.widgets.pressable.WButton;
import dev.vitrux.client.renderer.ShapeMode;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.network.VitruxExecutor;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.render.RenderUtils;
import dev.vitrux.client.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class ChestTracker extends Module {
    private static final Gson GSON = new Gson();
    /** A window opening this long after a click on a container belongs to it, in ticks. */
    private static final int CLICK_PATIENCE = 40;
    private static final int MAX_RESULTS = 50;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<List<Item>> highlight = sgGeneral.add(new ItemListSetting.Builder()
        .name("highlight")
        .description("Containers holding one of these items are marked in the world.")
        .build()
    );

    private final Setting<Boolean> tracers = sgGeneral.add(new BoolSetting.Builder()
        .name("tracers")
        .description("Draws a line to the marked containers.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> color = sgGeneral.add(new ColorSetting.Builder()
        .name("color")
        .description("Color of the marks.")
        .defaultValue(new SettingColor(255, 190, 60, 80))
        .build()
    );

    private final Map<String, Entry> entries = new HashMap<>();
    private Path file;
    private Future<?> pendingWrite;

    private BlockPos clicked;
    private int clickAge;
    private int containerId = -1;
    private BlockPos open;
    private volatile int filledContainer = -1;

    public ChestTracker() {
        super(Categories.World, "chest-tracker", "Remembers what is in the containers you open and finds items again.");
    }

    @Override
    public void onActivate() {
        clicked = null;
        containerId = -1;
        filledContainer = -1;
        load();
    }

    private void load() {
        awaitWrite();
        entries.clear();
        file = null;
        if (!Utils.canUpdate()) return;

        file = Path.of(VitruxClient.FOLDER.getPath(), "chests", Utils.getFileWorldName() + ".json");

        if (!Files.exists(file)) return;
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            List<Entry> saved = GSON.fromJson(reader, new TypeToken<List<Entry>>() {
            }.getType());
            if (saved != null) for (Entry entry : saved) entries.put(entry.key(), entry);
        } catch (Exception e) {
            VitruxClient.LOG.error("Error while reading the chest list", e);
        }
    }

    @Override
    public void onDeactivate() {
        // Also runs when the world is left or the game closes
        awaitWrite();
    }

    @Override
    public String getInfoString() {
        return String.valueOf(entries.size());
    }

    @EventHandler
    private void onInteractBlock(InteractBlockEvent event) {
        // Sneaking with something in hand places or uses it instead of opening the block
        if (mc.player.isSecondaryUseActive() && !(mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty())) return;

        BlockPos pos = event.result.getBlockPos();
        BlockEntity entity = mc.level.getBlockEntity(pos);
        if (entity instanceof Container) {
            clicked = pos.immutable();
            clickAge = 0;
        }
        // Another block with a window of its own, like an ender chest. Placing on a plain block changes nothing
        else if (entity != null) clicked = null;
    }

    @EventHandler
    private void onInteractEntity(InteractEntityEvent event) {
        // A chest minecart or a villager: whatever opens now is not the block clicked before
        clicked = null;
    }

    @EventHandler
    private void onInventory(InventoryEvent event) {
        filledContainer = event.packet.containerId();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (clicked != null && ++clickAge > CLICK_PATIENCE) clicked = null;

        AbstractContainerMenu menu = mc.player.containerMenu;
        if (menu == mc.player.inventoryMenu) {
            if (open != null) save();
            open = null;
            containerId = -1;
            filledContainer = -1;
            return;
        }

        if (menu.containerId != containerId) {
            if (open != null) save();
            containerId = menu.containerId;
            open = isStorage(menu) ? clicked : null;
            clicked = null;
        }

        // Read while open, once the contents have arrived, so the last look is what stays
        if (open != null && filledContainer == containerId) record(menu, open);
    }

    private static boolean isStorage(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu || menu instanceof DispenserMenu;
    }

    private void record(AbstractContainerMenu menu, BlockPos pos) {
        Map<String, Integer> items = new HashMap<>();

        for (Slot slot : menu.slots) {
            if (slot.container == mc.player.getInventory()) continue;
            count(items, slot.getItem());
        }

        Entry entry = new Entry();
        BlockPos key = firstHalf(pos);
        entry.x = key.getX();
        entry.y = key.getY();
        entry.z = key.getZ();
        entry.dimension = PlayerUtils.getDimension().name();
        entry.items = items;

        if (items.isEmpty()) entries.remove(entry.key());
        else entries.put(entry.key(), entry);
    }

    private static void count(Map<String, Integer> items, ItemStack stack) {
        if (stack.isEmpty()) return;
        items.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);

        // What is inside a shulker box counts as being in the container too
        ItemContainerContents inside = stack.get(DataComponents.CONTAINER);
        if (inside != null) inside.nonEmptyItemCopyStream().forEach(item -> count(items, item));
    }

    /** A double chest is one container: both halves are kept under the same spot. */
    private BlockPos firstHalf(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return pos;

        BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
        return other.asLong() < pos.asLong() ? other : pos;
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (highlight.get().isEmpty()) return;

        List<String> wanted = new ArrayList<>();
        for (Item item : highlight.get()) wanted.add(BuiltInRegistries.ITEM.getKey(item).toString());
        String dimension = PlayerUtils.getDimension().name();

        for (Entry entry : entries.values()) {
            if (!entry.dimension.equals(dimension) || wanted.stream().noneMatch(entry.items::containsKey)) continue;

            event.renderer.box(entry.x, entry.y, entry.z, entry.x + 1, entry.y + 1, entry.z + 1, color.get(), color.get(), ShapeMode.Both, 0);
            if (tracers.get()) {
                event.renderer.line(RenderUtils.center.x, RenderUtils.center.y, RenderUtils.center.z,
                    entry.x + 0.5, entry.y + 0.5, entry.z + 0.5, color.get());
            }
        }
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        // While off, the list in memory may be empty or of the world played before
        if (!isActive()) load();

        WVerticalList list = theme.verticalList();

        WTextBox search = list.add(theme.textBox("", "Search an item")).expandX().widget();
        WTable table = list.add(theme.table()).expandX().widget();
        WButton forget = list.add(theme.button("Forget all")).widget();

        search.action = () -> fill(theme, table, search.get());
        forget.action = () -> {
            entries.clear();
            table.clear();
            save();
        };

        fill(theme, table, "");
        return list;
    }

    private void fill(GuiTheme theme, WTable table, String query) {
        table.clear();
        String needle = query.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (needle.isEmpty()) return;

        record Match(Entry entry, String item, int count) {
        }

        List<Match> matches = new ArrayList<>();
        for (Entry entry : entries.values()) {
            entry.items.forEach((item, count) -> {
                if (item.substring(item.indexOf(':') + 1).contains(needle)) matches.add(new Match(entry, item, count));
            });
        }
        matches.sort(Comparator.<Match>comparingInt(Match::count).reversed());

        for (Match match : matches.subList(0, Math.min(MAX_RESULTS, matches.size()))) {
            table.add(theme.label(match.item().substring(match.item().indexOf(':') + 1).replace('_', ' ') + " x" + match.count()));
            table.add(theme.label(match.entry().x + ", " + match.entry().y + ", " + match.entry().z + " (" + match.entry().dimension + ")"));
            table.row();
        }
    }

    private void save() {
        if (file == null) return;

        // Entries are replaced, never changed, so a copy of the list is enough
        List<Entry> snapshot = new ArrayList<>(entries.values());
        Path target = file;
        pendingWrite = VitruxExecutor.write(() -> {
            try {
                Files.createDirectories(target.getParent());
                Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
                try (BufferedWriter writer = Files.newBufferedWriter(temporary)) {
                    GSON.toJson(snapshot, writer);
                }
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                VitruxClient.LOG.error("Error while writing the chest list", e);
            }
        });
    }

    private void awaitWrite() {
        // A window still open has not been saved yet
        if (open != null) {
            open = null;
            save();
        }
        if (pendingWrite == null) return;

        try {
            pendingWrite.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            VitruxClient.LOG.error("The chest list was not written in time", e);
        }
    }

    private static class Entry {
        private int x, y, z;
        private String dimension;
        private Map<String, Integer> items;

        private String key() {
            return dimension + ' ' + x + ' ' + y + ' ' + z;
        }
    }
}
