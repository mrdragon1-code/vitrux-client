/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Runs the game's own Overworld terrain pass ({@code NoiseBasedChunkGenerator#buildTerrain}: density fill, aquifers, surface
 * rules, carvers) on an empty chunk and reads back the ores it produced. Those are the large noise-based copper and iron
 * veins, which are material rules of the terrain and not decoration features, so {@link OreSimulator} cannot replay them.
 * <p>
 * Structures are left out (they only reshape terrain very close to themselves) and the biomes come from the caller, so the
 * result follows the biomes the server really generated.
 */
public final class VeinTerrain {
    private final NoiseBasedChunkGenerator generator;
    private final RandomState randomState;
    private final StructureManager noStructures;
    private final PalettedContainerFactory containers;

    public VeinTerrain(long seed, PalettedContainerFactory containers) {
        HolderLookup.Provider lookup = FeaturePlan.vanillaLookup();

        Holder<NoiseGeneratorSettings> noiseSettings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        Holder<MultiNoiseBiomeSourceParameterList> biomeList = lookup.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
            .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);

        this.generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(biomeList), noiseSettings);
        this.randomState = RandomState.create(lookup.lookupOrThrow(Registries.NOISE), seed, noiseSettings.value());
        this.containers = containers;

        // The terrain pass only asks the manager for terrain-adapting structure starts; none are simulated.
        this.noStructures = new StructureManager(null, new WorldOptions(seed, true, false), null) {
            @Override
            public List<StructureStart> startsForStructure(int sectionX, int sectionZ, Predicate<Structure> matcher) {
                return List.of();
            }
        };
    }

    /** @return the vein ores (and raw ore blocks) of the chunk, in world coordinates */
    public List<OreHit> veins(int chunkX, int chunkZ, int minY, int height, BiomeManager biomes, Set<Holder<Biome>> possibleBiomes) {
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(chunkX, chunkZ), UpgradeData.EMPTY, LevelHeightAccessor.create(minY, height), containers, null);
        generator.buildTerrain(chunk, Blender.empty(), randomState, noStructures, biomes, null, possibleBiomes).join();

        List<OreHit> hits = new ArrayList<>();
        LevelChunkSection[] sections = chunk.getSections();

        for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (section.hasOnlyAir() || !section.maybeHas(state -> OreCategory.of(state) != null)) continue;

            int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        BlockState state = section.getBlockState(x, y, z);
                        OreCategory category = OreCategory.of(state);
                        if (category != null) {
                            hits.add(new OreHit(new BlockPos((chunkX << 4) + x, baseY + y, (chunkZ << 4) + z), state.getBlock(), category));
                        }
                    }
                }
            }
        }

        return hits;
    }
}
