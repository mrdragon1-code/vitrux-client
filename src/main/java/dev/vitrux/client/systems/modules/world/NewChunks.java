/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world;

import dev.vitrux.client.events.render.Render3DEvent;
import dev.vitrux.client.events.world.BlockUpdateEvent;
import dev.vitrux.client.events.world.ChunkDataEvent;
import dev.vitrux.client.renderer.ShapeMode;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.render.color.SettingColor;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;

/**
 * Tells chunks the server has just made from chunks someone had loaded before, by their liquids: water and lava only
 * start to flow once a chunk is loaded for the first time. A chunk that arrives with liquid already flowing is old, one
 * where it starts flowing in front of you is new. Chunks without liquids cannot be told apart and stay unmarked.
 */
public class NewChunks extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> height = sgGeneral.add(new IntSetting.Builder()
        .name("height")
        .description("Height the chunk marks are drawn at.")
        .defaultValue(63)
        .range(-64, 320)
        .sliderRange(-64, 320)
        .build()
    );

    private final Setting<Boolean> showOld = sgGeneral.add(new BoolSetting.Builder()
        .name("show-old")
        .description("Marks the chunks that were visited before too.")
        .defaultValue(false)
        .build()
    );

    private final Setting<ShapeMode> shapeMode = sgGeneral.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("How the marks are rendered.")
        .defaultValue(ShapeMode.Both)
        .build()
    );

    private final Setting<SettingColor> newColor = sgGeneral.add(new ColorSetting.Builder()
        .name("new-color")
        .description("Color of new chunks.")
        .defaultValue(new SettingColor(255, 80, 80, 60))
        .build()
    );

    private final Setting<SettingColor> oldColor = sgGeneral.add(new ColorSetting.Builder()
        .name("old-color")
        .description("Color of old chunks.")
        .defaultValue(new SettingColor(80, 255, 140, 40))
        .visible(showOld::get)
        .build()
    );

    private final LongSet newChunks = new LongOpenHashSet(), oldChunks = new LongOpenHashSet();
    private String dimension;

    public NewChunks() {
        super(Categories.World, "new-chunks", "Marks chunks nobody had loaded before, judging by flowing liquids.");
    }

    @Override
    public void onActivate() {
        clear();
    }

    @Override
    public void onDeactivate() {
        clear();
    }

    @Override
    public String getInfoString() {
        return String.valueOf(newChunks.size());
    }

    private void clear() {
        newChunks.clear();
        oldChunks.clear();
        dimension = null;
    }

    /** The two dimensions of a world use the same coordinates: start over when crossing. */
    private void checkDimension() {
        String current = PlayerUtils.getDimension().name();
        if (!current.equals(dimension)) {
            clear();
            dimension = current;
        }
    }

    @EventHandler
    private void onChunkData(ChunkDataEvent event) {
        if (!Utils.canUpdate()) return;
        checkDimension();

        LevelChunk chunk = event.chunk();
        long key = ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z());
        if (newChunks.contains(key)) return;

        for (LevelChunkSection section : chunk.getSections()) {
            if (section.maybeHas(NewChunks::isFlowing)) {
                oldChunks.add(key);
                return;
            }
        }
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (!Utils.canUpdate() || !isFlowing(event.newState) || (event.oldState != null && isFlowing(event.oldState))) return;
        checkDimension();

        long key = ChunkPos.pack(SectionPos.blockToSectionCoord(event.pos.getX()), SectionPos.blockToSectionCoord(event.pos.getZ()));
        if (!oldChunks.contains(key)) newChunks.add(key);
    }

    private static boolean isFlowing(BlockState state) {
        FluidState fluid = state.getFluidState();
        return !fluid.isEmpty() && !fluid.isSource();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (dimension == null || !dimension.equals(PlayerUtils.getDimension().name())) return;

        render(event, newChunks, newColor.get());
        if (showOld.get()) render(event, oldChunks, oldColor.get());
    }

    private void render(Render3DEvent event, LongSet chunks, SettingColor color) {
        int distance = mc.options.getEffectiveRenderDistance() + 1;
        ChunkPos center = mc.player.chunkPosition();
        int y = height.get();

        for (long key : chunks) {
            int x = ChunkPos.getX(key), z = ChunkPos.getZ(key);
            if (Math.abs(x - center.x()) > distance || Math.abs(z - center.z()) > distance) continue;

            event.renderer.box(x * 16.0, y, z * 16.0, x * 16.0 + 16, y, z * 16.0 + 16, color, color, shapeMode.get(), 0);
        }
    }
}
