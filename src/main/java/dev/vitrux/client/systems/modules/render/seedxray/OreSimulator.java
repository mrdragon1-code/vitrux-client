/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Replays the ore part of vanilla biome decoration for one chunk, following {@code ChunkGenerator.applyBiomeDecoration},
 * {@code FeaturePlacer}, {@code OreFeature} and {@code ScatteredOreFeature} of Minecraft 26.3. Seeding, feature order,
 * placement modifiers, math helpers and the vein rules come from the game's own classes; only the world access is replaced.
 * <p>
 * Known limits, all of them deliberate: noise-based large ore veins (copper and iron veins with raw blocks) are not
 * features and are not simulated; chunks are simulated independently, so vein overlaps across chunk borders that depend on
 * the order in which the server generated chunks are not reproduced; the terrain is the current client terrain, so
 * blocks changed after generation can change a result.
 */
public final class OreSimulator {
    /** Thrown when part of the terrain needed for a chunk is not loaded yet. Carries no stack trace. */
    public static final class MissingTerrainException extends RuntimeException {
        private MissingTerrainException() {
            super("terrain not loaded", null, false, false);
        }
    }

    private static final MissingTerrainException MISSING = new MissingTerrainException();

    private final FeaturePlan plan;
    private final long seed;
    private final @Nullable VeinTerrain veins;

    public OreSimulator(FeaturePlan plan, long seed) {
        this(plan, seed, null);
    }

    /** @param veins terrain pass for the noise-based ore veins, or {@code null} to skip them (Nether, or disabled) */
    public OreSimulator(FeaturePlan plan, long seed, @Nullable VeinTerrain veins) {
        this.plan = plan;
        this.seed = seed;
        this.veins = veins;
    }

    /**
     * @return every tracked ore the simulation places inside the 3x3 chunk write zone of the chunk, in placement order
     * @throws MissingTerrainException when the chunk or one of its neighbours is not available in the view
     */
    public List<OreHit> simulateChunk(OreWorldView view, int chunkX, int chunkZ) {
        Run run = new Run(view, chunkX, chunkZ);

        int originX = chunkX << 4;
        int originZ = chunkZ << 4;
        BlockPos origin = new BlockPos(originX, Math.floorDiv(view.minY(), 16) * 16, originZ);

        WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0L));
        long decorationSeed = random.setDecorationSeed(seed, originX, originZ);

        Set<Holder<Biome>> biomeHolders = new HashSet<>();
        Set<ResourceKey<Biome>> possibleBiomes = collectBiomes(view, chunkX, chunkZ, biomeHolders);

        // Large noise-based veins come from the terrain pass and exist before any feature runs, so they also block features.
        if (veins != null) {
            for (OreHit vein : veins.veins(chunkX, chunkZ, view.minY(), view.maxY() - view.minY() + 1, run.biomeManager, biomeHolders)) {
                run.write(vein.pos().getX(), vein.pos().getY(), vein.pos().getZ(), vein.block().defaultBlockState());
            }
        }

        List<FeatureSorter.StepFeatureData> steps = plan.steps();

        for (int stepIndex = 0; stepIndex < steps.size(); stepIndex++) {
            FeatureSorter.StepFeatureData step = steps.get(stepIndex);

            IntArraySet possibleFeatures = new IntArraySet();
            for (ResourceKey<Biome> biome : possibleBiomes) {
                BiomeGenerationSettings settings = plan.settings(biome);
                if (settings == null) continue;

                var featuresInBiome = settings.features();
                if (stepIndex < featuresInBiome.size()) {
                    featuresInBiome.get(stepIndex).stream()
                        .map(Holder::value)
                        .forEach(feature -> possibleFeatures.add(step.indexMapping().applyAsInt(feature)));
                }
            }

            int[] indices = possibleFeatures.toIntArray();
            Arrays.sort(indices);

            for (int globalIndex : indices) {
                PlacedFeature feature = step.features().get(globalIndex);
                random.setFeatureSeed(decorationSeed, globalIndex, stepIndex);

                if (plan.isSimulatable(feature)) placeFeature(feature, random, origin, run);
            }
        }

        return run.hits;
    }

    private Set<ResourceKey<Biome>> collectBiomes(OreWorldView view, int chunkX, int chunkZ, Set<Holder<Biome>> holders) {
        Set<ResourceKey<Biome>> biomes = new HashSet<>();

        int minQuartY = view.minY() >> 2;
        int maxQuartY = view.maxY() >> 2;

        for (int qx = (chunkX - 1) * 4; qx < (chunkX + 2) * 4; qx++) {
            for (int qz = (chunkZ - 1) * 4; qz < (chunkZ + 2) * 4; qz++) {
                for (int qy = minQuartY; qy <= maxQuartY; qy++) {
                    Holder<Biome> biome = view.noiseBiome(qx, qy, qz);
                    if (biome == null) throw MISSING;

                    holders.add(biome);
                    Optional<ResourceKey<Biome>> key = biome.unwrapKey();
                    if (key.isPresent() && plan.isSourceBiome(key.get())) biomes.add(key.get());
                }
            }
        }

        return biomes;
    }

    // FeaturePlacer.place

    private void placeFeature(PlacedFeature placed, RandomSource random, BlockPos origin, Run run) {
        AbstractOreFeature ore = (AbstractOreFeature) placed.feature().value();
        List<PlacementModifier> placement = placed.placement();

        if (placement.isEmpty()) {
            placeOre(ore, random, origin, run);
            return;
        }

        List<BlockPos> positions = new ArrayList<>();
        IntArrayList modifierIndices = new IntArrayList();
        List<BlockPos> modified = new ArrayList<>();

        positions.add(origin);
        modifierIndices.add(0);

        while (!positions.isEmpty()) {
            BlockPos pos = positions.removeLast();
            int modifierIndex = modifierIndices.removeInt(modifierIndices.size() - 1);

            modified.clear();
            applyModifier(placement.get(modifierIndex), placed, random, pos, modified::add, run);

            int next = modifierIndex + 1;
            if (next < placement.size()) {
                for (int i = modified.size() - 1; i >= 0; i--) {
                    positions.add(modified.get(i));
                    modifierIndices.add(next);
                }
            } else {
                for (BlockPos placePos : modified) placeOre(ore, random, placePos, run);
            }
        }
    }

    private void applyModifier(PlacementModifier modifier, PlacedFeature placed, RandomSource random, BlockPos pos, Consumer<BlockPos> output, Run run) {
        if (modifier instanceof HeightRangePlacement heightRange) {
            output.accept(pos.atY(heightRange.height().sample(random, plan.generationContext())));
        } else if (modifier instanceof BiomeFilter) {
            Optional<ResourceKey<Biome>> key = run.biomeManager.getBiome(pos).unwrapKey();
            BiomeGenerationSettings settings = key.map(plan::settings).orElse(null);
            if (settings != null && settings.hasFeature(placed)) output.accept(pos);
        } else {
            // RepeatingPlacement, InSquarePlacement and RarityFilter never touch the context (checked in FeaturePlan#isSupported).
            modifier.modify(null, random, pos, output);
        }
    }

    private void placeOre(AbstractOreFeature ore, RandomSource random, BlockPos origin, Run run) {
        if (ore instanceof OreFeature) placeVein(ore, random, origin, run);
        else if (ore instanceof ScatteredOreFeature) placeScattered(ore, random, origin, run);
    }

    // OreFeature.place / doPlace

    private void placeVein(AbstractOreFeature ore, RandomSource random, BlockPos origin, Run run) {
        int size = ore.size();

        float dir = random.nextFloat() * (float) Math.PI;
        float spreadXY = size / 8.0F;
        int maxRadius = Mth.ceil((size / 16.0F * 2.0F + 1.0F) / 2.0F);
        double x0 = origin.getX() + Math.sin(dir) * spreadXY;
        double x1 = origin.getX() - Math.sin(dir) * spreadXY;
        double z0 = origin.getZ() + Math.cos(dir) * spreadXY;
        double z1 = origin.getZ() - Math.cos(dir) * spreadXY;
        double y0 = origin.getY() + random.nextInt(3) - 2;
        double y1 = origin.getY() + random.nextInt(3) - 2;
        int xStart = origin.getX() - Mth.ceil(spreadXY) - maxRadius;
        int yStart = origin.getY() - 2 - maxRadius;
        int zStart = origin.getZ() - Mth.ceil(spreadXY) - maxRadius;
        int sizeXZ = 2 * (Mth.ceil(spreadXY) + maxRadius);
        int sizeY = 2 * (2 + maxRadius);

        for (int xprobe = xStart; xprobe <= xStart + sizeXZ; xprobe++) {
            for (int zprobe = zStart; zprobe <= zStart + sizeXZ; zprobe++) {
                int floor = run.view.oceanFloor(xprobe, zprobe);
                if (floor == Integer.MIN_VALUE) throw MISSING;

                if (yStart <= floor) {
                    fillVein(ore, run, random, x0, x1, z0, z1, y0, y1, xStart, yStart, zStart, sizeXZ, sizeY);
                    return;
                }
            }
        }
    }

    private void fillVein(AbstractOreFeature ore, Run run, RandomSource random, double x0, double x1, double z0, double z1, double y0, double y1,
                          int xStart, int yStart, int zStart, int sizeXZ, int sizeY) {
        int size = ore.size();
        BitSet tested = new BitSet(sizeXZ * sizeY * sizeXZ);
        BlockPos.MutableBlockPos orePos = new BlockPos.MutableBlockPos();
        double[] data = new double[size * 4];

        for (int i = 0; i < size; i++) {
            float step = (float) i / size;
            double xx = Mth.lerp(step, x0, x1);
            double yy = Mth.lerp(step, y0, y1);
            double zz = Mth.lerp(step, z0, z1);
            double ss = random.nextDouble() * size / 16.0;
            double r = ((Mth.sin((float) Math.PI * step) + 1.0F) * ss + 1.0) / 2.0;
            data[i * 4] = xx;
            data[i * 4 + 1] = yy;
            data[i * 4 + 2] = zz;
            data[i * 4 + 3] = r;
        }

        for (int i1 = 0; i1 < size - 1; i1++) {
            if (!(data[i1 * 4 + 3] <= 0.0)) {
                for (int i2 = i1 + 1; i2 < size; i2++) {
                    if (!(data[i2 * 4 + 3] <= 0.0)) {
                        double dx = data[i1 * 4] - data[i2 * 4];
                        double dy = data[i1 * 4 + 1] - data[i2 * 4 + 1];
                        double dz = data[i1 * 4 + 2] - data[i2 * 4 + 2];
                        double dr = data[i1 * 4 + 3] - data[i2 * 4 + 3];
                        if (dr * dr > dx * dx + dy * dy + dz * dz) {
                            if (dr > 0.0) data[i2 * 4 + 3] = -1.0;
                            else data[i1 * 4 + 3] = -1.0;
                        }
                    }
                }
            }
        }

        for (int i = 0; i < size; i++) {
            double r = data[i * 4 + 3];
            if (r < 0.0) continue;

            double xx = data[i * 4];
            double yy = data[i * 4 + 1];
            double zz = data[i * 4 + 2];
            int xMin = Math.max(Mth.floor(xx - r), xStart);
            int yMin = Math.max(Mth.floor(yy - r), yStart);
            int zMin = Math.max(Mth.floor(zz - r), zStart);
            int xMax = Math.max(Mth.floor(xx + r), xMin);
            int yMax = Math.max(Mth.floor(yy + r), yMin);
            int zMax = Math.max(Mth.floor(zz + r), zMin);

            for (int x = xMin; x <= xMax; x++) {
                double xd = (x + 0.5 - xx) / r;
                if (xd * xd >= 1.0) continue;

                for (int y = yMin; y <= yMax; y++) {
                    double yd = (y + 0.5 - yy) / r;
                    if (xd * xd + yd * yd >= 1.0) continue;

                    for (int z = zMin; z <= zMax; z++) {
                        double zd = (z + 0.5 - zz) / r;
                        if (xd * xd + yd * yd + zd * zd < 1.0 && !run.isOutsideBuildHeight(y)) {
                            int bitSetIndex = x - xStart + (y - yStart) * sizeXZ + (z - zStart) * sizeXZ * sizeY;
                            if (tested.get(bitSetIndex)) continue;
                            tested.set(bitSetIndex);

                            orePos.set(x, y, z);
                            if (!run.canWrite(x, z)) continue;

                            BlockState current = run.getState(x, y, z);
                            for (BlockReplacement target : ore.targetStates()) {
                                if (ore.canPlaceOre(current, run::getState, random, target, orePos)) {
                                    run.write(x, y, z, target.state());
                                    break;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ScatteredOreFeature.place

    private void placeScattered(AbstractOreFeature ore, RandomSource random, BlockPos origin, Run run) {
        int tries = random.nextInt(ore.size() + 1);
        BlockPos.MutableBlockPos target = new BlockPos.MutableBlockPos();

        for (int i = 0; i < tries; i++) {
            int maxDist = Math.min(i, 7);
            int xd = scatterOffset(random, maxDist);
            int yd = scatterOffset(random, maxDist);
            int zd = scatterOffset(random, maxDist);
            target.setWithOffset(origin, xd, yd, zd);

            BlockState current = run.getState(target);
            for (BlockReplacement replacement : ore.targetStates()) {
                if (ore.canPlaceOre(current, run::getState, random, replacement, target)) {
                    if (run.canWrite(target.getX(), target.getZ())) run.write(target.getX(), target.getY(), target.getZ(), replacement.state());
                    break;
                }
            }
        }
    }

    private static int scatterOffset(RandomSource random, int maxDistanceFromOrigin) {
        return Math.round((random.nextFloat() - random.nextFloat()) * maxDistanceFromOrigin);
    }

    /** State of one chunk simulation: the terrain view, the blocks written so far and the tracked ores found. */
    private final class Run {
        final OreWorldView view;
        final int chunkX;
        final int chunkZ;
        final BiomeManager biomeManager;
        final Long2ObjectOpenHashMap<BlockState> overlay = new Long2ObjectOpenHashMap<>();
        final List<OreHit> hits = new ArrayList<>();

        Run(OreWorldView view, int chunkX, int chunkZ) {
            this.view = view;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.biomeManager = new BiomeManager((qx, qy, qz) -> {
                Holder<Biome> biome = view.noiseBiome(qx, qy, qz);
                if (biome == null) throw MISSING;
                return biome;
            }, BiomeManager.obfuscateSeed(seed));
        }

        boolean isOutsideBuildHeight(int y) {
            return y < view.minY() || y > view.maxY();
        }

        /** Mirrors WorldGenRegion#ensureCanWrite for the features step: one chunk around the centre. */
        boolean canWrite(int x, int z) {
            return Math.abs((x >> 4) - chunkX) <= 1 && Math.abs((z >> 4) - chunkZ) <= 1;
        }

        BlockState getState(BlockPos pos) {
            return getState(pos.getX(), pos.getY(), pos.getZ());
        }

        BlockState getState(int x, int y, int z) {
            if (isOutsideBuildHeight(y)) return Blocks.AIR.defaultBlockState();

            BlockState written = overlay.get(BlockPos.asLong(x, y, z));
            if (written != null) return written;

            BlockState state = view.blockState(x, y, z);
            if (state == null) throw MISSING;

            return OreCategory.generationBase(state);
        }

        void write(int x, int y, int z, BlockState state) {
            overlay.put(BlockPos.asLong(x, y, z), state);

            OreCategory category = OreCategory.of(state);
            if (category != null) hits.add(new OreHit(new BlockPos(x, y, z), state.getBlock(), category));
        }
    }
}
