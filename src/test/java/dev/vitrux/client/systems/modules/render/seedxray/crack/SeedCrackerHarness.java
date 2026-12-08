/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray.crack;

import dev.vitrux.client.systems.modules.render.seedxray.FeaturePlan;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Headless check of the long seed cracker against the game's own structure placement. Exits with 1 on any failure. */
public final class SeedCrackerHarness {
    private static final long TIMEOUT_NS = 600_000_000_000L;

    private static boolean failed;

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        Map<StructureKind, RandomSpreadStructurePlacement> placements = gamePlacements();
        checkConstants(placements);
        checkPlacementMatchesGame(placements);
        checkPacking();
        checkDisputedRegion();
        if ((LegacyRng.MULTIPLIER * LegacyRng.INVERSE_MULTIPLIER & LegacyRng.MASK) != 1) fail("the inverse multiplier is wrong");

        int threads = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);
        Random random = new Random(7);
        // Seeds the game picks itself (one nextLong of the same generator) and a typed 64-bit number. Short seeds are left
        // to the 32-bit search, which runs first: here they would wait for the whole quick pass.
        long[] seeds = {random.nextLong(), random.nextLong(), new Random(-99).nextLong(), -4_172_310_981_455_602_117L};
        for (long seed : seeds) checkCrack(placements, seed, random, threads);
        checkContradiction(placements, random.nextLong(), random, threads);

        System.out.println(failed ? "SEED CRACKER: FAILED" : "SEED CRACKER: OK");
        System.exit(failed ? 1 : 0);
    }

    private static Map<StructureKind, RandomSpreadStructurePlacement> gamePlacements() {
        HolderLookup.RegistryLookup<StructureSet> sets = FeaturePlan.vanillaLookup().lookupOrThrow(Registries.STRUCTURE_SET);
        Map<StructureKind, ResourceKey<StructureSet>> keys = Map.of(
            StructureKind.DESERT_PYRAMID, BuiltinStructureSets.DESERT_PYRAMIDS,
            StructureKind.SWAMP_HUT, BuiltinStructureSets.SWAMP_HUTS
        );

        Map<StructureKind, RandomSpreadStructurePlacement> placements = new EnumMap<>(StructureKind.class);
        for (StructureKind kind : StructureKind.values()) {
            ResourceKey<StructureSet> key = keys.get(kind);
            if (key == null) {
                fail("no structure set known for " + kind);
                continue;
            }
            StructurePlacement placement = sets.getOrThrow(key).value().placement();
            if (placement instanceof RandomSpreadStructurePlacement spread) placements.put(kind, spread);
            else fail(kind + " is not placed by a random spread in this game version");
        }
        return placements;
    }

    private static void checkConstants(Map<StructureKind, RandomSpreadStructurePlacement> placements) {
        placements.forEach((kind, placement) -> {
            boolean same = placement.spacing() == kind.spacing && placement.separation() == kind.separation && placement.spreadType() == RandomSpreadType.LINEAR;
            System.out.printf("%s: spacing %d, separation %d, %s: %s%n", kind, placement.spacing(), placement.separation(), placement.spreadType(), same ? "matches" : "DIFFERS");
            if (!same) failed = true;
        });
    }

    /** The salt is protected in the game: it is checked through the positions it produces. */
    private static void checkPlacementMatchesGame(Map<StructureKind, RandomSpreadStructurePlacement> placements) {
        Random random = new Random(11);
        LegacyRng rng = new LegacyRng();
        int checks = 0;
        for (Map.Entry<StructureKind, RandomSpreadStructurePlacement> entry : placements.entrySet()) {
            for (int i = 0; i < 2000; i++) {
                long seed = random.nextLong();
                StructureSighting sighting = gameSighting(entry.getKey(), entry.getValue(), seed, random.nextInt(4000) - 2000, random.nextInt(4000) - 2000);
                if (!SeedCracker.fits(seed, sighting, rng)) fail(entry.getKey() + " placement differs from the game for seed " + seed);
                checks++;
            }
        }
        System.out.println("placement matches the game on " + checks + " regions: " + !failed);
    }

    private static void checkPacking() {
        for (StructureKind kind : StructureKind.values()) {
            for (int[] chunk : new int[][]{{0, 0}, {-1, -1}, {23, -9}, {-1_874_991, 1_874_998}}) {
                int x = Math.floorDiv(chunk[0], kind.spacing) * kind.spacing + Math.floorMod(chunk[0], kind.limit);
                int z = Math.floorDiv(chunk[1], kind.spacing) * kind.spacing + Math.floorMod(chunk[1], kind.limit);
                StructureSighting sighting = new StructureSighting(kind, x, z);
                if (!sighting.equals(StructureSighting.unpack(sighting.pack()))) fail("packing loses " + sighting);
            }
        }
    }

    /** Two chunks for one region: one is misread, so neither may be used. */
    private static void checkDisputedRegion() {
        SightingBook book = new SightingBook();
        book.add(new StructureSighting(StructureKind.SWAMP_HUT, 5, 7));
        book.add(new StructureSighting(StructureKind.SWAMP_HUT, 5, 7));
        boolean once = book.size() == 1;
        book.add(new StructureSighting(StructureKind.SWAMP_HUT, 6, 7));
        book.add(new StructureSighting(StructureKind.SWAMP_HUT, 5, 7));
        book.add(new StructureSighting(StructureKind.DESERT_PYRAMID, 5, 7));
        boolean ok = once && book.size() == 1 && book.count(StructureKind.DESERT_PYRAMID) == 1;
        System.out.println("disputed regions are dropped: " + ok);
        if (!ok) failed = true;
    }

    private static void checkCrack(Map<StructureKind, RandomSpreadStructurePlacement> placements, long seed, Random random, int threads) {
        List<StructureSighting> sightings = sightings(placements, seed, random);
        SeedCracker cracker = run(sightings, BiomeManager.obfuscateSeed(seed), threads);
        boolean ok = cracker.isFound() && cracker.foundSeed() == seed;
        System.out.printf("crack %d from %d structures: %s%n", seed, sightings.size(), ok ? "found" : "NOT FOUND (" + cracker.foundSeed() + ")");
        if (!ok) failed = true;
    }

    /** One structure moved by a chunk: no seed fits, and the search must say so instead of finding a wrong one. */
    private static void checkContradiction(Map<StructureKind, RandomSpreadStructurePlacement> placements, long seed, Random random, int threads) {
        List<StructureSighting> sightings = new ArrayList<>(sightings(placements, seed, random));
        StructureSighting first = sightings.getFirst();
        int movedX = first.offsetX() == 0 ? first.chunkX() + 1 : first.chunkX() - 1;
        sightings.set(0, new StructureSighting(first.kind(), movedX, first.chunkZ()));

        SeedCracker cracker = run(sightings, BiomeManager.obfuscateSeed(seed), threads);
        boolean ok = !cracker.isFound() && cracker.isExhausted();
        System.out.println("contradicting structures give no seed: " + ok);
        if (!ok) failed = true;
    }

    private static List<StructureSighting> sightings(Map<StructureKind, RandomSpreadStructurePlacement> placements, long seed, Random random) {
        List<StructureSighting> sightings = new ArrayList<>();
        StructureKind[] kinds = StructureKind.values();
        for (int i = 0; i < SeedCracker.MIN_SIGHTINGS; i++) {
            StructureKind kind = kinds[i % kinds.length];
            // Distinct regions, near and far from the origin, on both sides
            sightings.add(gameSighting(kind, placements.get(kind), seed, (i - 2) * 3 + random.nextInt(2), (1 - i) * 5 - random.nextInt(2)));
        }
        return sightings;
    }

    private static StructureSighting gameSighting(StructureKind kind, RandomSpreadStructurePlacement placement, long seed, int regionX, int regionZ) {
        ChunkPos chunk = placement.getPotentialStructureChunk(seed, regionX * placement.spacing(), regionZ * placement.spacing());
        return new StructureSighting(kind, chunk.x(), chunk.z());
    }

    private static SeedCracker run(List<StructureSighting> sightings, long hash, int threads) {
        SeedCracker cracker = new SeedCracker(sightings, hash);
        System.out.println("  low candidates: " + SeedCracker.lowCandidates(sightings.toArray(StructureSighting[]::new)).length);
        long start = System.nanoTime();
        cracker.start(threads);
        while (!cracker.isFinished()) {
            if (System.nanoTime() - start > TIMEOUT_NS) {
                cracker.cancel();
                fail("crack took longer than " + TIMEOUT_NS / 1_000_000_000L + " s");
                break;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                cracker.cancel();
                break;
            }
        }
        System.out.printf("  %d threads, %d ms%n", threads, (System.nanoTime() - start) / 1_000_000);
        return cracker;
    }

    private static void fail(String message) {
        System.out.println("FAIL: " + message);
        failed = true;
    }
}
