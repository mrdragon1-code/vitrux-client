/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.network;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import dev.vitrux.client.VitruxClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import org.jspecify.annotations.Nullable;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Reads which game version ViaFabricPlus speaks to the current server.
 * Vitrux runs without ViaFabricPlus too: its classes are only touched from {@link Via}, after the mod is known to be there.
 */
public final class ViaCompat {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("viafabricplus");
    private static boolean warned;

    private ViaCompat() {
    }

    /** The server's version when ViaFabricPlus translates to one other than this game's, otherwise null. */
    public static @Nullable String translatedVersion() {
        if (!LOADED || mc.getConnection() == null) return null;
        try {
            return Via.translatedVersion(mc.getConnection().getConnection());
        } catch (LinkageError | RuntimeException e) {
            if (!warned) VitruxClient.LOG.warn("Could not read the version ViaFabricPlus speaks to the server", e);
            warned = true;
            return null;
        }
    }

    /** For the ore test: makes ViaFabricPlus speak the given version (like "1.21.11") to this server. Returns the version picked, or why not. */
    public static String setServerVersionForTest(ServerData server, String version) {
        if (!LOADED) return "ViaFabricPlus is not loaded";
        return Via.setServerVersion(server, version);
    }

    private static final class Via {
        static String setServerVersion(ServerData server, String version) {
            ProtocolVersion picked = ProtocolVersion.getClosest(version);
            if (picked == null) return "unknown version " + version;
            ViaFabricPlus.api().protocolTranslation().setServerVersion(server, picked);
            return picked.getName();
        }

        static @Nullable String translatedVersion(Connection connection) {
            ProtocolVersion target = ViaFabricPlus.api().protocolTranslation().targetVersion(connection);
            if (target == null || target.getVersion() == SharedConstants.getProtocolVersion()) return null;
            return target.getName();
        }
    }
}
