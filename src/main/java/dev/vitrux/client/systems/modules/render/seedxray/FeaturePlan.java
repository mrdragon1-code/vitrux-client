/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import dev.vitrux.client.utils.world.Dimension;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything about vanilla ore generation of one dimension that does not depend on the seed: the feature order the
 * game's own {@link FeatureSorter} derives from the dimension's biome source, the generation settings of every biome,
 * and the height context used to resolve vertical anchors.
 * <p>
 * It is built from the built-in vanilla registries of the running game, not from what a server sends, because servers
 * do not synchronise placed features. A server that changes worldgen with a datapack is therefore not reproduced.
 */
public final class FeaturePlan {
    private static final Map<Dimension, FeaturePlan> CACHE = new EnumMap<>(Dimension.class);
    private static HolderLookup.@Nullable Provider vanillaLookup;

    /** Built-in vanilla worldgen registries of the running game, built once. */
    public static synchronized HolderLookup.Provider vanillaLookup() {
        if (vanillaLookup == null) vanillaLookup = VanillaRegistries.createWorldLookup();
        return vanillaLookup;
    }

    private final List<FeatureSorter.StepFeatureData> steps;
    private final Map<ResourceKey<Biome>, BiomeGenerationSettings> biomeSettings;
    private final Set<ResourceKey<Biome>> sourceBiomes;
    private final WorldGenerationContext generationContext;
    private final Map<PlacedFeature, Boolean> simulatable = new IdentityHashMap<>();
    private final List<String> unsupportedOreFeatures;

    private FeaturePlan(Dimension dimension) {
        MultiNoiseBiomeSourceParameterList.Preset preset = dimension == Dimension.Nether
            ? MultiNoiseBiomeSourceParameterList.Preset.NETHER
            : MultiNoiseBiomeSourceParameterList.Preset.OVERWORLD;
        ResourceKey<NoiseGeneratorSettings> noiseKey = dimension == Dimension.Nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD;

        HolderLookup.Provider lookup = vanillaLookup();
        HolderLookup.RegistryLookup<Biome> biomes = lookup.lookupOrThrow(Registries.BIOME);

        // Same inputs as ChunkGenerator: the biome source's distinct biomes in their original order.
        List<ResourceKey<Biome>> sourceKeys = preset.usedBiomes().toList();
        List<Holder<Biome>> sources = sourceKeys.stream().<Holder<Biome>>map(biomes::getOrThrow).toList();
        this.sourceBiomes = new HashSet<>(sourceKeys);
        this.steps = FeatureSorter.buildFeaturesPerStep(sources, biome -> biome.value().getGenerationSettings().features(), true);

        this.biomeSettings = new HashMap<>();
        biomes.listElements().forEach(reference -> biomeSettings.put(reference.key(), reference.value().getGenerationSettings()));

        NoiseGeneratorSettings noise = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(noiseKey).value();
        this.generationContext = createContext(noise.noiseSettings().minY(), noise.noiseSettings().height(), noise.seaLevel());

        List<String> unsupported = new java.util.ArrayList<>();
        for (FeatureSorter.StepFeatureData step : steps) {
            for (PlacedFeature feature : step.features()) {
                if (!(feature.feature().value() instanceof AbstractOreFeature)) continue;

                boolean ok = true;
                for (PlacementModifier modifier : feature.placement()) {
                    if (!isSupported(modifier)) {
                        ok = false;
                        unsupported.add(modifier.getClass().getSimpleName());
                        break;
                    }
                }
                simulatable.put(feature, ok);
            }
        }
        this.unsupportedOreFeatures = List.copyOf(unsupported);
    }

    /** @return the plan for the dimension, or {@code null} for dimensions without simulated ore generation. */
    public static synchronized @Nullable FeaturePlan get(Dimension dimension) {
        if (dimension == Dimension.End) return null;
        return CACHE.computeIfAbsent(dimension, FeaturePlan::new);
    }

    private static boolean isSupported(PlacementModifier modifier) {
        // These are the modifiers the simulator replays; RepeatingPlacement, InSquarePlacement and RarityFilter never read the context.
        return modifier instanceof RepeatingPlacement
            || modifier instanceof InSquarePlacement
            || modifier instanceof RarityFilter
            || modifier instanceof HeightRangePlacement
            || modifier instanceof BiomeFilter;
    }

    private static WorldGenerationContext createContext(int minY, int height, int seaLevel) {
        LevelAccessor heights = (LevelAccessor) Proxy.newProxyInstance(
            LevelAccessor.class.getClassLoader(),
            new Class<?>[]{LevelAccessor.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getMinY" -> minY;
                case "getHeight" -> height;
                case "getSeaLevel" -> seaLevel;
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
        return WorldGenerationContext.of(heights);
    }

    public List<FeatureSorter.StepFeatureData> steps() {
        return steps;
    }

    public @Nullable BiomeGenerationSettings settings(ResourceKey<Biome> biome) {
        return biomeSettings.get(biome);
    }

    public boolean isSourceBiome(ResourceKey<Biome> biome) {
        return sourceBiomes.contains(biome);
    }

    public WorldGenerationContext generationContext() {
        return generationContext;
    }

    public boolean isSimulatable(PlacedFeature feature) {
        return Boolean.TRUE.equals(simulatable.get(feature));
    }

    /** Names of placement modifier types that made an ore feature impossible to replay. Empty on an unmodified game. */
    public List<String> unsupportedModifiers() {
        return unsupportedOreFeatures;
    }
}
