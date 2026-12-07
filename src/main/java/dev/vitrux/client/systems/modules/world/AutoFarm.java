/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world;

import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.player.FindItemResult;
import dev.vitrux.client.utils.player.InvUtils;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.player.Rotations;
import dev.vitrux.client.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class AutoFarm extends Module {
    /** How long a harvested spot waits for its seed before it is forgotten, in ticks. */
    private static final int REPLANT_PATIENCE = 200;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("How far away crops are harvested.")
        .defaultValue(4)
        .range(1, 5)
        .sliderRange(1, 5)
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Ticks between two actions.")
        .defaultValue(4)
        .range(1, 20)
        .sliderRange(1, 20)
        .build()
    );

    private final Setting<Boolean> replant = sgGeneral.add(new BoolSetting.Builder()
        .name("replant")
        .description("Plants again what was harvested, with the seeds in your hotbar.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Faces the crop before touching it.")
        .defaultValue(true)
        .build()
    );

    private final Map<BlockPos, Spot> harvested = new LinkedHashMap<>();
    private int timer;

    public AutoFarm() {
        super(Categories.World, "auto-farm", "Harvests the grown crops around you and plants them again.");
    }

    @Override
    public void onDeactivate() {
        harvested.clear();
        timer = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        forget();

        if (timer > 0) {
            timer--;
            return;
        }
        if (mc.gui.screen() != null) return;

        if (replant.get() && plant()) timer = delay.get();
        else if (harvest()) timer = delay.get();
    }

    private void forget() {
        for (Iterator<Map.Entry<BlockPos, Spot>> it = harvested.entrySet().iterator(); it.hasNext(); ) {
            Spot spot = it.next().getValue();
            if (++spot.age > REPLANT_PATIENCE) it.remove();
        }
    }

    private boolean plant() {
        for (Map.Entry<BlockPos, Spot> entry : harvested.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!mc.level.getBlockState(pos).isAir() || !PlayerUtils.isWithin(pos, range.get())) continue;

            BlockState ground = mc.level.getBlockState(pos.below());
            if (!ground.is(Blocks.FARMLAND) && !ground.is(Blocks.SOUL_SAND)) continue;

            FindItemResult seed = InvUtils.findInHotbar(entry.getValue().seed);
            if (!seed.found()) continue;

            harvested.remove(pos);
            act(pos.below(), () -> {
                if (!InvUtils.swap(seed.slot(), true)) return;

                Vec3 top = Vec3.atBottomCenterOf(pos);
                BlockUtils.interact(new BlockHitResult(top, Direction.UP, pos.below(), false), seed.getHand(), true);
                if (!seed.isOffhand()) InvUtils.swapBack();
            });
            return true;
        }

        return false;
    }

    private boolean harvest() {
        BlockPos center = mc.player.blockPosition();
        int reach = Mth.ceil(range.get());

        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, -2, -reach), center.offset(reach, 2, reach))) {
            if (!PlayerUtils.isWithin(pos, range.get())) continue;

            BlockState state = mc.level.getBlockState(pos);
            if (!isGrown(state)) continue;

            BlockPos crop = pos.immutable();
            if (replant.get()) harvested.put(crop, new Spot(state.getBlock().asItem()));
            act(crop, () -> BlockUtils.breakBlock(crop, true));
            return true;
        }

        return false;
    }

    private static boolean isGrown(BlockState state) {
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        return state.getBlock() instanceof NetherWartBlock && state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
    }

    private void act(BlockPos pos, Runnable action) {
        if (rotate.get()) Rotations.rotate(Rotations.getYaw(pos), Rotations.getPitch(pos), action);
        else action.run();
    }

    private static final class Spot {
        private final Item seed;
        private int age;

        private Spot(Item seed) {
            this.seed = seed;
        }
    }
}
