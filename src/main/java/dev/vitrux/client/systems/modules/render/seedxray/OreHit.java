/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

/** One ore block the simulator expects at a position. */
public record OreHit(BlockPos pos, Block block, OreCategory category) {
}
