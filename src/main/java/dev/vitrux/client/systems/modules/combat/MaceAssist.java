/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.combat;

import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.friends.Friends;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.rewards.RewardTier;
import dev.vitrux.client.systems.rewards.Rewards;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.combat.MaceMath;
import dev.vitrux.client.utils.player.FindItemResult;
import dev.vitrux.client.utils.player.InvUtils;
import dev.vitrux.client.utils.player.Rotations;
import dev.vitrux.client.utils.player.SwingMode;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public class MaceAssist extends Module {
    /** How far beyond reach the mace is already drawn, so that it is in hand when the target arrives. */
    private static final double DRAW_AHEAD = 4;
    /** Mace Pro settings are a thank-you for bringing people to the Vitrux Discord. */
    private static final RewardTier PRO = RewardTier.BOOSTER;
    private static final String PRO_NOTE = " Mace Pro: unlocked by the Booster reward of the Vitrux Discord.";

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgTiming = settings.createGroup("Timing");
    private final SettingGroup sgShield = settings.createGroup("Shield break");
    private final SettingGroup sgWindCharge = settings.createGroup("Wind charge");

    // General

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

    private final Setting<Mace> preferred = sgGeneral.add(new EnumSetting.Builder<Mace>()
        .name("mace")
        .description("Which mace to draw. Auto works out which of your maces hits hardest for this fall and this target's armour.")
        .defaultValue(Mace.Auto)
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Faces the target before hitting.")
        .defaultValue(true)
        .build()
    );

    // Timing

    private final Setting<Boolean> lateStrike = sgTiming.add(new BoolSetting.Builder()
        .name("strike-late")
        .description("Holds the hit while you keep falling within reach, so it lands with the longest fall, and with a ready cooldown for a critical." + PRO_NOTE)
        .defaultValue(true)
        .visible(MaceAssist::pro)
        .build()
    );

    // Shield break

    private final Setting<Boolean> shieldBreak = sgShield.add(new BoolSetting.Builder()
        .name("shield-break")
        .description("Against a raised shield, hits with an axe first to knock the shield down, then smashes with the mace in the same moment. That smash is not a critical: the axe used up the charge." + PRO_NOTE)
        .defaultValue(true)
        .visible(MaceAssist::pro)
        .build()
    );

    // Wind charge

    private final Setting<Boolean> windCharge = sgWindCharge.add(new BoolSetting.Builder()
        .name("wind-charge")
        .description("On the ground near a target, throws a wind charge at your feet to launch you up for a smash. Uses up wind charges; some servers flag it." + PRO_NOTE)
        .defaultValue(false)
        .visible(MaceAssist::pro)
        .build()
    );

    private final Setting<Double> windMinDistance = sgWindCharge.add(new DoubleSetting.Builder()
        .name("min-distance")
        .description("Closest the target may be, in blocks: nearer, it walks out from under you before you come down.")
        .defaultValue(1)
        .range(0, 10)
        .sliderRange(0, 10)
        .visible(() -> pro() && windCharge.get())
        .build()
    );

    private final Setting<Double> windMaxDistance = sgWindCharge.add(new DoubleSetting.Builder()
        .name("max-distance")
        .description("Farthest the target may be, in blocks.")
        .defaultValue(4)
        .range(1, 12)
        .sliderRange(1, 12)
        .visible(() -> pro() && windCharge.get())
        .build()
    );

    private final Setting<Integer> windDelay = sgWindCharge.add(new IntSetting.Builder()
        .name("delay")
        .description("Ticks between two launches.")
        .defaultValue(20)
        .range(10, 100)
        .sliderRange(10, 60)
        .visible(() -> pro() && windCharge.get())
        .build()
    );

    private boolean drawn, struck;
    private int windCooldown;
    private static boolean striking;

    public MaceAssist() {
        super(Categories.Combat, "mace-assist", "Draws your mace and strikes when you fall onto a target.");
    }

    private static boolean pro() {
        return Rewards.has(PRO);
    }

    @Override
    public void onDeactivate() {
        putBack();
        struck = false;
        windCooldown = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (windCooldown > 0) windCooldown--;

        if (mc.player.onGround()) {
            putBack();
            struck = false;
            if (pro() && windCharge.get() && windCooldown == 0) launch();
            return;
        }

        boolean falling = !mc.player.isFallFlying() && mc.player.fallDistance >= minFall.get();
        if (!falling || struck) {
            putBack();
            // One strike for each fall
            if (mc.player.fallDistance < 1) struck = false;
            return;
        }

        double reach = mc.player.entityInteractionRange();
        LivingEntity target = target(reach + DRAW_AHEAD, Double.NEGATIVE_INFINITY);
        if (target == null) {
            putBack();
            return;
        }

        int mace = bestMace(target, mc.player.fallDistance);
        if (mace < 0) {
            putBack();
            return;
        }

        // Drawn one tick and struck the next at the earliest: the server has to see the mace in hand first
        if (mc.player.getInventory().getSelectedSlot() != mace) {
            drawn |= InvUtils.swap(mace, true);
            return;
        }

        if (!mc.player.isWithinEntityInteractionRange(target, 0)) return;
        if (pro() && lateStrike.get() && worthWaiting(target)) return;

        struck = true;
        if (rotate.get()) face(target);
        strike(target, mace);
    }

    /**
     * Turns to the target at once. The hit cannot wait for the tick's movement packet, as a Rotations callback would:
     * by then you may have landed, and the fall that makes the smash is gone.
     */
    private void face(LivingEntity target) {
        float yaw = (float) Rotations.getYaw(target);
        float pitch = (float) Rotations.getPitch(target);
        mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(yaw, pitch, mc.player.onGround(), mc.player.horizontalCollision));
        // Held for this tick's movement packet too, so the look does not snap back between the two
        Rotations.rotate(yaw, pitch);
    }

    /**
     * True when the hit can wait a tick: next tick you are still falling, in the air and in reach. Waiting is always worth
     * it then: the smash bonus counts the whole fall at the moment of the hit, and the cooldown fills up meanwhile (a full
     * one makes the hit a critical).
     */
    private boolean worthWaiting(LivingEntity target) {
        Vec3 motion = mc.player.getDeltaMovement();
        // Rising or hovering: no more fall to gain
        if (motion.y >= 0) return false;
        // Next tick on the ground: this is the last chance
        if (!mc.level.noCollision(mc.player, mc.player.getBoundingBox().move(motion))) return false;

        Vec3 nextEyes = mc.player.getEyePosition().add(motion).subtract(target.getDeltaMovement());
        double reach = mc.player.entityInteractionRange();
        // A little short of full reach: the target moves in ways the guess above does not see
        return target.getBoundingBox().distanceToSqr(nextEyes) <= reach * reach * 0.81;
    }

    /** The hotbar slot of the mace that suits the hit best, or -1 without a mace. */
    int bestMace(LivingEntity target, double fallDistance) {
        Mace wanted = preferred.get();
        double armor = target.getArmorValue();
        double toughness = target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        int best = -1;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            if (!stack.is(Items.MACE)) continue;

            int density = Utils.getEnchantmentLevel(stack, Enchantments.DENSITY);
            int breach = Utils.getEnchantmentLevel(stack, Enchantments.BREACH);
            double score = switch (wanted) {
                case Auto -> MaceMath.expectedDamage(Math.max(fallDistance, MaceMath.SMASH_THRESHOLD + 0.1), armor, toughness, density, breach);
                // The wanted enchantment decides, the other one only between maces equal in it
                case Density -> density * 10 + breach;
                case Breach -> breach * 10 + density;
                case Any -> 0;
            };

            if (score > bestScore) {
                best = slot;
                bestScore = score;
            }
        }

        return best;
    }

    private void strike(LivingEntity target, int mace) {
        striking = true;
        try {
            if (pro() && shieldBreak.get() && target.isBlocking()) {
                FindItemResult axe = InvUtils.findInHotbar(stack -> stack.is(ItemTags.AXES));
                if (axe.isHotbar()) {
                    // The axe knocks the shield down and the smash bonus does not depend on the cooldown the axe resets
                    drawn |= InvUtils.swap(axe.slot(), true);
                    hit(target);
                    InvUtils.swap(mace, true);
                }
            }
            hit(target);
        } finally {
            striking = false;
        }
    }

    /** True while this module's own hits go out, so other modules leave the weapon in hand alone. */
    public static boolean isStriking() {
        return striking;
    }

    private void hit(LivingEntity target) {
        mc.gameMode.attack(mc.player, target);
        SwingMode.Both.attackSwing(InteractionHand.MAIN_HAND);
    }

    /** Throws a wind charge straight down when a target stands within the launch range. */
    private void launch() {
        FindItemResult charge = InvUtils.findInHotbar(Items.WIND_CHARGE);
        if (!charge.isHotbar() || mc.player.getCooldowns().isOnCooldown(mc.player.getInventory().getItem(charge.slot()))) return;
        if (findMace() < 0) return;

        // The two distances may be set in either order
        double near = Math.min(windMinDistance.get(), windMaxDistance.get());
        double far = Math.max(windMinDistance.get(), windMaxDistance.get());
        LivingEntity target = target(far, mc.player.getY() - 2);
        if (target == null) return;
        double horizontal = Math.hypot(target.getX() - mc.player.getX(), target.getZ() - mc.player.getZ());
        if (horizontal < near) return;

        windCooldown = windDelay.get();
        // Aimed straight down through Rotations, which tells the server the pitch and turns back after, so the server
        // does not keep the player looking at the ground. Client side too, so the throw aims down even when another
        // module's rotation goes first this tick
        Rotations.rotate(mc.player.getYRot(), 90, 0, true, () -> {
            FindItemResult held = InvUtils.findInHotbar(Items.WIND_CHARGE);
            if (!held.isHotbar()) return;
            boolean swapped = InvUtils.swap(held.slot(), true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            if (swapped) InvUtils.swapBack();
        });
    }

    private int findMace() {
        FindItemResult mace = InvUtils.findInHotbar(Items.MACE);
        return mace.isHotbar() ? mace.slot() : -1;
    }

    private void putBack() {
        if (!drawn) return;

        InvUtils.swapBack();
        drawn = false;
    }

    /**
     * The nearest wanted entity within the given distance of the eyes: below the player when {@code minY} is negative
     * infinity (falling), else at or above {@code minY} (launching from the ground).
     */
    private LivingEntity target(double distance, double minY) {
        LivingEntity best = null;
        double bestDistance = distance * distance;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == mc.player || !living.isAlive()) continue;
            if (!entities.get().contains(entity.getType())) continue;
            // Falling: only what is below. Launching: what stands about level with you
            if (minY == Double.NEGATIVE_INFINITY ? entity.getY() >= mc.player.getY() : entity.getY() < minY) continue;
            if (entity instanceof Player player && (player.isCreative() || player.isSpectator() || !Friends.get().shouldAttack(player))) continue;

            double squared = living.getBoundingBox().distanceToSqr(mc.player.getEyePosition());
            if (squared > bestDistance) continue;

            best = living;
            bestDistance = squared;
        }

        return best;
    }

    public enum Mace {
        Auto,
        Density,
        Breach,
        Any
    }
}
