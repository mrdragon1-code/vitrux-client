/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.commands.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vitrux.client.commands.Command;
import dev.vitrux.client.systems.rewards.RewardCode;
import dev.vitrux.client.systems.rewards.Rewards;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Enters the reward code the Vitrux Discord bot sends for bringing people to the server. */
public class RewardCommand extends Command {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy").withZone(ZoneId.systemDefault());

    public RewardCommand() {
        super("reward", "Enters the reward code from the Vitrux Discord bot, or shows your reward.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            RewardCode.Payload payload = Rewards.get().payload();
            String problem = Rewards.get().problem();
            if (payload != null) info("Reward: %s, for %s, until %s.", payload.tier().title, payload.mcName(), DATE.format(Instant.ofEpochMilli(payload.expiresAt())));
            else if (problem != null) warning("Your reward code gives nothing now: %s", problem);
            else info("No reward yet. Invite friends to the Vitrux Discord, then use /reward there and type .reward with the code here.");
            return SINGLE_SUCCESS;
        });

        builder.then(literal("clear").executes(_ -> {
            Rewards.get().clear();
            info("Reward code removed.");
            return SINGLE_SUCCESS;
        }));

        builder.then(argument("code", StringArgumentType.greedyString()).executes(context -> {
            RewardCode.Result result = Rewards.get().redeem(context.getArgument("code", String.class));
            if (result.valid()) {
                RewardCode.Payload payload = result.payload();
                info("Thank you! %s reward active until %s.", payload.tier().title, DATE.format(Instant.ofEpochMilli(payload.expiresAt())));
            } else error("%s", result.problem());
            return SINGLE_SUCCESS;
        }));
    }
}
