/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.rewards;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;

/**
 * A reward code from the Vitrux Discord bot: {@code base64url(payload JSON) + "." + base64url(Ed25519 signature of the
 * first part)}. Only the bot holds the private key, so a code cannot be made up or changed; it is checked here without
 * any network. Free of game classes.
 */
public final class RewardCode {
    public static final int VERSION = 1;
    private static final int MAX_LENGTH = 1024;

    private RewardCode() {
    }

    public record Payload(UUID mcUuid, String mcName, RewardTier tier, long issuedAt, long expiresAt) {
    }

    /** Exactly one of the two is set. */
    public record Result(Payload payload, String problem) {
        static Result ok(Payload payload) {
            return new Result(payload, null);
        }

        static Result fail(String problem) {
            return new Result(null, problem);
        }

        public boolean valid() {
            return payload != null;
        }
    }

    /**
     * @param publicKey X.509 (SPKI) encoding of the bot's Ed25519 public key
     * @param account   the logged-in account, which the code must be made for
     */
    public static Result verify(String code, byte[] publicKey, UUID account, long nowMillis) {
        String trimmed = code.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_LENGTH) return Result.fail("That is not a reward code.");

        int dot = trimmed.indexOf('.');
        if (dot <= 0 || dot != trimmed.lastIndexOf('.')) return Result.fail("That is not a reward code.");
        String payloadPart = trimmed.substring(0, dot);
        String signaturePart = trimmed.substring(dot + 1);

        try {
            Signature verifier = Signature.getInstance("Ed25519");
            PublicKey key = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(publicKey));
            verifier.initVerify(key);
            verifier.update(payloadPart.getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(Base64.getUrlDecoder().decode(signaturePart))) return Result.fail("This code was not made by the Vitrux bot, or was changed.");
        } catch (IllegalArgumentException e) {
            return Result.fail("That is not a reward code.");
        } catch (GeneralSecurityException e) {
            return Result.fail("This code was not made by the Vitrux bot, or was changed.");
        }

        Payload payload;
        try {
            JsonObject json = JsonParser.parseString(new String(Base64.getUrlDecoder().decode(payloadPart), StandardCharsets.UTF_8)).getAsJsonObject();
            if (json.get("v").getAsInt() != VERSION) return Result.fail("This code is for another version of Vitrux. Update the client.");

            RewardTier tier = RewardTier.byName(json.get("tier").getAsString());
            if (tier == null) return Result.fail("This code is for another version of Vitrux. Update the client.");

            payload = new Payload(UUID.fromString(json.get("mcUuid").getAsString()), json.get("mcName").getAsString(), tier,
                json.get("issuedAt").getAsLong(), json.get("expiresAt").getAsLong());
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException | NullPointerException | UnsupportedOperationException e) {
            return Result.fail("The code is damaged.");
        }

        if (!payload.mcUuid().equals(account)) return Result.fail("This code is for the account " + payload.mcName() + ", not the one you are playing on.");
        if (nowMillis >= payload.expiresAt()) return Result.fail("This code has expired. Use /reward in Discord for a new one.");
        return Result.ok(payload);
    }
}
