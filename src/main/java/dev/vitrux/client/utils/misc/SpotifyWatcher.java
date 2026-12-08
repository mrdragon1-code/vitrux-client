/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.misc;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.ptr.IntByReference;
import dev.vitrux.client.utils.network.VitruxExecutor;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What Spotify is playing, taken from the title of its window on this computer: "artist - song" while it plays and the
 * name of the program otherwise. Nothing is sent anywhere and no account is involved. Windows only.
 */
public final class SpotifyWatcher {
    /** The artist and song, or both empty when Spotify is open but not playing. */
    public record Track(String artist, String song) {
        public boolean playing() {
            return !song.isEmpty();
        }
    }

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    private static final long INTERVAL = 1000;

    private static final AtomicBoolean reading = new AtomicBoolean();
    private static volatile Track track;
    private static long lastRead;

    private SpotifyWatcher() {
    }

    /** The last known track, or null when Spotify is not open. Asks for a new reading when the last one is old. */
    public static Track get() {
        long now = System.currentTimeMillis();

        if (WINDOWS && now - lastRead >= INTERVAL && reading.compareAndSet(false, true)) {
            lastRead = now;
            VitruxExecutor.execute(() -> {
                try {
                    track = read();
                } finally {
                    reading.set(false);
                }
            });
        }

        return track;
    }

    static Track parse(String title) {
        int separator = title.indexOf(" - ");
        if (separator < 0) return new Track("", "");

        return new Track(title.substring(0, separator), title.substring(separator + 3));
    }

    private static Track read() {
        User32 user32 = User32.INSTANCE;
        Track[] found = new Track[1];

        user32.EnumWindows((window, data) -> {
            char[] className = new char[64];
            user32.GetClassName(window, className, className.length);
            if (!Native.toString(className).startsWith("Chrome_WidgetWin")) return true;

            char[] title = new char[512];
            user32.GetWindowText(window, title, title.length);
            String text = Native.toString(title);
            if (text.isEmpty()) return true;

            IntByReference pid = new IntByReference();
            user32.GetWindowThreadProcessId(window, pid);
            if (!isSpotify(pid.getValue())) return true;

            found[0] = parse(text);
            // A window with a song ends the search; one without may not be the main window
            return !found[0].playing();
        }, null);

        return found[0];
    }

    private static boolean isSpotify(int pid) {
        return ProcessHandle.of(pid)
            .flatMap(process -> process.info().command())
            .map(command -> command.toLowerCase(Locale.ROOT).endsWith("spotify.exe"))
            .orElse(false);
    }
}
