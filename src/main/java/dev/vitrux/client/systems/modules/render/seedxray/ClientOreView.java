/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.jspecify.annotations.Nullable;

/** {@link OreWorldView} over the chunks the client currently has. Not thread safe: one instance per worker thread. */
final class ClientOreView implements OreWorldView {
    private final ClientLevel level;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private int cachedChunkX = Integer.MIN_VALUE;
    private int cachedChunkZ = Integer.MIN_VALUE;
    private @Nullable ChunkAccess cachedChunk;

    ClientOreView(ClientLevel level) {
        this.level = level;
    }

    @Nullable ChunkAccess chunk(int chunkX, int chunkZ) {
        if (chunkX != cachedChunkX || chunkZ != cachedChunkZ || cachedChunk == null) {
            cachedChunk = level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
            cachedChunkX = chunkX;
            cachedChunkZ = chunkZ;
        }
        return cachedChunk;
    }

    @Override
    public int minY() {
        return level.getMinY();
    }

    @Override
    public int maxY() {
        return level.getMaxY();
    }

    @Override
    public @Nullable BlockState blockState(int x, int y, int z) {
        ChunkAccess chunk = chunk(x >> 4, z >> 4);
        return chunk == null ? null : chunk.getBlockState(cursor.set(x, y, z));
    }

    @Override
    public @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
        ChunkAccess chunk = chunk(quartX >> 2, quartZ >> 2);
        return chunk == null ? null : chunk.getNoiseBiome(quartX, quartY, quartZ);
    }

    @Override
    public int oceanFloor(int x, int z) {
        // The client does not receive or keep the world-generation heightmap, so it is rebuilt from the blocks the way the
        // game defines it: the first block from the top that blocks motion, using the same tag as the game's heightmap.
        long key = ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        int cached = floors.getOrDefault(key, Integer.MIN_VALUE + 1);
        if (cached != Integer.MIN_VALUE + 1) return cached;

        ChunkAccess chunk = chunk(x >> 4, z >> 4);
        if (chunk == null) return Integer.MIN_VALUE;

        int floor = level.getMinY();
        for (int y = level.getMaxY(); y >= level.getMinY(); y--) {
            if (chunk.getBlockState(cursor.set(x, y, z)).is(BlockTags.BLOCKS_MOTION_IN_HEIGHTMAP)) {
                floor = y + 1;
                break;
            }
        }

        floors.put(key, floor);
        return floor;
    }

    private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap floors = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
}
