/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.rewards;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.gui.VitruxStyle;
import dev.vitrux.client.systems.System;
import dev.vitrux.client.systems.Systems;
import dev.vitrux.client.utils.PostInit;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * The reward code the player entered. The tier is worked out again on every use, so another account or an expired code
 * gives nothing. The client is open source, so this is a thank-you rather than a lock: anyone can build it without.
 */
public class Rewards extends System<Rewards> {
    private String code = "";

    public Rewards() {
        super("rewards");
    }

    /** The tier the GUI was last styled for. */
    private static RewardTier styledFor;
    private static int ticks;

    @PostInit
    public static void watchTier() {
        VitruxClient.EVENT_BUS.subscribe(Rewards.class);
    }

    /** A code can run out, and another account can log in: a reward style then has to go, or may come back. */
    @EventHandler
    private static void onTick(TickEvent.Post event) {
        if (++ticks % 40 != 0) return;
        RewardTier tier = get().tier();
        if (styledFor != null && styledFor != tier) restyle();
        styledFor = tier;
    }

    public static Rewards get() {
        return Systems.get(Rewards.class);
    }

    /** The tier of the code for the account playing now; NONE without a valid one. */
    public RewardTier tier() {
        RewardCode.Payload payload = payload();
        return payload == null ? RewardTier.NONE : payload.tier();
    }

    /** True for any reward at or above this tier. */
    public static boolean has(RewardTier tier) {
        Rewards rewards = Systems.get(Rewards.class);
        return tier == RewardTier.NONE || rewards != null && rewards.tier().atLeast(tier);
    }

    public @Nullable RewardCode.Payload payload() {
        if (code.isEmpty()) return null;
        RewardCode.Result result = check(code);
        return result.valid() ? result.payload() : null;
    }

    /** Why the stored code gives nothing now, or null. */
    public @Nullable String problem() {
        return code.isEmpty() ? null : check(code).problem();
    }

    /** Stores the code if it is valid for this account. */
    public RewardCode.Result redeem(String newCode) {
        RewardCode.Result result = check(newCode);
        if (result.valid()) {
            code = newCode.trim();
            save();
            restyle();
        }
        return result;
    }

    public void clear() {
        code = "";
        save();
        restyle();
    }

    /** A reward style comes or goes with the code. */
    private static void restyle() {
        GuiThemes.applyStyle(VitruxStyle.current());
    }

    /** The last check, reused while code and account stay the same: settings ask for the tier every frame. */
    private @Nullable String checkedCode;
    private @Nullable UUID checkedAccount;
    private RewardCode.@Nullable Result checked;

    private RewardCode.Result check(String code) {
        UUID account = mc.getUser().getProfileId();
        long now = java.lang.System.currentTimeMillis();
        RewardCode.Result last = checked;
        boolean expired = last != null && last.valid() && now >= last.payload().expiresAt();
        if (last == null || expired || !code.equals(checkedCode) || !account.equals(checkedAccount)) {
            last = RewardCode.verify(code, RewardKeys.publicKey(), account, now);
            checked = last;
            checkedCode = code;
            checkedAccount = account;
        }
        return last;
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("code", code);
        return tag;
    }

    @Override
    public Rewards fromTag(CompoundTag tag) {
        code = tag.getStringOr("code", "");
        return this;
    }
}
