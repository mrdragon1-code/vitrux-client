/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils.misc;

import org.slf4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

/**
 * The client was called Vexora. On the first start under the new name its folder is copied, and the old name is replaced
 * where the client itself wrote it: theme names, HUD elements and settings. The old folder is left as it was.
 */
public final class OldSettings {
    private static final String OLD_FOLDER = "vexora-client";
    /** Files and folders whose content the client names things in. Lists of friends, accounts and the like are not touched. */
    private static final List<String> RENAMED = List.of("config.nbt", "hud.nbt", "modules.nbt", "profiles.nbt", "gui", "profiles");

    private OldSettings() {
    }

    public static File folder(Path gameDir, String name, Logger log) {
        Path folder = gameDir.resolve(name);
        Path old = gameDir.resolve(OLD_FOLDER);

        if (!Files.exists(folder) && Files.isDirectory(old)) {
            try {
                // Copied aside first, so that a copy cut short is not taken for the settings
                Path partial = gameDir.resolve(name + ".partial");
                copy(old, partial);
                Files.move(partial, folder, StandardCopyOption.ATOMIC_MOVE);
                log.info("Settings of Vexora copied to {}", folder);
            } catch (IOException | UncheckedIOException e) {
                // Played from the old folder this time: an empty new one would end the copy from being tried again
                log.error("The settings of Vexora could not be copied from {}", old, e);
                return old.toFile();
            }
        }

        return folder.toFile();
    }

    private static void copy(Path from, Path to) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(from)) {
            files = walk.filter(Files::isRegularFile).toList();
        }

        for (Path file : files) {
            Path relative = from.relativize(file);
            boolean named = RENAMED.contains(relative.getName(0).toString());
            Path target = to.resolve(named ? rename(relative.toString()) : relative.toString());
            Files.createDirectories(target.getParent());

            if (!named) Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
            else {
                // Both names are six letters long, so the lengths stored in the files stay right
                String bytes = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                Files.write(target, rename(bytes).getBytes(StandardCharsets.ISO_8859_1));
            }
        }
    }

    private static String rename(String text) {
        return text.replace("vexora", "vitrux").replace("Vexora", "Vitrux");
    }
}
