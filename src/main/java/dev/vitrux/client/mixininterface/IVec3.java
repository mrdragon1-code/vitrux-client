/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

@SuppressWarnings("UnusedReturnValue")
public interface IVec3 {
    Vec3 vitrux$set(double x, double y, double z);

    default Vec3 vitrux$set(Vec3i vec) {
        return vitrux$set(vec.getX(), vec.getY(), vec.getZ());
    }

    default Vec3 vitrux$set(Vector3d vec) {
        return vitrux$set(vec.x, vec.y, vec.z);
    }

    default Vec3 vitrux$set(Vec3 pos) {
        return vitrux$set(pos.x, pos.y, pos.z);
    }

    Vec3 vitrux$setXZ(double x, double z);

    Vec3 vitrux$setY(double y);
}
