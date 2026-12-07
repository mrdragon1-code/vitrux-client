/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

import net.minecraft.core.BlockPos;

public interface IAABB {
    void vitrux$expand(double v);

    void vitrux$set(double x1, double y1, double z1, double x2, double y2, double z2);

    default void vitrux$set(BlockPos pos) {
        vitrux$set(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
    }
}
