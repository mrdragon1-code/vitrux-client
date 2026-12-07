/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world.basefinder;

import dev.vitrux.client.systems.modules.world.basefinder.BaseScanner.ChunkHits;
import dev.vitrux.client.systems.modules.world.basefinder.BaseScanner.Kind;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

import java.util.*;

/**
 * Groups the relevant blocks into places, decides which of them look like a base, where exactly each one is, and which are
 * only something the game generated.
 */
public final class BaseAreas {
    /** Blocks per side of a grouping cell. A cell never crosses a chunk border. */
    private static final int CELL = 8;
    /** Cells this far apart belong together: blocks up to 16 apart on every axis always end up in the same place. */
    private static final int LINK = 2;

    private static final Kind[] KINDS = Kind.values();

    /** Where a place lies compared with the terrain around it. */
    public enum Terrain {
        UNKNOWN(""),
        SURFACE("on the surface"),
        UNDERGROUND("underground"),
        SKY("in the sky");

        public final String title;

        Terrain(String title) {
            this.title = title;
        }
    }

    /** Why a place that has what a base has is not reported. */
    public enum Hidden {
        VILLAGE,
        ABANDONED_CAMP,
        TRIAL_CHAMBERS,
        ANCIENT_CITY,
        IGLOO,
        SPAWNER_ROOM
    }

    /**
     * @param counted  the kinds the user wants counted
     * @param required how many of the three main groups (storage, furnaces, beds) a base needs
     */
    record Rules(Set<Kind> counted, int required, boolean hideVillages, boolean hideStructures) {
    }

    /** What only the world can say about a spot. It is remembered, to describe a place whose chunks are gone. */
    record Place(Terrain terrain, boolean igloos, boolean deepDark) {
        static final Place UNKNOWN = new Place(Terrain.UNKNOWN, false, false);
    }

    /** What the grouping found: the places that have what the rules ask for, and where the markers of structures are. */
    record Found(List<Area> areas, Map<Kind, LongArrayList> markers, Rules rules) {
    }

    /** One place with the blocks of a base. */
    public static final class Area {
        private final int[] counts = new int[KINDS.length];
        private final LongArrayList blocks = new LongArrayList();
        private BlockPos point = BlockPos.ZERO;
        private BlockPos min = BlockPos.ZERO;
        private BlockPos max = BlockPos.ZERO;
        private Terrain terrain = Terrain.UNKNOWN;
        private @Nullable Hidden hidden;
        private int score;

        /** The spot to go to: a real block in the densest part of the place. */
        public BlockPos point() {
            return point;
        }

        public BlockPos min() {
            return min;
        }

        public BlockPos max() {
            return max;
        }

        public LongArrayList blocks() {
            return blocks;
        }

        public int count(Kind kind) {
            return counts[kind.ordinal()];
        }

        public int storage() {
            return count(Kind.CHEST) + count(Kind.BARREL) + count(Kind.SHULKER);
        }

        public int beds() {
            return count(Kind.BED) + count(Kind.STRAW_BED);
        }

        public Terrain terrain() {
            return terrain;
        }

        public @Nullable Hidden hidden() {
            return hidden;
        }

        public int score() {
            return score;
        }

        /** Differs when the place would be listed differently. */
        int signature() {
            return Objects.hash(point, terrain, Arrays.hashCode(counts));
        }
    }

    private static final class Cell {
        final LongArrayList positions = new LongArrayList();
        final ByteArrayList kinds = new ByteArrayList();
        int weight;
    }

    private BaseAreas() {
    }

    /**
     * Groups the blocks into places. It touches nothing but its arguments, so it can run beside the game.
     *
     * @return every place that has what the rules ask of a base, the most promising first, not yet judged
     */
    static Found find(Collection<ChunkHits> chunks, Rules rules) {
        Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
        Map<Kind, LongArrayList> markers = new EnumMap<>(Kind.class);

        for (ChunkHits chunk : chunks) {
            for (Long2ByteMap.Entry entry : chunk.blocks.long2ByteEntrySet()) {
                long packed = entry.getLongKey();
                Kind kind = KINDS[entry.getByteValue()];

                if (kind.isMarker()) {
                    markers.computeIfAbsent(kind, _ -> new LongArrayList()).add(packed);
                    continue;
                }

                long key = BlockPos.asLong(Math.floorDiv(BlockPos.getX(packed), CELL), Math.floorDiv(BlockPos.getY(packed), CELL),
                    Math.floorDiv(BlockPos.getZ(packed), CELL));
                Cell cell = cells.computeIfAbsent(key, _ -> new Cell());
                cell.positions.add(packed);
                cell.kinds.add(entry.getByteValue());
                if (rules.counted().contains(kind)) cell.weight += weight(kind);
            }
        }

        List<Area> areas = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();

        for (long start : cells.keySet().toLongArray()) {
            if (!seen.add(start)) continue;

            LongArrayList group = new LongArrayList();
            group.add(start);
            for (int i = 0; i < group.size(); i++) {
                long key = group.getLong(i);
                for (int x = -LINK; x <= LINK; x++) {
                    for (int y = -LINK; y <= LINK; y++) {
                        for (int z = -LINK; z <= LINK; z++) {
                            long next = BlockPos.offset(key, x, y, z);
                            if (cells.containsKey(next) && seen.add(next)) group.add(next);
                        }
                    }
                }
            }

            Area area = describe(group, cells);
            int score = score(area, rules);
            if (score == 0) continue;

            area.score = score;
            locate(area, group, cells, rules);
            areas.add(area);
        }

        areas.sort((a, b) -> Integer.compare(b.score, a.score));
        return new Found(areas, markers, rules);
    }

    /** Settles where a place lies and whether it is only something the game generated. */
    static void judge(Area area, Place place, Found found) {
        area.terrain = place.terrain();
        area.hidden = hiddenBy(area, place, found.rules(), found.markers());
    }

    private static Area describe(LongArrayList group, Long2ObjectOpenHashMap<Cell> cells) {
        Area area = new Area();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

        for (long key : group) {
            Cell cell = cells.get(key);
            for (int i = 0; i < cell.positions.size(); i++) {
                long packed = cell.positions.getLong(i);
                area.blocks.add(packed);
                area.counts[cell.kinds.getByte(i)]++;
                minX = Math.min(minX, BlockPos.getX(packed));
                minY = Math.min(minY, BlockPos.getY(packed));
                minZ = Math.min(minZ, BlockPos.getZ(packed));
                maxX = Math.max(maxX, BlockPos.getX(packed));
                maxY = Math.max(maxY, BlockPos.getY(packed));
                maxZ = Math.max(maxZ, BlockPos.getZ(packed));
            }
        }

        area.min = new BlockPos(minX, minY, minZ);
        area.max = new BlockPos(maxX, maxY, maxZ);
        return area;
    }

    /** @return how promising the place is, or 0 when it lacks what the rules ask for */
    private static int score(Area area, Rules rules) {
        Set<Kind> counted = rules.counted();
        int storage = counted(area, counted, Kind.CHEST) + counted(area, counted, Kind.BARREL) + counted(area, counted, Kind.SHULKER);
        int furnaces = counted(area, counted, Kind.FURNACE);
        int beds = counted(area, counted, Kind.BED) + counted(area, counted, Kind.STRAW_BED);

        int groups = 0;
        if (counted.contains(Kind.CHEST) || counted.contains(Kind.BARREL) || counted.contains(Kind.SHULKER)) groups++;
        if (counted.contains(Kind.FURNACE)) groups++;
        if (counted.contains(Kind.BED)) groups++;

        int present = (storage > 0 ? 1 : 0) + (furnaces > 0 ? 1 : 0) + (beds > 0 ? 1 : 0);
        // Asking for more groups than are counted would never report anything
        if (present == 0 || present < Math.min(rules.required(), groups)) return 0;

        // Enchanting tables and bookshelves make a place more interesting, but are never enough on their own
        return 3 * Math.min(storage, 20) + 2 * Math.min(furnaces, 10) + 5 * Math.min(beds, 5)
            + (counted(area, counted, Kind.ENCHANTING) > 0 ? 30 : 0) + Math.min(counted(area, counted, Kind.BOOKSHELF), 30);
    }

    private static int counted(Area area, Set<Kind> counted, Kind kind) {
        return counted.contains(kind) ? area.count(kind) : 0;
    }

    private static int weight(Kind kind) {
        return switch (kind) {
            case ENCHANTING -> 10;
            case BED, STRAW_BED -> 5;
            case CHEST, BARREL, SHULKER -> 3;
            case FURNACE -> 2;
            default -> 1;
        };
    }

    /** The densest part of the place, and in it the block closest to the weighted middle of what is there. */
    private static void locate(Area area, LongArrayList group, Long2ObjectOpenHashMap<Cell> cells, Rules rules) {
        long densest = group.getLong(0);
        int most = -1;
        for (long key : group) {
            int around = 0;
            for (Cell cell : around(key, cells)) around += cell.weight;
            // Equal weights are settled by position, so that the point does not jump between two reads
            if (around > most || around == most && key < densest) {
                most = around;
                densest = key;
            }
        }

        double x = 0, y = 0, z = 0, total = 0;
        List<Cell> core = around(densest, cells);
        for (Cell cell : core) {
            for (int i = 0; i < cell.positions.size(); i++) {
                Kind kind = KINDS[cell.kinds.getByte(i)];
                if (!rules.counted().contains(kind)) continue;

                long packed = cell.positions.getLong(i);
                int weight = weight(kind);
                x += (double) BlockPos.getX(packed) * weight;
                y += (double) BlockPos.getY(packed) * weight;
                z += (double) BlockPos.getZ(packed) * weight;
                total += weight;
            }
        }

        long best = 0;
        double closest = Double.MAX_VALUE;
        for (Cell cell : core) {
            for (int i = 0; i < cell.positions.size(); i++) {
                if (!rules.counted().contains(KINDS[cell.kinds.getByte(i)])) continue;

                long packed = cell.positions.getLong(i);
                double dx = BlockPos.getX(packed) - x / total;
                double dy = BlockPos.getY(packed) - y / total;
                double dz = BlockPos.getZ(packed) - z / total;
                double distance = dx * dx + dy * dy + dz * dz;
                if (distance < closest || distance == closest && packed < best) {
                    closest = distance;
                    best = packed;
                }
            }
        }

        area.point = BlockPos.of(best);
    }

    private static List<Cell> around(long key, Long2ObjectOpenHashMap<Cell> cells) {
        List<Cell> found = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    Cell cell = cells.get(BlockPos.offset(key, x, y, z));
                    if (cell != null) found.add(cell);
                }
            }
        }
        return found;
    }

    private static @Nullable Hidden hiddenBy(Area area, Place place, Rules rules, Map<Kind, LongArrayList> markers) {
        // The game never generates these, so a player has been here
        if (area.count(Kind.SHULKER) > 0 || area.count(Kind.ENCHANTING) > 0) return null;

        boolean openAir = area.terrain != Terrain.UNDERGROUND && area.terrain != Terrain.SKY;
        if (rules.hideVillages() && openAir && isNear(markers.get(Kind.BELL), area.point, 96, 48)) return Hidden.VILLAGE;
        if (!rules.hideStructures()) return null;

        int beds = area.beds();
        int furnaces = area.count(Kind.FURNACE);

        if (area.count(Kind.STRAW_BED) > 0 && area.count(Kind.BED) == 0 && furnaces == 0) return Hidden.ABANDONED_CAMP;
        if (isNear(markers.get(Kind.TRIAL), area.point, 64, 48)) return Hidden.TRIAL_CHAMBERS;
        if (beds == 0 && area.terrain != Terrain.SURFACE && area.terrain != Terrain.SKY
            && (place.deepDark() || isNear(markers.get(Kind.REINFORCED_DEEPSLATE), area.point, 128, 48))) return Hidden.ANCIENT_CITY;
        if (place.igloos() && openAir && beds <= 1 && furnaces <= 1 && area.storage() <= 1 && area.count(Kind.BOOKSHELF) == 0) return Hidden.IGLOO;
        if (beds == 0 && furnaces == 0 && isNear(markers.get(Kind.SPAWNER), area.point, 16, 16)) return Hidden.SPAWNER_ROOM;
        return null;
    }

    /** Whether any block of the place is within range of any of the spots. */
    static boolean isCloseTo(Area area, LongArrayList spots, int range) {
        for (long spot : spots) {
            BlockPos pos = BlockPos.of(spot);
            // Most spots are nowhere near: the box around the place says so without looking at its blocks
            if (pos.getX() < area.min.getX() - range || pos.getX() > area.max.getX() + range
                || pos.getY() < area.min.getY() - range || pos.getY() > area.max.getY() + range
                || pos.getZ() < area.min.getZ() - range || pos.getZ() > area.max.getZ() + range) continue;
            if (isNear(area.blocks, pos, range, range)) return true;
        }
        return false;
    }

    private static boolean isNear(@Nullable LongArrayList positions, BlockPos pos, int horizontal, int vertical) {
        if (positions == null) return false;

        for (long packed : positions) {
            long dx = BlockPos.getX(packed) - pos.getX();
            long dz = BlockPos.getZ(packed) - pos.getZ();
            if (Math.abs(BlockPos.getY(packed) - pos.getY()) <= vertical && dx * dx + dz * dz <= (long) horizontal * horizontal) return true;
        }
        return false;
    }
}
