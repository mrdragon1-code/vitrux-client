/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.modules.render.blockesp;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import dev.vitrux.client.events.render.Render3DEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static dev.vitrux.client.VitruxClient.mc;
import static dev.vitrux.client.utils.Utils.getRenderDistance;

public class ESPChunk {

    private final int x, z;
    public Long2ObjectMap<ESPBlock> blocks;

    public ESPChunk(int x, int z) {
        this.x = x;
        this.z = z;
    }

    public ESPBlock get(int x, int y, int z) {
        return blocks == null ? null : blocks.get(ESPBlock.getKey(x, y, z));
    }

    public void add(BlockPos blockPos, boolean update) {
        ESPBlock block = new ESPBlock(blockPos.getX(), blockPos.getY(), blockPos.getZ());

        if (blocks == null) blocks = new Long2ObjectOpenHashMap<>(64);
        blocks.put(ESPBlock.getKey(blockPos), block);

        if (update) block.update();
    }

    public void add(BlockPos blockPos) {
        add(blockPos, true);
    }

    public void remove(BlockPos blockPos) {
        if (blocks != null) {
            ESPBlock block = blocks.remove(ESPBlock.getKey(blockPos));
            if (block != null) block.group.remove(block);
        }
    }

    public void update() {
        if (blocks != null) {
            for (ESPBlock block : blocks.values()) block.update();
        }
    }

    public void update(int x, int y, int z) {
        if (blocks != null) {
            ESPBlock block = blocks.get(ESPBlock.getKey(x, y, z));
            if (block != null) block.update();
        }
    }

    public int size() {
        return blocks == null ? 0 : blocks.size();
    }

    public boolean shouldBeDeleted() {
        int viewDist = getRenderDistance() + 1;
        int chunkX = SectionPos.posToSectionCoord(mc.player.blockPosition().getX());
        int chunkZ = SectionPos.posToSectionCoord(mc.player.blockPosition().getZ());

        return x > chunkX + viewDist || x < chunkX - viewDist || z > chunkZ + viewDist || z < chunkZ - viewDist;
    }

    public void render(Render3DEvent event) {
        if (blocks != null) {
            for (ESPBlock block : blocks.values()) block.render(event);
        }
    }


    public static ESPChunk searchChunk(ChunkAccess chunk, List<Block> blocks) {
        ESPChunk schunk = new ESPChunk(chunk.getPos().x(), chunk.getPos().z());
        if (schunk.shouldBeDeleted()) return schunk;

        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
        Set<Block> wanted = new ReferenceOpenHashSet<>(blocks);
        Predicate<BlockState> matches = state -> wanted.contains(state.getBlock());
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE);
        LevelChunkSection[] sections = chunk.getSections();

        for (int i = 0; i < sections.length; i++) {
            // Most sections hold none of the blocks: their palette tells without reading them
            LevelChunkSection section = sections[i];
            if (!section.maybeHas(matches)) continue;

            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));

            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int height = surface.getFirstAvailable(x, z);

                    for (int y = 0; y < 16 && bottom + y < height; y++) {
                        if (!matches.test(section.getBlockState(x, y, z))) continue;

                        blockPos.set(chunk.getPos().getMinBlockX() + x, bottom + y, chunk.getPos().getMinBlockZ() + z);
                        schunk.add(blockPos, false);
                    }
                }
            }
        }

        return schunk;
    }
}
