/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.rewards;

import java.util.Base64;

/** The Vitrux Discord bot's public key (made by {@code npm run keygen} in tools/discord-bot). Public on purpose. */
public final class RewardKeys {
    /** Ed25519, X.509 (SPKI) encoding, base64. */
    public static final String PUBLIC_KEY = "MCowBQYDK2VwAyEAoVpcu56OP2brqt+8+7dTfqOYiSg+tN+Su7zi1QIlVR4=";

    private RewardKeys() {
    }

    public static byte[] publicKey() {
        return Base64.getDecoder().decode(PUBLIC_KEY);
    }
}
