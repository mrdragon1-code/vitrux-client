/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render;

import dev.vitrux.client.events.render.Render3DEvent;
import dev.vitrux.client.events.world.BlockUpdateEvent;
import dev.vitrux.client.events.world.ChunkDataEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.renderer.ShapeMode;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.network.VitruxExecutor;
import dev.vitrux.client.utils.render.NametagUtils;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;
import dev.vitrux.client.utils.world.Dir;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ShortMap;
import it.unimi.dsi.fastutil.longs.Long2ShortOpenHashMap;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Draws what was built under the ground, block by block, so that the shape of rooms, stairs and corridors shows through
 * the rock. A block counts when it is one people craft or place and there is enough natural ground above it: a house on
 * the surface has none. Structures of the game are told by blocks only they have, and their materials are left out
 * around them.
 */
public class StructureXray extends Module {
    private static final int MAX_PENDING = 8;

    // What is known of a block, packed in a short: its group, the structures that build with it, the structures it
    // gives away, and whether it is natural ground
    private static final int GROUP = 0b111;
    private static final int WALL = 1, ACCESS = 2, STORAGE = 3, UTILITY = 4, REDSTONE = 5, LIGHT = 6;
    private static final int MINESHAFT = 1, STRONGHOLD = 2, DUNGEON = 4, ANCIENT_CITY = 8, TRIAL_CHAMBER = 16;
    private static final int PALETTE_SHIFT = 3, MARKER_SHIFT = 8, STRUCTURES = 0b11111;
    private static final int NATURAL = 1 << 13;

    private static Map<Block, Short> kinds;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("radius")
        .description("How many chunks around you are drawn.")
        .defaultValue(6)
        .range(1, 16)
        .sliderRange(1, 16)
        .build()
    );

    private final Setting<Integer> cover = sgGeneral.add(new IntSetting.Builder()
        .name("cover")
        .description("How many blocks of natural ground must be above a block for it to count as buried.")
        .defaultValue(3)
        .range(0, 30)
        .sliderRange(0, 30)
        .onChanged(_ -> rescan())
        .build()
    );

    private final Setting<Boolean> hideStructures = sgGeneral.add(new BoolSetting.Builder()
        .name("hide-generated-structures")
        .description("Leaves out mineshafts, strongholds, dungeons, ancient cities and trial chambers.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> walls = sgGeneral.add(new BoolSetting.Builder()
        .name("walls")
        .description("Draws building blocks too, not only what is inside.")
        .defaultValue(true)
        .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("How the blocks are rendered.")
        .defaultValue(ShapeMode.Both)
        .build()
    );

    private final List<Setting<SettingColor>> colors = List.of(
        color("wall-color", "Color of walls, floors and other building blocks.", 120, 180, 255),
        color("access-color", "Color of doors, stairs and ladders.", 120, 255, 140),
        color("storage-color", "Color of chests, barrels and shulker boxes.", 255, 170, 40),
        color("utility-color", "Color of beds, furnaces and work blocks.", 210, 120, 255),
        color("redstone-color", "Color of redstone.", 255, 70, 70),
        color("light-color", "Color of torches and lanterns.", 255, 240, 120)
    );

    private final Long2ObjectMap<Found> chunks = new Long2ObjectOpenHashMap<>();
    private final List<ChunkAccess> missing = new ArrayList<>();
    private final AtomicInteger pending = new AtomicInteger();
    private final Color side = new Color(), line = new Color();

    public StructureXray() {
        super(Categories.XRay, "structure-xray", "Shows the shape of what is built under the ground.");
    }

    private Setting<SettingColor> color(String name, String description, int r, int g, int b) {
        return sgRender.add(new ColorSetting.Builder()
            .name(name)
            .description(description)
            .defaultValue(new SettingColor(r, g, b, 200))
            .build()
        );
    }

    @Override
    public void onActivate() {
        // Filled before the first scan and only read afterwards
        if (kinds == null) kinds = classifyAll();
        chunks.clear();
    }

    @Override
    public void onDeactivate() {
        chunks.clear();
    }

    private void rescan() {
        for (Found found : chunks.values()) found.stale = true;
    }

    // Reading the chunks

    @EventHandler
    private void onTick(TickEvent.Post event) {
        ChunkPos centre = mc.player.chunkPosition();
        int range = radius.get();

        for (Found found : chunks.values()) found.loaded = false;
        missing.clear();

        for (ChunkAccess chunk : Utils.chunks(true)) {
            ChunkPos pos = chunk.getPos();
            if (Math.abs(pos.x() - centre.x()) > range || Math.abs(pos.z() - centre.z()) > range) continue;

            Found found = chunks.get(pos.pack());
            if (found != null) found.loaded = true;
            if (found == null || (found.stale && !found.reading)) missing.add(chunk);
        }

        chunks.values().removeIf(found -> !found.loaded);

        int free = MAX_PENDING - pending.get();
        if (free > 0 && !missing.isEmpty()) {
            // The nearest chunks first
            missing.sort(Comparator.comparingInt(chunk -> chunk.getPos().distanceSquared(centre)));
            for (ChunkAccess chunk : missing.subList(0, Math.min(free, missing.size()))) read(chunk);
        }

        updateStructures();
    }

    private void read(ChunkAccess chunk) {
        Found found = chunks.computeIfAbsent(chunk.getPos().pack(), _ -> new Found());
        found.loaded = true;
        found.stale = false;
        found.reading = true;
        int needed = cover.get();

        pending.incrementAndGet();
        VitruxExecutor.scan(() -> {
            try {
                search(chunk, needed, found);
            } catch (RuntimeException e) {
                // The game changed the chunk while it was being read: read it again
                found.stale = true;
            } finally {
                found.reading = false;
                pending.decrementAndGet();
            }
        });
    }

    private static void search(ChunkAccess chunk, int needed, Found found) {
        LevelChunkSection[] sections = chunk.getSections();
        boolean any = false;
        for (LevelChunkSection section : sections) {
            if (!section.hasOnlyAir() && section.maybeHas(state -> (info(state) & ~NATURAL) != 0)) {
                any = true;
                break;
            }
        }

        Long2ShortMap blocks = new Long2ShortOpenHashMap();
        int markers = 0;

        if (any) {
            int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
            int[] heights = new int[sections.length * 16];
            short[] infos = new short[heights.length];
            int[] below = new int[heights.length];

            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int natural = 0, count = 0;

                    for (int i = 0; i < sections.length; i++) {
                        if (sections[i].hasOnlyAir()) continue;
                        int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));

                        for (int y = 0; y < 16; y++) {
                            short info = info(sections[i].getBlockState(x, y, z));
                            if ((info & NATURAL) != 0) {
                                natural++;
                                continue;
                            }

                            markers |= (info >> MARKER_SHIFT) & STRUCTURES;
                            if ((info & GROUP) == 0) continue;

                            heights[count] = bottom + y;
                            infos[count] = info;
                            below[count] = natural;
                            count++;
                        }
                    }

                    for (int i = 0; i < count; i++) {
                        if (natural - below[i] >= needed) blocks.put(BlockPos.asLong(minX + x, heights[i], minZ + z), infos[i]);
                    }
                }
            }
        }

        found.markers = markers;
        found.blocks = blocks;
    }

    /** A structure is wider than the chunk that gives it away: its neighbours count too. */
    private void updateStructures() {
        for (Long2ObjectMap.Entry<Found> entry : chunks.long2ObjectEntrySet()) {
            int x = ChunkPos.getX(entry.getLongKey()), z = ChunkPos.getZ(entry.getLongKey());
            int hidden = 0;

            if (hideStructures.get()) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        Found near = chunks.get(ChunkPos.pack(x + dx, z + dz));
                        if (near != null) hidden |= near.markers;
                    }
                }
            }

            entry.getValue().hidden = hidden;
        }
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        Found found = chunks.get(event.chunk().getPos().pack());
        if (found != null) found.stale = true;
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (!Utils.canUpdate() || info(event.oldState) == info(event.newState)) return;

        Found found = chunks.get(ChunkPos.pack(event.pos));
        if (found != null) found.stale = true;
    }

    // Drawing

    @EventHandler
    private void onRender(Render3DEvent event) {
        for (Found found : chunks.values()) {
            Long2ShortMap blocks = found.blocks;
            if (blocks == null) continue;

            for (Long2ShortMap.Entry entry : blocks.long2ShortEntrySet()) {
                int group = shown(found, entry.getShortValue());
                if (group == 0) continue;

                long pos = entry.getLongKey();
                int x = BlockPos.getX(pos), y = BlockPos.getY(pos), z = BlockPos.getZ(pos);
                if (!NametagUtils.inView(x + 0.5, y + 0.5, z + 0.5, 2)) continue;

                // Faces between two blocks of the same group are left out, so a wall reads as one surface
                int exclude = 0;
                for (Direction direction : Direction.values()) {
                    if (groupAt(x + direction.getStepX(), y + direction.getStepY(), z + direction.getStepZ()) == group) {
                        exclude |= Dir.get(direction);
                    }
                }

                SettingColor color = colors.get(group - 1).get();
                line.set(color);
                side.set(color);
                side.a = color.a / 6;

                event.renderer.box(x, y, z, x + 1, y + 1, z + 1, side, line, shapeMode.get(), exclude);
            }
        }
    }

    private int shown(Found found, short info) {
        int group = info & GROUP;
        if (group == WALL && !walls.get()) return 0;

        return ((info >> PALETTE_SHIFT) & found.hidden) == 0 ? group : 0;
    }

    private int groupAt(int x, int y, int z) {
        Found found = chunks.get(ChunkPos.pack(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)));
        if (found == null || found.blocks == null) return 0;

        return shown(found, found.blocks.get(BlockPos.asLong(x, y, z)));
    }

    // Knowing the blocks

    private static short info(BlockState state) {
        return kinds.getOrDefault(state.getBlock(), (short) 0);
    }

    private static Map<Block, Short> classifyAll() {
        Map<Block, Short> all = new IdentityHashMap<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            int info = isNatural(name) ? NATURAL : group(name) | (palette(name) << PALETTE_SHIFT) | (marker(name) << MARKER_SHIFT);
            if (info != 0) all.put(block, (short) info);
        }

        return all;
    }

    private static boolean isNatural(String name) {
        return switch (name) {
            case "stone", "granite", "diorite", "andesite", "deepslate", "tuff", "calcite", "dripstone_block", "dirt",
                 "coarse_dirt", "rooted_dirt", "grass_block", "podzol", "mycelium", "mud", "clay", "gravel", "sand",
                 "red_sand", "sandstone", "red_sandstone", "snow_block", "packed_ice", "ice", "moss_block",
                 "netherrack", "basalt", "blackstone", "soul_sand", "soul_soil", "end_stone", "bedrock", "terracotta" -> true;
            default -> name.endsWith("_ore") || (name.endsWith("_terracotta") && !name.endsWith("glazed_terracotta"));
        };
    }

    private static int group(String name) {
        if (name.contains("redstone") && !name.endsWith("_ore") || name.endsWith("repeater") || name.endsWith("comparator")
            || name.endsWith("observer") || name.endsWith("piston") || name.equals("dispenser") || name.equals("dropper")
            || name.equals("lever") || name.endsWith("_button") || name.endsWith("pressure_plate")) return REDSTONE;
        if (name.endsWith("chest") || name.equals("barrel") || name.endsWith("shulker_box") || name.equals("hopper")) return STORAGE;
        if (name.endsWith("_bed") || name.endsWith("furnace") || name.equals("smoker") || name.endsWith("anvil")
            || name.equals("crafting_table") || name.equals("enchanting_table") || name.equals("brewing_stand")
            || name.equals("smithing_table") || name.equals("grindstone") || name.equals("stonecutter") || name.equals("loom")
            || name.equals("cartography_table") || name.equals("lectern") || name.endsWith("cauldron") || name.equals("beacon")
            || name.equals("bookshelf") || name.equals("farmland")) return UTILITY;
        if (name.endsWith("_door") || name.endsWith("trapdoor") || name.endsWith("_stairs") || name.endsWith("_fence_gate")
            || name.equals("ladder") || name.equals("scaffolding") || name.endsWith("rail")) return ACCESS;
        if (name.endsWith("torch") || name.endsWith("lantern")) return LIGHT;
        if (name.endsWith("_planks") || name.endsWith("glass") || name.endsWith("glass_pane") || name.endsWith("_slab")
            || name.endsWith("_fence") || name.endsWith("_wall") || name.endsWith("bricks") || name.endsWith("_tiles")
            || name.endsWith("_concrete") || name.endsWith("_wool") || (name.endsWith("_carpet") && !name.contains("moss"))
            || name.endsWith("glazed_terracotta") || name.startsWith("polished_") || name.startsWith("stripped_")
            || name.endsWith("cobblestone") || name.equals("cobbled_deepslate") || name.equals("smooth_stone")
            || name.contains("quartz_") && !name.endsWith("_ore") || name.endsWith("_sign") || name.equals("iron_bars")) return WALL;
        return 0;
    }

    /** The structures of the game that build with this block. */
    private static int palette(String name) {
        int palette = 0;
        boolean wooden = name.startsWith("oak_") || name.startsWith("dark_oak_");

        if (wooden || name.endsWith("rail") || name.endsWith("torch")) palette |= MINESHAFT;
        if (wooden || name.contains("stone_brick") || name.contains("cobblestone") || name.contains("smooth_stone")
            || name.equals("iron_bars") || name.equals("iron_door") || name.equals("ladder") || name.endsWith("torch")
            || name.equals("bookshelf") || name.endsWith("_button")) palette |= STRONGHOLD;
        if (name.endsWith("cobblestone") || name.equals("chest")) palette |= DUNGEON;
        if (name.contains("deepslate") || name.startsWith("soul_") || name.endsWith("_wool") || name.endsWith("_carpet")
            || name.startsWith("dark_oak_") || name.contains("basalt") || name.equals("chest")) palette |= ANCIENT_CITY;
        if (name.contains("tuff") || name.contains("copper") || name.equals("barrel") || name.equals("chest")
            || name.equals("dispenser") || name.equals("hopper") || name.endsWith("_bed")) palette |= TRIAL_CHAMBER;

        return palette;
    }

    /** The structures of the game this block gives away. */
    private static int marker(String name) {
        return switch (name) {
            case "cobweb" -> MINESHAFT;
            case "mossy_stone_bricks", "cracked_stone_bricks", "infested_stone_bricks", "end_portal_frame" -> STRONGHOLD;
            case "spawner" -> DUNGEON;
            case "reinforced_deepslate", "sculk_shrieker" -> ANCIENT_CITY;
            case "trial_spawner", "vault" -> TRIAL_CHAMBER;
            default -> 0;
        };
    }

    private static class Found {
        private volatile Long2ShortMap blocks;
        private volatile int markers;
        private volatile boolean reading;
        private volatile boolean stale;
        private boolean loaded;
        private int hidden;
    }
}
