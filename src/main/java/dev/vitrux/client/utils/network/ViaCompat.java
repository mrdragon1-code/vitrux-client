/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.network;

import com.viaversion.viafabricplus.ViaFabricPlus;
import com.viaversion.viafabricplus.api.settings.impl.Orientation;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.game.GameJoinedEvent;
import dev.vitrux.client.events.game.GameLeftEvent;
import dev.vitrux.client.utils.PostInit;
import dev.vitrux.client.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Reads and switches which game version ViaFabricPlus speaks to servers.
 * Modules need no change on 1.21.11: every module was switched on there without errors or kicks other than the server's own fly check.
 * Vitrux runs without ViaFabricPlus too: its classes are only touched from {@link Via}, after the mod is known to be there.
 */
public final class ViaCompat {
    private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("viafabricplus");
    private static boolean warned;
    /** A version picked while on a server: ViaFabricPlus may put its own choice back when the connection closes, so it is applied after leaving. */
    private static volatile @Nullable String pending;
    /** This game's version, spoken without ViaFabricPlus. */
    public static final String NATIVE = SharedConstants.getCurrentVersion().name();
    /** The versions the switcher offers: only these were tried. */
    private static final String[] CHOICES = {NATIVE, "1.21.11"};

    private ViaCompat() {
    }

    @PostInit
    public static void init() {
        VitruxClient.EVENT_BUS.subscribe(ViaCompat.class);
        if (LOADED) {
            try {
                Via.listen();
            } catch (LinkageError | RuntimeException e) {
                VitruxClient.LOG.warn("Could not listen to ViaFabricPlus version changes", e);
            }
        }
    }

    @EventHandler
    private static void onGameLeft(GameLeftEvent event) {
        if (pending == null) return;
        // When ViaFabricPlus puts nothing back there is no change to wait for: apply once the connection is gone
        CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS).execute(() -> mc.execute(ViaCompat::applyPending));
    }

    /** Applies a version picked on a server once no server is joined or being joined; the title screen calls it too, in case leaving was missed. */
    public static void applyPending() {
        String version = pending;
        // Not while joining: ViaFabricPlus sets that server's version then, and the choice waits for the next leave
        if (version == null || mc.getConnection() != null || mc.gui.screen() instanceof ConnectScreen) return;
        pending = null;
        try {
            Via.setTargetVersion(version.equals(NATIVE) ? null : version);
        } catch (LinkageError | RuntimeException e) {
            VitruxClient.LOG.warn("Could not switch the ViaFabricPlus version", e);
        }
    }

    @EventHandler
    private static void onGameJoined(GameJoinedEvent event) {
        String translated = translatedVersion();
        // Only the versions the switcher offers were tried with the modules
        if (translated != null && java.util.Arrays.asList(CHOICES).contains(translated)) ChatUtils.info("This server speaks %s: ViaFabricPlus translates, and Vitrux modules work as usual.", translated);
    }

    public static boolean canSwitch() {
        return LOADED;
    }

    /** The version the switcher has picked for the next server you join; on a server, the one in use unless another was picked. */
    public static String chosenVersion() {
        if (!LOADED) return NATIVE;
        if (pending != null) return pending;
        try {
            return Via.chosenVersion();
        } catch (LinkageError | RuntimeException e) {
            return NATIVE;
        }
    }

    /** Moves the switcher to the next version and returns it. It applies when you next join a server. */
    public static String switchVersion() {
        if (!LOADED) return NATIVE;
        String current = chosenVersion();
        // A version set by hand in ViaFabricPlus is not among the choices: the switcher then moves to the first one after this game's
        int index = 0;
        for (int i = 0; i < CHOICES.length; i++) if (CHOICES[i].equals(current)) index = i;
        String next = CHOICES[(index + 1) % CHOICES.length];
        pending = next;
        if (mc.getConnection() == null) applyPending();
        return next;
    }

    /** Size of the ViaFabricPlus button in the multiplayer screen, and its distance from the screen edges, as in ViaFabricPlus 5.1.4 (its Orientation positioner). */
    public static final int VIA_BUTTON_WIDTH = 98, VIA_BUTTON_MARGIN = 5;

    /** The corner of the multiplayer screen where ViaFabricPlus puts its button, as LEFT_TOP, RIGHT_TOP, LEFT_BOTTOM or RIGHT_BOTTOM; null when it shows none. */
    public static @Nullable String multiplayerButtonCorner() {
        if (!LOADED) return null;
        try {
            return Via.multiplayerButtonCorner();
        } catch (LinkageError | RuntimeException e) {
            return null;
        }
    }

    /** A line for tooltips and chat: what the switcher does now. */
    public static String switcherHint() {
        if (!LOADED) return "Game version " + NATIVE + ". ViaFabricPlus is not loaded, so other versions are not available.";
        String hint = "Game version for servers: " + chosenVersion() + ". Click to switch between " + String.join(" and ", CHOICES) + ".";
        if (mc.getConnection() != null) hint += " It applies when you next join a server.";
        return hint;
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
        static void listen() {
            // ViaFabricPlus putting its own choice back after a server: the version picked meanwhile goes on top
            ViaFabricPlus.api().addChangeProtocolVersionListener((oldVersion, newVersion) -> {
                if (pending != null) mc.execute(ViaCompat::applyPending);
            });
        }

        static @Nullable String multiplayerButtonCorner() {
            Orientation orientation = ViaFabricPlus.api().settings().general().multiplayerScreenButtonOrientation().value();
            if (orientation == null) return null;
            return switch (orientation) {
                case LEFT_TOP -> "LEFT_TOP";
                case RIGHT_TOP -> "RIGHT_TOP";
                case LEFT_BOTTOM -> "LEFT_BOTTOM";
                case RIGHT_BOTTOM -> "RIGHT_BOTTOM";
                default -> null;
            };
        }

        static String chosenVersion() {
            ProtocolVersion target = ViaFabricPlus.api().targetVersion();
            if (target == null || target.getVersion() == SharedConstants.getProtocolVersion()) return NATIVE;
            return target.getName();
        }

        /** Null picks this game's own version. */
        static void setTargetVersion(@Nullable String version) {
            ProtocolVersion picked = version == null ? ProtocolVersion.getProtocol(SharedConstants.getProtocolVersion()) : ProtocolVersion.getClosest(version);
            if (picked != null) ViaFabricPlus.api().setTargetVersion(picked);
        }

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
