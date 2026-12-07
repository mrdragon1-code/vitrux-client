/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.utils.render.postprocess;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.game.ResourcePacksReloadedEvent;
import dev.vitrux.client.renderer.MeshRenderer;
import dev.vitrux.client.renderer.VitruxRenderPipelines;
import dev.vitrux.client.renderer.Texture;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.Chams;
import dev.vitrux.client.utils.PostInit;
import dev.vitrux.client.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.PngInfo;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.NonNull;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Optional;

import static dev.vitrux.client.VitruxClient.mc;

public class ChamsShader extends EntityShader {
    private static final String[] FILE_FORMATS = {"png", "jpg"};

    private static Texture IMAGE_TEX;
    private static Chams chams;

    public ChamsShader() {
        super(VitruxRenderPipelines.POST_IMAGE);
        VitruxClient.EVENT_BUS.subscribe(ChamsShader.class);
    }

    @PostInit
    public static void load() {
        try {
            ByteBuffer data = null;
            for (String fileFormat : FILE_FORMATS) {
                Optional<Resource> optional = mc.getResourceManager().getResource(VitruxClient.identifier("textures/chams." + fileFormat));
                if (optional.isEmpty()) continue;

                try (var input = optional.get().open()) {
                    data = TextureUtil.readResource(input).rewind();

                    if (fileFormat.equals("png")) {
                        PngInfo.validateHeader(data);
                        data.rewind();
                    }
                }
                break;
            }
            if (data == null) return;

            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer width = stack.mallocInt(1);
                IntBuffer height = stack.mallocInt(1);
                IntBuffer comp = stack.mallocInt(1);

                STBImage.stbi_set_flip_vertically_on_load(true);
                ByteBuffer image = STBImage.stbi_load_from_memory(data, width, height, comp, 4);

                IMAGE_TEX = new Texture(width.get(0), height.get(0), GpuFormat.RGBA8_UNORM, FilterMode.NEAREST, FilterMode.NEAREST);
                IMAGE_TEX.upload(image);

                STBImage.stbi_image_free(image);
                STBImage.stbi_set_flip_vertically_on_load(false);
            }
        } catch (IOException e) {
            VitruxClient.LOG.error("Error loading the chams shader", e);
        }
    }

    @EventHandler
    private static void onResourcePacksReloaded(ResourcePacksReloadedEvent event) {
        load();
    }

    @Override
    protected void setupPass(MeshRenderer renderer) {
        Color color = chams.shaderColor.get();

        renderer.uniform("ImageData", UNIFORM_STORAGE.writeData(new UniformData(
            color.r / 255f, color.g / 255f, color.b / 255f, color.a / 255f
        )));

        if (chams.isShader() && chams.shader.get() == Chams.Shader.Image && IMAGE_TEX != null) {
            renderer.sampler("u_TextureI", IMAGE_TEX.getTextureView(), IMAGE_TEX.getSampler());
        }
    }

    @Override
    protected boolean shouldDraw() {
        if (chams == null) chams = Modules.get().get(Chams.class);
        return chams.isShader();
    }

    @Override
    public boolean shouldDraw(Entity entity) {
        if (!shouldDraw()) return false;
        return chams.entities.get().contains(entity.getType()) && (entity != mc.player || !chams.ignoreSelfDepth.get());
    }

    // Uniforms

    private static final int UNIFORM_SIZE = new Std140SizeCalculator()
        .putVec4()
        .get();

    private static final DynamicGpuDataStorage<UniformData> UNIFORM_STORAGE = new DynamicGpuDataStorageMapped<>("Vitrux - Image UBO", UNIFORM_SIZE, GpuBuffer.USAGE_UNIFORM, 16);

    public static void flipFrame() {
        UNIFORM_STORAGE.endFrame();
    }

    private record UniformData(float r, float g, float b, float a) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(@NonNull ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer)
                .putVec4(r, g, b, a);
        }
    }
}
