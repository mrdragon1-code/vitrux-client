/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import dev.vitrux.client.systems.modules.render.seedxray.crack.StructureKind;
import dev.vitrux.client.systems.modules.render.seedxray.crack.StructureSighting;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Finds the start chunks of desert pyramids and swamp huts in the chunks the client has loaded. Both are one piece built
 * from the north-west corner of their start chunk, so their marker blocks sit at fixed places in that chunk: only a few
 * columns of each chunk are read, and only in sections that hold a marker block at all.
 */
final class StructureScanner {
    /** Pyramid floor: orange terracotta around the blue centre, the same in every rotation (DesertPyramidPiece, y 0). */
    private static final int[][] PYRAMID_ORANGE = {
        {0, -3}, {0, -2}, {-1, -1}, {1, -1}, {-3, 0}, {-2, 0}, {2, 0}, {3, 0}, {-1, 1}, {1, 1}, {0, 2}, {0, 3}
    };
    private static final int PYRAMID_CENTER = 10;
    /** A few orange blocks may be broken while the blue one is still there. */
    private static final int PYRAMID_MIN_ORANGE_WITH_BLUE = 9;
    /** Sandstone floor around the pattern, checked when the blue block is gone (often dug through for the loot). */
    private static final int[][] PYRAMID_FLOOR = {{0, -5}, {0, 5}, {-5, 0}, {5, 0}};
    private static final int PYRAMID_MIN_FLOOR = 2;

    /**
     * Swamp hut crafting table and cauldron, in the start chunk, for each of the four orientations (SwampHutPiece places
     * them at (3, 2, 6) and (4, 2, 6) of a 7 by 9 piece). Table x, table z, cauldron x, cauldron z.
     */
    private static final int[][] HUT_MARKERS = {
        {3, 2, 4, 2},
        {3, 6, 4, 6},
        {2, 3, 2, 4},
        {6, 3, 6, 4}
    };

    private static final Predicate<BlockState> PYRAMID_BLOCKS = state -> isOrange(state) || isBlue(state);
    private static final Predicate<BlockState> HUT_BLOCKS = state -> state.is(Blocks.CRAFTING_TABLE);

    private static final int MAX_REMEMBERED = 65_536;

    private final LongOpenHashSet scanned = new LongOpenHashSet();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    void clear() {
        scanned.clear();
    }

    /** Reads up to {@code budget} loaded chunks within {@code radius} of the centre that were not read before. */
    List<StructureSighting> scan(Level level, ChunkPos center, int radius, int budget) {
        List<StructureSighting> found = new ArrayList<>();
        int left = budget;

        for (int ring = 0; ring <= radius && left > 0; ring++) {
            for (int dx = -ring; dx <= ring && left > 0; dx++) {
                for (int dz = -ring; dz <= ring && left > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;

                    int chunkX = center.x() + dx;
                    int chunkZ = center.z() + dz;
                    long key = ChunkPos.pack(chunkX, chunkZ);
                    if (scanned.contains(key)) continue;
                    // A long journey: forget the old chunks rather than grow without end; reading one again is cheap
                    if (scanned.size() >= MAX_REMEMBERED) scanned.clear();

                    ChunkAccess chunk = level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                    // Not loaded yet: read it when it is
                    if (chunk == null) continue;

                    scanned.add(key);
                    left--;
                    scanChunk(chunk, chunkX, chunkZ, found);
                }
            }
        }
        return found;
    }

    private void scanChunk(ChunkAccess chunk, int chunkX, int chunkZ, List<StructureSighting> found) {
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        boolean pyramidFound = !StructureSighting.isPossible(StructureKind.DESERT_PYRAMID, chunkX, chunkZ);
        boolean hutFound = !StructureSighting.isPossible(StructureKind.SWAMP_HUT, chunkX, chunkZ);

        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length && !(pyramidFound && hutFound); index++) {
            LevelChunkSection section = sections[index];
            if (section.hasOnlyAir()) continue;

            boolean pyramid = !pyramidFound && section.maybeHas(PYRAMID_BLOCKS);
            boolean hut = !hutFound && section.maybeHas(HUT_BLOCKS);
            if (!pyramid && !hut) continue;

            int baseY = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int y = baseY; y < baseY + 16; y++) {
                if (pyramid && !pyramidFound && isPyramid(chunk, minX + PYRAMID_CENTER, y, minZ + PYRAMID_CENTER)) {
                    found.add(new StructureSighting(StructureKind.DESERT_PYRAMID, chunkX, chunkZ));
                    pyramidFound = true;
                }
                if (hut && !hutFound && isHut(chunk, minX, y, minZ)) {
                    found.add(new StructureSighting(StructureKind.SWAMP_HUT, chunkX, chunkZ));
                    hutFound = true;
                }
            }
        }
    }

    private boolean isPyramid(ChunkAccess chunk, int x, int y, int z) {
        BlockState center = at(chunk, x, y, z);
        boolean blue = isBlue(center);
        // Natural terracotta bands are orange all the way across: the middle must break the pattern
        if (!blue && !center.isAir()) return false;

        int orange = 0;
        for (int[] offset : PYRAMID_ORANGE) {
            if (isOrange(at(chunk, x + offset[0], y, z + offset[1]))) orange++;
        }
        if (blue) return orange >= PYRAMID_MIN_ORANGE_WITH_BLUE;
        if (orange < PYRAMID_ORANGE.length) return false;

        int floor = 0;
        for (int[] offset : PYRAMID_FLOOR) {
            if (isSandstone(at(chunk, x + offset[0], y, z + offset[1]).getBlock())) floor++;
        }
        return floor >= PYRAMID_MIN_FLOOR;
    }

    private boolean isHut(ChunkAccess chunk, int minX, int y, int minZ) {
        for (int[] marker : HUT_MARKERS) {
            if (at(chunk, minX + marker[0], y, minZ + marker[1]).is(Blocks.CRAFTING_TABLE)
                && at(chunk, minX + marker[2], y, minZ + marker[3]).getBlock() instanceof AbstractCauldronBlock
                && at(chunk, minX + marker[0], y - 1, minZ + marker[1]).is(Blocks.SPRUCE_PLANKS)) return true;
        }
        return false;
    }

    private BlockState at(ChunkAccess chunk, int x, int y, int z) {
        return chunk.getBlockState(cursor.set(x, y, z));
    }

    private static boolean isOrange(BlockState state) {
        return state.is(Blocks.DYED_TERRACOTTA.orange());
    }

    private static boolean isBlue(BlockState state) {
        return state.is(Blocks.DYED_TERRACOTTA.blue());
    }

    private static boolean isSandstone(Block block) {
        return block == Blocks.SANDSTONE || block == Blocks.CUT_SANDSTONE || block == Blocks.CHISELED_SANDSTONE || block == Blocks.SMOOTH_SANDSTONE;
    }
}
