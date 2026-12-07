/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Read access to the terrain around a chunk, as the simulator needs it. Implemented on top of the client level in the
 * game and on top of region files in the offline verification harness.
 */
public interface OreWorldView {
    /** Lowest block Y of the dimension (inclusive). */
    int minY();

    /** Highest block Y of the dimension (inclusive). */
    int maxY();

    /** Block state at the position, or {@code null} when that part of the world is not available. */
    @Nullable BlockState blockState(int x, int y, int z);

    /** Noise biome at quart coordinates (block coordinate shifted right by two), or {@code null} when unavailable. */
    @Nullable Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ);

    /** First free Y above the ocean-floor heightmap of the column, or {@link Integer#MIN_VALUE} when unavailable. */
    int oceanFloor(int x, int z);
}
