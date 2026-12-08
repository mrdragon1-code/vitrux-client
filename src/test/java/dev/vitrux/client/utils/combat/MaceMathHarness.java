/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.combat;

/** Headless check of {@link MaceMath} against values worked out by hand from the game's own formulas. */
public final class MaceMathHarness {
    private static boolean failed;

    private MaceMathHarness() {
    }

    public static void main(String[] args) {
        near("no smash at 1.5 blocks", MaceMath.smashBonus(1.5), 0);
        near("smash at 3 blocks", MaceMath.smashBonus(3), 12);
        near("smash at 8 blocks", MaceMath.smashBonus(8), 22);
        near("smash at 10 blocks", MaceMath.smashBonus(10), 24);
        near("density 3 at 10 blocks", MaceMath.densityBonus(3, 10), 15);
        near("no density without a smash", MaceMath.densityBonus(5, 1), 0);

        near("20 damage on 20 armour, 8 toughness", MaceMath.afterArmor(20, 20, 8, 0), 8);
        near("breach 4 ignores that armour", MaceMath.afterArmor(20, 20, 8, 4), 20);
        near("armour floor is a fifth", MaceMath.afterArmor(100, 10, 0, 0), 100 * (1 - 2.0 / 25));

        near("full-strength 10 block hit is a critical", MaceMath.strikeDamage(10, 1, 0), (6 + 24) * 1.5);
        near("half charged hit keeps the smash, no critical", MaceMath.strikeDamage(10, 0.5, 0), 6 * 0.4 + 24);
        near("expected damage chains strike and armour", MaceMath.expectedDamage(10, 0, 0, 0, 0), 45);
        check("density beats breach on a bare target", MaceMath.expectedDamage(10, 0, 0, 5, 0) > MaceMath.expectedDamage(10, 0, 0, 0, 4));
        check("breach beats density on netherite", MaceMath.expectedDamage(4, 20, 12, 0, 4) > MaceMath.expectedDamage(4, 20, 12, 1, 0));

        check("already below the target takes one tick", MaceMath.ticksToReach(10, 0, 11, 20) == 1);
        int ticks = MaceMath.ticksToReach(10, 0, 0, 100);
        check("falling 10 blocks takes 10 to 20 ticks (" + ticks + ")", ticks >= 10 && ticks <= 20);
        check("too few ticks gives -1", MaceMath.ticksToReach(10, 0, 0, 3) == -1);

        System.out.println(failed ? "MaceMath: FAILED" : "MaceMath: all checks passed");
        System.exit(failed ? 1 : 0);
    }

    private static void near(String what, double actual, double expected) {
        check(what + " = " + expected + " (got " + actual + ")", Math.abs(actual - expected) < 1e-9);
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
        if (!ok) failed = true;
    }
}
