/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.combat;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.entity.player.AttackEntityEvent;
import dev.vitrux.client.events.game.GameLeftEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.utils.PostInit;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;

import static dev.vitrux.client.VitruxClient.mc;

/** What the player did in fights since joining the world, for the combat stats HUD. Only counts, kept in memory. */
public final class CombatStats {
    /** A target that dies this soon after our last hit on it counts as our kill. */
    private static final int KILL_WINDOW_TICKS = 60;

    private static int hits, crits, smashes, kills, streak, bestStreak;
    private static double bestFall;
    /** Living targets we hit, by entity id, with the tick of the last hit. */
    private static final Map<Integer, Integer> recent = new HashMap<>();
    private static int ticks;

    private CombatStats() {
    }

    @PostInit
    public static void init() {
        VitruxClient.EVENT_BUS.subscribe(CombatStats.class);
    }

    // Last, so that AutoWeapon has already drawn the weapon that hits
    @EventHandler(priority = EventPriority.LOWEST)
    private static void onAttack(AttackEntityEvent event) {
        if (mc.player == null || !(event.entity instanceof LivingEntity target) || !target.isAlive()) return;
        hits++;
        double fall = mc.player.fallDistance;
        // Player.canCriticalAttack, with a charged hit
        if (fall > 0 && !mc.player.onGround() && !mc.player.onClimbable() && !mc.player.isInWater() && !mc.player.isPassenger()
            && !mc.player.isSprinting() && mc.player.getAttackStrengthScale(0.5f) > 0.9f) crits++;
        if (fall > MaceMath.SMASH_THRESHOLD && mc.player.getMainHandItem().getItem() == net.minecraft.world.item.Items.MACE) {
            smashes++;
            bestFall = Math.max(bestFall, fall);
        }
        recent.put(target.getId(), ticks);
    }

    @EventHandler
    private static void onTick(TickEvent.Post event) {
        ticks++;
        if (mc.level == null || mc.player == null) return;
        if (!mc.player.isAlive()) {
            streak = 0;
            recent.clear();
            return;
        }
        recent.entrySet().removeIf(entry -> {
            if (ticks - entry.getValue() > KILL_WINDOW_TICKS) return true;
            if (mc.level.getEntity(entry.getKey()) instanceof LivingEntity target && !target.isDeadOrDying()) return false;
            // Gone or dying within the window: only count it when it died, not when it walked out of view
            if (mc.level.getEntity(entry.getKey()) instanceof LivingEntity) {
                kills++;
                streak++;
                bestStreak = Math.max(bestStreak, streak);
            }
            return true;
        });
    }

    @EventHandler
    private static void onGameLeft(GameLeftEvent event) {
        reset();
    }

    public static void reset() {
        hits = crits = smashes = kills = streak = bestStreak = 0;
        bestFall = 0;
        recent.clear();
    }

    public static int hits() { return hits; }
    public static int crits() { return crits; }
    public static int smashes() { return smashes; }
    public static int kills() { return kills; }
    public static int streak() { return streak; }
    public static int bestStreak() { return bestStreak; }
    public static double bestFall() { return bestFall; }
}
