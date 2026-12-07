/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

public interface IRenderPipeline {
    void vitrux$setLineSmooth(boolean lineSmooth);

    boolean vitrux$getLineSmooth();
}
