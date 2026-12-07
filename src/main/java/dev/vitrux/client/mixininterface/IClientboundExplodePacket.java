/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

public interface IClientboundExplodePacket {
    void vitrux$setVelocityX(float velocity);

    void vitrux$setVelocityY(float velocity);

    void vitrux$setVelocityZ(float velocity);
}
