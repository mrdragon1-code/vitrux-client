/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixininterface;

import com.mojang.blaze3d.pipeline.RenderTarget;

public interface ILevelRenderer {
    void vitrux$pushEntityOutlineFramebuffer(RenderTarget framebuffer);

    void vitrux$popEntityOutlineFramebuffer();
}
