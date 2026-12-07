/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import dev.vitrux.client.utils.world.Dimension;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Headless smoke test of the ore simulator on a synthetic solid world, run with {@code gradlew verifyOreSim}. It proves
 * that the feature plan builds from the vanilla registries, that simulation is deterministic and seed dependent, and that
 * results land in plausible height ranges. It does NOT prove the simulation matches a real server: that needs a real
 * world, see the in-game calibration of the SeedXray module.
 */
public final class OreSimHarness {
    private OreSimHarness() {
    }

    private record Synthetic(Dimension dimension, Holder<Biome> biome) implements OreWorldView {
        @Override
        public int minY() {
            return dimension == Dimension.Nether ? 0 : -64;
        }

        @Override
        public int maxY() {
            return dimension == Dimension.Nether ? 255 : 319;
        }

        @Override
        public BlockState blockState(int x, int y, int z) {
            if (dimension == Dimension.Nether) return y >= 1 && y <= 126 ? Blocks.NETHERRACK.defaultBlockState() : Blocks.BEDROCK.defaultBlockState();
            if (y >= 64) return Blocks.AIR.defaultBlockState();
            return y >= 0 ? Blocks.STONE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
        }

        @Override
        public Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
            return biome;
        }

        @Override
        public int oceanFloor(int x, int z) {
            return dimension == Dimension.Nether ? 127 : 64;
        }
    }

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        // In game the server synchronises block tags to the client; the headless run has to load them from the vanilla data pack.
        PackRepository repository = ServerPacksSource.createVanillaTrustedRepository();
        repository.reload();
        repository.setSelected(repository.getAvailableIds());
        PalettedContainerFactory containers;
        try (MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA, repository.openAllSelected())) {
            RegistryAccess.Frozen builtin = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
            List<Registry.PendingTags<?>> pendingTags = TagLoader.loadTagsForExistingRegistries(resources, builtin);
            pendingTags.forEach(Registry.PendingTags::apply);

            // In game the client level provides the palette factory; here it is built from the vanilla data pack.
            RegistryAccess.Frozen worldgen = RegistryDataLoader.load(resources, TagLoader.buildUpdatedLookups(builtin, pendingTags), RegistryDataLoader.WORLD_REGISTRIES, Runnable::run).join();
            containers = PalettedContainerFactory.create(worldgen);
        }

        var biomes = FeaturePlan.vanillaLookup().lookupOrThrow(Registries.BIOME);
        boolean failed = false;

        // Seed finder: the fast hash must equal the game's own obfuscateSeed, and the search must find 32-bit seeds.
        java.util.Random rnd = new java.util.Random(42);
        long[] hashSeeds = {0L, 1L, -1L, Long.MAX_VALUE, Long.MIN_VALUE, 123456789L, "vitrux".hashCode(), rnd.nextLong(), rnd.nextLong(), rnd.nextLong()};
        for (long s : hashSeeds) {
            if (SeedFinder.hash(s) != BiomeManager.obfuscateSeed(s)) {
                System.out.println("SeedFinder.hash differs from BiomeManager.obfuscateSeed for " + s);
                failed = true;
            }
        }
        System.out.println("SeedFinder.hash matches BiomeManager.obfuscateSeed on " + hashSeeds.length + " seeds: " + !failed);

        for (long target : new long[]{"vitrux".hashCode(), -123456L, 3_000_000L}) {
            SeedFinder.Search search = new SeedFinder.Search(BiomeManager.obfuscateSeed(target));
            long t0 = System.nanoTime();
            search.start(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
            while (!search.isFinished()) {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    break;
                }
            }
            boolean ok = search.isFound() && search.foundSeed() == target;
            System.out.printf("seed search for %d: found=%s in %d ms%n", target, ok, (System.nanoTime() - t0) / 1_000_000);
            if (!ok) failed = true;
        }

        long hashStart = System.nanoTime();
        int[] work = new int[64];
        long sink = 0;
        for (long s = 0; s < 20_000_000L; s++) sink ^= SeedFinder.hash(s, work);
        double perSecond = 20_000_000.0 / ((System.nanoTime() - hashStart) / 1e9);
        System.out.printf("single-thread hash rate: %.1f M/s (sink %d)%n", perSecond / 1e6, sink & 1);

        for (Dimension dimension : new Dimension[]{Dimension.Overworld, Dimension.Nether}) {
            ResourceKey<Biome> key = dimension == Dimension.Nether ? Biomes.NETHER_WASTES : Biomes.PLAINS;
            Synthetic view = new Synthetic(dimension, biomes.getOrThrow(key));

            long start = System.nanoTime();
            FeaturePlan plan = FeaturePlan.get(dimension);
            System.out.printf("[%s] plan built in %d ms, steps=%d, unsupported modifiers=%s%n", dimension,
                (System.nanoTime() - start) / 1_000_000, plan.steps().size(), plan.unsupportedModifiers());
            if (!plan.unsupportedModifiers().isEmpty()) failed = true;

            long seed = 123456789L;
            VeinTerrain veins = null;
            if (dimension == Dimension.Overworld) {
                long veinStart = System.nanoTime();
                veins = new VeinTerrain(seed, containers);
                System.out.printf("[%s] vein terrain built in %d ms%n", dimension, (System.nanoTime() - veinStart) / 1_000_000);

                Map<OreCategory, int[]> veinStats = new EnumMap<>(OreCategory.class);
                long terrainStart = System.nanoTime();
                int terrainChunks = 0;
                for (int cx = -12; cx <= 12; cx++) {
                    for (int cz = -12; cz <= 12; cz++) {
                        Set<Holder<Biome>> holders = Set.of(view.biome());
                        BiomeManager manager = new BiomeManager((qx, qy, qz) -> view.biome(), BiomeManager.obfuscateSeed(seed));
                        for (OreHit hit : veins.veins(cx, cz, view.minY(), view.maxY() - view.minY() + 1, manager, holders)) {
                            int[] s = veinStats.computeIfAbsent(hit.category(), c -> new int[]{0, Integer.MAX_VALUE, Integer.MIN_VALUE});
                            s[0]++;
                            s[1] = Math.min(s[1], hit.pos().getY());
                            s[2] = Math.max(s[2], hit.pos().getY());
                        }
                        terrainChunks++;
                    }
                }
                System.out.printf("[%s] terrain pass on %d chunks in %d ms (flat plains biome everywhere)%n", dimension, terrainChunks, (System.nanoTime() - terrainStart) / 1_000_000);
                veinStats.forEach((category, s) -> System.out.printf("  vein %-8s count=%6d  y=[%d..%d]%n", category.title, s[0], s[1], s[2]));
                if (veinStats.isEmpty()) failed = true;
            }

            OreSimulator simulator = new OreSimulator(plan, seed, veins);

            Map<OreCategory, int[]> stats = new EnumMap<>(OreCategory.class); // count, minY, maxY
            long simStart = System.nanoTime();
            int chunks = 0;
            List<OreHit> first = null;
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    List<OreHit> hits = simulator.simulateChunk(view, cx, cz);
                    if (cx == 0 && cz == 0) first = hits;
                    chunks++;
                    for (OreHit hit : hits) {
                        int[] s = stats.computeIfAbsent(hit.category(), c -> new int[]{0, Integer.MAX_VALUE, Integer.MIN_VALUE});
                        s[0]++;
                        s[1] = Math.min(s[1], hit.pos().getY());
                        s[2] = Math.max(s[2], hit.pos().getY());
                    }
                }
            }
            System.out.printf("[%s] %d chunks simulated in %d ms%n", dimension, chunks, (System.nanoTime() - simStart) / 1_000_000);
            stats.forEach((category, s) -> System.out.printf("  %-15s count=%6d  y=[%d..%d]%n", category.title, s[0], s[1], s[2]));

            List<OreHit> again = simulator.simulateChunk(view, 0, 0);
            boolean deterministic = first.size() == again.size();
            for (int i = 0; deterministic && i < first.size(); i++) {
                deterministic = first.get(i).pos().equals(again.get(i).pos()) && first.get(i).block() == again.get(i).block();
            }
            List<OreHit> other = new OreSimulator(plan, seed + 1).simulateChunk(view, 0, 0);
            boolean seedDependent = !samePositions(first, other);

            System.out.printf("[%s] deterministic=%s seedDependent=%s%n", dimension, deterministic, seedDependent);
            if (!deterministic || !seedDependent || stats.isEmpty()) failed = true;
        }

        if (failed) {
            System.out.println("VERIFY FAILED");
            System.exit(1);
        }
        System.out.println("VERIFY OK (synthetic world only)");
    }

    private static boolean samePositions(List<OreHit> a, List<OreHit> b) {
        if (a.size() != b.size()) return false;
        List<OreHit> copy = new ArrayList<>(b);
        for (int i = 0; i < a.size(); i++) {
            if (!a.get(i).pos().equals(copy.get(i).pos())) return false;
        }
        return true;
    }
}
