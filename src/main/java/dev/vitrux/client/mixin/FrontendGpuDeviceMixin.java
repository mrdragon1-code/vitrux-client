/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixin;

import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.backend.api.RenderPassBackend;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import dev.vitrux.client.mixininterface.IGpuDevice;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(FrontendGpuDevice.class)
public abstract class FrontendGpuDeviceMixin implements IGpuDevice {
    @Shadow
    @Final
    private GpuDeviceBackend backend;

    @Override
    public void vitrux$pushScissor(int x, int y, int width, int height) {
        ((IGpuDevice) backend).vitrux$pushScissor(x, y, width, height);
    }

    @Override
    public void vitrux$popScissor() {
        ((IGpuDevice) backend).vitrux$popScissor();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void vitrux$onCreateRenderPass(RenderPassBackend backend) {
        ((IGpuDevice) this.backend).vitrux$onCreateRenderPass(backend);
    }
}
