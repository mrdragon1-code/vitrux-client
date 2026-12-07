/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.systems.modules.render;

import dev.vexora.client.MixinPlugin;
import dev.vexora.client.events.render.Render3DEvent;
import dev.vexora.client.events.render.RenderBlockEntityEvent;
import dev.vexora.client.events.world.AmbientOcclusionEvent;
import dev.vexora.client.events.world.ChunkOcclusionEvent;
import dev.vexora.client.gui.GuiTheme;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.mixin.BlockEntityRenderStateAccessor;
import dev.vexora.client.renderer.ShapeMode;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.utils.render.NametagUtils;
import dev.vexora.client.utils.render.color.Color;
import dev.vexora.client.utils.render.color.SettingColor;
import dev.vexora.client.utils.world.BlockUtils;
import dev.vexora.client.utils.world.HiddenContainers;
import meteordevelopment.orbit.EventHandler;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.List;

public class Xray extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public static final List<Block> ORES = List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.ANCIENT_DEBRIS);

    private final Setting<List<Block>> blocks = sgGeneral.add(new BlockListSetting.Builder()
        .name("whitelist")
        .description("Which blocks to show x-rayed.")
        .defaultValue(ORES)
        .onChanged(_ -> {
            if (isActive()) {
                mc.levelExtractor.allChanged();
            }
        })
        .build()
    );

    public final Setting<Integer> opacity = sgGeneral.add(new IntSetting.Builder()
        .name("opacity")
        .description("The opacity for all other blocks.")
        .defaultValue(25)
        .range(0, 255)
        .sliderMax(255)
        .onChanged(_ -> {
            if (isActive()) {
                mc.levelExtractor.allChanged();
            }
        })
        .build()
    );

    private final Setting<FluidOpacity> fluidOpacity = sgGeneral.add(new EnumSetting.Builder<FluidOpacity>()
        .name("fluid-opacity")
        .description("Which fluids should use xray opacity.")
        .defaultValue(FluidOpacity.Both)
        .onChanged(_ -> {
            if (isActive()) {
                mc.levelExtractor.allChanged();
            }
        })
        .build()
    );

    private final Setting<Boolean> exposedOnly = sgGeneral.add(new BoolSetting.Builder()
        .name("exposed-only")
        .description("Show only exposed ores.")
        .defaultValue(false)
        .onChanged(_ -> {
            if (isActive()) {
                mc.levelExtractor.allChanged();
            }
        })
        .build());

    private final SettingGroup sgHidden = settings.createGroup("Hidden Containers");

    private final Setting<Boolean> hiddenContainers = sgHidden.add(new BoolSetting.Builder()
        .name("hidden-containers")
        .description("Marks containers that the server hid from the block data but still lists in the chunk packet.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> hiddenContainerColor = sgHidden.add(new ColorSetting.Builder()
        .name("hidden-container-color")
        .description("The color of hidden containers.")
        .defaultValue(new SettingColor(255, 0, 200, 255))
        .visible(hiddenContainers::get)
        .build()
    );

    private final Setting<Integer> hiddenContainerFill = sgHidden.add(new IntSetting.Builder()
        .name("hidden-container-fill-opacity")
        .description("The opacity of the box fill.")
        .defaultValue(50)
        .range(0, 255)
        .sliderMax(255)
        .visible(hiddenContainers::get)
        .build()
    );

    private final Color hiddenLine = new Color(0, 0, 0, 0);
    private final Color hiddenSide = new Color(0, 0, 0, 0);

    public Xray() {
        super(Categories.XRay, "xray", "Only renders specified blocks. Good for mining.");
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!hiddenContainers.get() || mc.level == null) return;

        hiddenLine.set(hiddenContainerColor.get());
        hiddenSide.set(hiddenLine);
        hiddenSide.a = hiddenContainerFill.get();

        HiddenContainers.forEach(mc.level, pos -> {
            if (NametagUtils.inView(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1)) {
                event.renderer.box(pos, hiddenSide, hiddenLine, ShapeMode.Both, 0);
            }
        });
    }

    @Override
    public void onActivate() {
        mc.levelExtractor.allChanged();
    }

    @Override
    public void onDeactivate() {
        mc.levelExtractor.allChanged();
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        if (MixinPlugin.isIrisPresent && IrisApi.getInstance().isShaderPackInUse())
            return theme.label("Warning: Due to shaders in use, opacity is overridden to 0.");

        return null;
    }

    @EventHandler
    private void onRenderBlockEntity(RenderBlockEntityEvent event) {
        BlockState state = ((BlockEntityRenderStateAccessor) event.blockEntityState).vexora$getBlockState();
        if (getAlpha(state, event.blockEntityState.blockPos) == 0) event.cancel();
    }

    @EventHandler
    private void onChunkOcclusion(ChunkOcclusionEvent event) {
        event.cancel();
    }

    @EventHandler
    private void onAmbientOcclusion(AmbientOcclusionEvent event) {
        event.lightLevel = 1;
    }

    public boolean modifyDrawSide(BlockState state, BlockGetter view, BlockPos pos, Direction facing, boolean returns) {
        if (!returns && !isBlocked(state.getBlock(), pos)) {
            BlockPos adjPos = pos.relative(facing);
            BlockState adjState = view.getBlockState(adjPos);
            return adjState.getFaceOcclusionShape(facing.getOpposite()) != Shapes.block() || adjState.getBlock() != state.getBlock() || !adjState.isSolidRender() || isBlocked(adjState.getBlock(), adjPos);
        }

        return returns;
    }

    public boolean isBlocked(Block block, BlockPos blockPos) {
        return !(blocks.get().contains(block) && (!exposedOnly.get() || (blockPos == null || BlockUtils.isExposed(blockPos))));
    }

    public static int getAlpha(BlockState state, BlockPos pos) {
        WallHack wallHack = Modules.get().get(WallHack.class);
        Xray xray = Modules.get().get(Xray.class);
        Block block = state.getBlock();

        if (wallHack.isActive() && wallHack.blocks.get().contains(block)) {
            if (MixinPlugin.isIrisPresent && IrisApi.getInstance().isShaderPackInUse()) return 0;

            int alpha;

            if (xray.isActive()) alpha = xray.opacity.get();
            else alpha = wallHack.opacity.get();

            return alpha;
        } else if (xray.isActive() && !wallHack.isActive() && xray.isBlocked(block, pos)) {
            return (MixinPlugin.isIrisPresent && IrisApi.getInstance().isShaderPackInUse()) ? 0 : xray.opacity.get();
        }

        return -1;
    }

    public static int getFluidAlpha(FluidState state, BlockPos pos) {
        WallHack wallHack = Modules.get().get(WallHack.class);
        Xray xray = Modules.get().get(Xray.class);
        Block fluidBlock = state.createLegacyBlock().getBlock();

        if (wallHack.isActive() && wallHack.blocks.get().contains(fluidBlock)) {
            if (MixinPlugin.isIrisPresent && IrisApi.getInstance().isShaderPackInUse()) return 0;

            return xray.isActive() ? xray.opacity.get() : wallHack.opacity.get();
        } else if (xray.isActive() && !wallHack.isActive() && xray.shouldApplyFluidOpacity(state) && xray.isBlocked(fluidBlock, pos)) {
            return (MixinPlugin.isIrisPresent && IrisApi.getInstance().isShaderPackInUse()) ? 0 : xray.opacity.get();
        }

        return -1;
    }

    private boolean shouldApplyFluidOpacity(FluidState state) {
        return switch (fluidOpacity.get()) {
            case None -> false;
            case Water -> state.is(FluidTags.WATER);
            case Lava -> state.is(FluidTags.LAVA);
            case Both -> state.is(FluidTags.WATER) || state.is(FluidTags.LAVA);
        };
    }

    public enum FluidOpacity {
        None,
        Water,
        Lava,
        Both
    }
}
