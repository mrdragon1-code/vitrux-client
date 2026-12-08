/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.rewards;

import org.jetbrains.annotations.Nullable;

/** Thanks for bringing people to the Vitrux Discord, earned with the bot's invite count. Each tier includes the ones below. */
public enum RewardTier {
    NONE("None", 0),
    /** Combat presets, extra themes and HUD elements. */
    SUPPORTER("Supporter", 3),
    /** Also the Mace Pro settings. */
    BOOSTER("Booster", 10),
    CHAMPION("Champion", 25);

    public final String title;
    /** Invites the bot asks for by default; the bot's own config decides. */
    public final int defaultInvites;

    RewardTier(String title, int defaultInvites) {
        this.title = title;
        this.defaultInvites = defaultInvites;
    }

    public boolean atLeast(RewardTier other) {
        return ordinal() >= other.ordinal();
    }

    public static @Nullable RewardTier byName(String name) {
        for (RewardTier tier : values()) {
            if (tier.name().equalsIgnoreCase(name)) return tier;
        }
        return null;
    }
}
