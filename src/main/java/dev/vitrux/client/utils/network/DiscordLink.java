/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.network;

import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.exceptions.InvalidCredentialsException;
import dev.vitrux.client.VitruxClient;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Proves to the Vitrux Discord bot that this Minecraft account belongs to the player who asked for a link code, the same
 * way a server checks a joining player: the client tells Mojang's session server it joins the "server" named after the
 * code, and the bot asks Mojang whether that account did. The access token goes only to Mojang, as on any join.
 */
public final class DiscordLink {
    /** The bot's codes: 8 characters without the easily confused 0, 1, I and O. */
    private static final Pattern CODE = Pattern.compile("[A-HJ-NP-Z2-9]{8}");
    /** Keeps a link from ever looking like a real server's id. */
    private static final String PREFIX = "vitrux-link:";

    private DiscordLink() {
    }

    public static boolean isCode(String code) {
        return CODE.matcher(code).matches();
    }

    public static String normalize(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    /** The server id for a code, in the game's own format: SHA-1 as a signed hexadecimal number. */
    public static String serverId(String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1").digest((PREFIX + code).getBytes(StandardCharsets.UTF_8));
            return new BigInteger(digest).toString(16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 is part of every Java runtime", e);
        }
    }

    /** Runs the join off the game thread; {@code done} gets null on success or why it failed, on the game thread. */
    public static void prove(String code, Consumer<String> done) {
        String serverId = serverId(code);
        CompletableFuture.supplyAsync(() -> {
            try {
                mc.services().sessionService().joinServer(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), serverId);
                return null;
            } catch (AuthenticationUnavailableException e) {
                return "Mojang's session server cannot be reached. Try again in a minute.";
            } catch (InvalidCredentialsException e) {
                return "Your Minecraft login has run out. Restart the game or log in again in the launcher.";
            } catch (AuthenticationException e) {
                VitruxClient.LOG.warn("Discord link: Mojang refused the join", e);
                return "Mojang refused: " + e.getMessage();
            }
        }, VitruxExecutor::execute).whenComplete((problem, error) -> mc.execute(() -> {
            if (error != null) VitruxClient.LOG.error("Discord link failed", error);
            done.accept(error != null ? "Something went wrong, see the game log." : problem);
        }));
    }
}
