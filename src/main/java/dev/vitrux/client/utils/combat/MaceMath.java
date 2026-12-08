/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.combat;

/**
 * The mace's smash damage as the game computes it on the server ({@code MaceItem}, {@code CombatRules}), free of game
 * classes. Other modifiers (strength, sharpness, resistance) are left out: the values order maces and moments, they do
 * not predict the exact hit.
 */
public final class MaceMath {
    /** A smash needs more than this fall ({@code MaceItem.SMASH_ATTACK_FALL_THRESHOLD}). */
    public static final double SMASH_THRESHOLD = 1.5;
    /** Player base damage 1 plus the mace's 5. */
    public static final double BASE_DAMAGE = 6;
    private static final double DENSITY_PER_LEVEL = 0.5;
    private static final double BREACH_PER_LEVEL = 0.15;
    private static final double GRAVITY = 0.08;
    private static final double DRAG = 0.98;

    private MaceMath() {
    }

    /** {@code MaceItem.getAttackDamageBonus} without enchantments. */
    public static double smashBonus(double fall) {
        if (fall <= SMASH_THRESHOLD) return 0;
        if (fall <= 3) return 4 * fall;
        if (fall <= 8) return 12 + 2 * (fall - 3);
        return 22 + fall - 8;
    }

    /** Density adds this much per block fallen. */
    public static double densityBonus(int level, double fall) {
        return fall <= SMASH_THRESHOLD ? 0 : DENSITY_PER_LEVEL * level * fall;
    }

    /** {@code CombatRules.getDamageAfterAbsorb}, with Breach lowering how much of the armour counts. */
    public static double afterArmor(double damage, double armor, double toughness, int breach) {
        double realArmor = clamp(armor - damage / (2 + toughness / 4), armor * 0.2, 20);
        double fraction = clamp(realArmor / 25 - BREACH_PER_LEVEL * breach, 0, 1);
        return damage * (1 - fraction);
    }

    /** Damage of a full-strength smash with a mace of these enchantment levels, after the target's armour. */
    public static double expectedDamage(double fall, double armor, double toughness, int density, int breach) {
        return afterArmor(strikeDamage(fall, 1, density), armor, toughness, breach);
    }

    /**
     * {@code Player.attack} for a falling mace hit at this attack strength (0 to 1): only the base damage shrinks with a
     * cooldown not yet ready, the smash bonus stays whole, and a full-strength hit while falling is a critical (x1.5).
     */
    public static double strikeDamage(double fall, double strength, int density) {
        double damage = BASE_DAMAGE * (0.2 + strength * strength * 0.8) + smashBonus(fall) + densityBonus(density, fall);
        return strength > 0.9 ? damage * 1.5 : damage;
    }

    /**
     * Ticks until a falling body at {@code y} reaches {@code targetY}, starting with vertical speed {@code motionY}
     * (negative is down), with the game's gravity and drag; -1 if it does not get there within {@code maxTicks}.
     */
    public static int ticksToReach(double y, double motionY, double targetY, int maxTicks) {
        double position = y;
        double motion = motionY;
        for (int tick = 1; tick <= maxTicks; tick++) {
            position += motion;
            motion = (motion - GRAVITY) * DRAG;
            if (position <= targetY) return tick;
        }
        return -1;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
