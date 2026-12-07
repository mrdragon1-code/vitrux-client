/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.systems.modules.combat;

import dev.vexora.client.events.world.TickEvent;
import dev.vexora.client.settings.*;
import dev.vexora.client.systems.friends.Friends;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.utils.player.FindItemResult;
import dev.vexora.client.utils.player.InvUtils;
import dev.vexora.client.utils.player.Rotations;
import dev.vexora.client.utils.player.SwingMode;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.Set;

public class MaceAssist extends Module {
    /** How far beyond reach the mace is already drawn, so that it is in hand when the target arrives. */
    private static final double DRAW_AHEAD = 4;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Set<EntityType<?>>> entities = sgGeneral.add(new EntityTypeListSetting.Builder()
        .name("entities")
        .description("Entities to smash.")
        .onlyAttackable()
        .defaultValue(EntityTypes.PLAYER)
        .build()
    );

    private final Setting<Double> minFall = sgGeneral.add(new DoubleSetting.Builder()
        .name("min-fall")
        .description("Blocks you must have fallen before it acts.")
        .defaultValue(3)
        .range(1.5, 50)
        .sliderRange(1.5, 20)
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Faces the target before hitting.")
        .defaultValue(true)
        .build()
    );

    private boolean drawn, struck;

    public MaceAssist() {
        super(Categories.Combat, "mace-assist", "Draws your mace and strikes when you fall onto a target.");
    }

    @Override
    public void onDeactivate() {
        putBack();
        struck = false;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        boolean falling = !mc.player.onGround() && !mc.player.isFallFlying() && mc.player.fallDistance >= minFall.get();

        if (!falling || struck) {
            putBack();
            // One strike for each fall
            if (mc.player.onGround() || mc.player.fallDistance < 1) struck = false;
            return;
        }

        double reach = mc.player.entityInteractionRange();
        LivingEntity target = target(reach + DRAW_AHEAD);
        if (target == null) {
            putBack();
            return;
        }

        FindItemResult mace = InvUtils.findInHotbar(Items.MACE);
        if (!mace.isHotbar()) {
            putBack();
            return;
        }

        // Drawn one tick and struck the next at the earliest: the server has to see the mace in hand first
        if (mc.player.getInventory().getSelectedSlot() != mace.slot()) {
            drawn = InvUtils.swap(mace.slot(), true);
            return;
        }

        if (!mc.player.isWithinEntityInteractionRange(target, 0)) return;

        struck = true;
        if (rotate.get()) Rotations.rotate(Rotations.getYaw(target), Rotations.getPitch(target), () -> strike(target));
        else strike(target);
    }

    private void strike(LivingEntity target) {
        mc.gameMode.attack(mc.player, target);
        SwingMode.Both.attackSwing(InteractionHand.MAIN_HAND);
    }

    private void putBack() {
        if (!drawn) return;

        InvUtils.swapBack();
        drawn = false;
    }

    /** The nearest wanted entity below, within the given distance of the eyes. */
    private LivingEntity target(double distance) {
        LivingEntity best = null;
        double bestDistance = distance * distance;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive()) continue;
            if (!entities.get().contains(entity.getType()) || entity.getY() >= mc.player.getY()) continue;
            if (entity instanceof Player player && (player.isCreative() || player.isSpectator() || !Friends.get().shouldAttack(player))) continue;

            double squared = living.getBoundingBox().distanceToSqr(mc.player.getEyePosition());
            if (squared > bestDistance) continue;

            best = living;
            bestDistance = squared;
        }

        return best;
    }
}
