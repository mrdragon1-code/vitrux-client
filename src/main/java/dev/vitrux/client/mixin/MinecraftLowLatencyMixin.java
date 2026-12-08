/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import dev.vitrux.client.utils.render.latency.FramePacer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The two points of the frame loop the low-latency pacing needs. */
@Mixin(Minecraft.class)
public abstract class MinecraftLowLatencyMixin {
    // Before packets, ticks and mouse movement are handled, so they are as fresh as possible when the frame is drawn
    @Inject(method = "runTick", at = @At("HEAD"))
    private void vitrux$waitForGpu(boolean advanceGameTime, CallbackInfo ci) {
        FramePacer.beforeFrame();
    }

    @Inject(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V"))
    private void vitrux$markFrameEnd(boolean advanceGameTime, CallbackInfo ci) {
        FramePacer.beforeSubmit();
    }
}
