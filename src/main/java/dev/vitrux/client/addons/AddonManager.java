/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.addons;

import dev.vitrux.client.VitruxClient;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;

import java.util.ArrayList;
import java.util.List;

public class AddonManager {
    public static final List<VitruxAddon> ADDONS = new ArrayList<>();

    public static void init() {
        // Vitrux pseudo addon
        {
            VitruxClient.ADDON = new VitruxAddon() {
                @Override
                public void onInitialize() {}

                @Override
                public String getPackage() {
                    return "dev.vitrux.client";
                }

                @Override
                public String getCommit() {
                    String commit = VitruxClient.MOD_META.getCustomValue(VitruxClient.MOD_ID + ":commit").getAsString();
                    return commit.isEmpty() ? null : commit;
                }
            };

            ModMetadata metadata = FabricLoader.getInstance().getModContainer(VitruxClient.MOD_ID).get().getMetadata();

            VitruxClient.ADDON.name = metadata.getName();
            VitruxClient.ADDON.authors = new String[metadata.getAuthors().size()];
            if (metadata.containsCustomValue(VitruxClient.MOD_ID + ":color")) {
                VitruxClient.ADDON.color.parse(metadata.getCustomValue(VitruxClient.MOD_ID + ":color").getAsString());
            }

            int i = 0;
            for (Person author : metadata.getAuthors()) {
                VitruxClient.ADDON.authors[i++] = author.getName();
            }

            ADDONS.add(VitruxClient.ADDON);
        }

        // Addons
        for (EntrypointContainer<VitruxAddon> entrypoint : FabricLoader.getInstance().getEntrypointContainers("vitrux", VitruxAddon.class)) {
            ModMetadata metadata = entrypoint.getProvider().getMetadata();
            VitruxAddon addon;
            try {
                addon = entrypoint.getEntrypoint();
            } catch (Throwable throwable) {
                throw new RuntimeException("Exception during addon init \"%s\".".formatted(metadata.getName()), throwable);
            }

            addon.name = metadata.getName();

            if (metadata.getAuthors().isEmpty()) throw new RuntimeException("Addon \"%s\" requires at least 1 author to be defined in it's fabric.mod.json. See https://fabricmc.net/wiki/documentation:fabric_mod_json_spec".formatted(addon.name));
            addon.authors = new String[metadata.getAuthors().size()];

            if (metadata.containsCustomValue(VitruxClient.MOD_ID + ":color")) {
                addon.color.parse(metadata.getCustomValue(VitruxClient.MOD_ID + ":color").getAsString());
            }

            int i = 0;
            for (Person author : metadata.getAuthors()) {
                addon.authors[i++] = author.getName();
            }

            ADDONS.add(addon);
        }
    }
}
