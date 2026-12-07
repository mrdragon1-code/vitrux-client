/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.profiles;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.game.GameJoinedEvent;
import dev.vitrux.client.systems.System;
import dev.vitrux.client.systems.Systems;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.misc.NbtUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.nbt.CompoundTag;
import org.jspecify.annotations.NonNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static dev.vitrux.client.VitruxClient.mc;

public class Profiles extends System<Profiles> implements Iterable<Profile> {
    public static final File FOLDER = new File(VitruxClient.FOLDER, "profiles");

    private List<Profile> profiles = new ArrayList<>();

    public Profiles() {
        super("profiles");
    }

    public static Profiles get() {
        return Systems.get(Profiles.class);
    }

    public void add(Profile profile) {
        if (!profiles.contains(profile)) profiles.add(profile);
        profile.save();
        save();
    }

    public void remove(Profile profile) {
        if (profiles.remove(profile)) profile.delete();
        save();
    }

    public Profile get(String name) {
        for (Profile profile : this) {
            if (profile.name.get().equalsIgnoreCase(name)) {
                return profile;
            }
        }

        return null;
    }

    public List<Profile> getAll() {
        return profiles;
    }

    @Override
    public File getFile() {
        return new File(FOLDER, "profiles.nbt");
    }

    @EventHandler
    private void onGameJoined(GameJoinedEvent event) {
        for (Profile profile : this) {
            List<String> worlds = profile.loadOnJoin.get();
            // Builds up to 1.0.1 called every singleplayer world "minecraft": such an entry still means any of them
            if (worlds.contains(Utils.getWorldName()) || (mc.isLocalServer() && worlds.contains("minecraft"))) {
                profile.load();
            }
        }
    }

    public boolean isEmpty() {
        return profiles.isEmpty();
    }

    @Override
    public @NonNull Iterator<Profile> iterator() {
        return profiles.iterator();
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.put("profiles", NbtUtils.listToTag(profiles));
        return tag;
    }

    @Override
    public Profiles fromTag(CompoundTag tag) {
        profiles = NbtUtils.listFromTag(tag.getListOrEmpty("profiles"), Profile::new);

        try (var files = Files.list(FOLDER.toPath())) {
            for (var path : files.toList()) {
                if (Files.isDirectory(path) && get(path.getFileName().toString()) == null) {
                    Profile p = new Profile();
                    p.name.set(path.getFileName().toString());

                    boolean add = false;
                    try (var profileFiles = Files.list(path)) {
                        for (var profilePath : profileFiles.toList()) {
                            String filename = profilePath.getFileName().toString();
                            if (filename.equals("hud.nbt")) p.hud.set(add = true);
                            else if (filename.equals("macros.nbt")) p.macros.set(add = true);
                            else if (filename.equals("modules.nbt")) p.modules.set(add = true);
                            else if (filename.endsWith(".nbt")) p.waypoints.set(add = true);
                        }
                    }

                    if (add) add(p);
                }
            }
        } catch (IOException e) {
            VitruxClient.LOG.error("Failed to scan profile files.", e);
        }

        return this;
    }
}
