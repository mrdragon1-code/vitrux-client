/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.rewards;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vitrux.client.utils.network.DiscordLink;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

/**
 * Headless check that the client reads what the Discord bot makes: reward codes signed by the bot's test key and the
 * link server ids, from {@code tools/discord-bot/test/fixtures/reward-vector.json} ({@code npm run vector}).
 */
public final class RewardCodeHarness {
    private static boolean failed;

    private RewardCodeHarness() {
    }

    public static void main(String[] args) throws IOException {
        JsonObject vector = JsonParser.parseString(Files.readString(Path.of(args[0]))).getAsJsonObject();
        byte[] key = Base64.getDecoder().decode(vector.get("publicKey").getAsString());
        UUID account = UUID.fromString(vector.getAsJsonObject("account").get("mcUuid").getAsString());
        UUID other = UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6");
        long now = 1_798_000_000_000L;

        RewardCode.Result valid = RewardCode.verify(code(vector, "valid"), key, account, now);
        check("bot code verifies", valid.valid());
        check("bot code carries its tier", valid.valid() && valid.payload().tier() == RewardTier.byName(vector.getAsJsonObject("valid").get("tier").getAsString()));
        check("code with spaces around verifies", RewardCode.verify("  " + code(vector, "valid") + "\n", key, account, now).valid());
        check("code for another account fails", !RewardCode.verify(code(vector, "valid"), key, other, now).valid());
        check("expired code fails", !RewardCode.verify(code(vector, "expired"), key, account, now).valid());
        check("changed code fails", !RewardCode.verify(code(vector, "tampered"), key, account, now).valid());
        check("garbage fails", !RewardCode.verify("not.a.code", key, account, now).valid());
        check("empty fails", !RewardCode.verify("", key, account, now).valid());
        check("real key rejects the test code", !RewardCode.verify(code(vector, "valid"), Base64.getDecoder().decode(RewardKeys.PUBLIC_KEY), account, now).valid());

        check("tiers rank", RewardTier.CHAMPION.atLeast(RewardTier.BOOSTER) && !RewardTier.SUPPORTER.atLeast(RewardTier.BOOSTER));

        for (Map.Entry<String, com.google.gson.JsonElement> entry : vector.getAsJsonObject("serverIds").entrySet()) {
            String code = entry.getKey();
            check("link code " + code + " is valid", DiscordLink.isCode(code));
            check("server id of " + code + " matches the bot", DiscordLink.serverId(code).equals(entry.getValue().getAsString()));
        }
        check("lowercase code is normalized", DiscordLink.isCode(DiscordLink.normalize(" abcdefgh ")));
        check("ambiguous letters are refused", !DiscordLink.isCode("ABCDEFG0") && !DiscordLink.isCode("ABCDEFGI"));

        System.out.println(failed ? "RewardCode: FAILED" : "RewardCode: all checks passed");
        System.exit(failed ? 1 : 0);
    }

    private static String code(JsonObject vector, String name) {
        return vector.getAsJsonObject(name).get("code").getAsString();
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok    " : "  FAIL  ") + what);
        if (!ok) failed = true;
    }
}
