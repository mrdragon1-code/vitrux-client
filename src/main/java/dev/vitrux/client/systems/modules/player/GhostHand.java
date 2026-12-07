/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.modules.player;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import dev.vitrux.client.events.entity.player.DoItemUseEvent;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class GhostHand extends Module {
    private final Set<BlockPos> posList = new ObjectOpenHashSet<>();

    public GhostHand() {
        super(Categories.Player, "ghost-hand", "Opens containers through walls.");
    }

    @EventHandler
    private void onTick(DoItemUseEvent event) {
        if (!mc.options.keyUse.isDown() || mc.player.isShiftKeyDown()) return;

        if (mc.level.getBlockState(BlockPos.containing(mc.player.pick(mc.player.blockInteractionRange(), mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), false).getLocation())).hasBlockEntity())
            return;

        Vec3 direction = new Vec3(0, 0, 0.1)
            .xRot(-(float) Math.toRadians(mc.player.getXRot()))
            .yRot(-(float) Math.toRadians(mc.player.getYRot()));

        posList.clear();

        for (int i = 1; i < mc.player.blockInteractionRange() * 10; i++) {
            BlockPos pos = BlockPos.containing(mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(true)).add(direction.scale(i)));

            if (!posList.add(pos)) continue;

            if (mc.level.getBlockState(pos).hasBlockEntity()) {
                for (InteractionHand hand : InteractionHand.values()) {
                    InteractionResult result = BlockUtils.interact(new BlockHitResult(new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), Direction.UP, pos, true), hand, true);

                    if (result instanceof InteractionResult.Success || result instanceof InteractionResult.Fail) {
                        event.cancel();
                        return;
                    }
                }
            }
        }
    }
}
