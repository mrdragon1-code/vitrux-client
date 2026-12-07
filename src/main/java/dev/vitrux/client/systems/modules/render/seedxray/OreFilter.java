/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Quick choices for Seed XRay: ready-made sets of materials that switch the individual boxes on and the rest off. */
public enum OreFilter {
    CUSTOM("Custom"),
    ALL("All", OreCategory.values()),
    RARE("Rare", OreCategory.DIAMOND, OreCategory.EMERALD, OreCategory.ANCIENT_DEBRIS),
    VALUABLE("Valuable", OreCategory.DIAMOND, OreCategory.EMERALD, OreCategory.GOLD, OreCategory.LAPIS, OreCategory.REDSTONE, OreCategory.ANCIENT_DEBRIS, OreCategory.NETHER_GOLD),
    METALS("Metals", OreCategory.IRON, OreCategory.COPPER, OreCategory.GOLD, OreCategory.NETHER_GOLD),
    NETHER("Nether", OreCategory.ANCIENT_DEBRIS, OreCategory.NETHER_GOLD, OreCategory.NETHER_QUARTZ),
    DEBRIS("Ancient debris", OreCategory.ANCIENT_DEBRIS),
    GOLD("Gold", OreCategory.GOLD, OreCategory.NETHER_GOLD),
    DIAMOND("Diamond", OreCategory.DIAMOND);

    public final String title;
    private final Set<OreCategory> materials;

    OreFilter(String title, OreCategory... materials) {
        this.title = title;
        this.materials = materials.length == 0 ? EnumSet.noneOf(OreCategory.class) : EnumSet.of(materials[0], materials);
    }

    @Override
    public String toString() {
        return title;
    }

    /** Whether the set contains a material. {@link #CUSTOM} contains none: it only names boxes that match no set. */
    public boolean allows(OreCategory category) {
        return materials.contains(category);
    }

    /** Finds a filter by its name or a common alternative (English or Italian); {@code null} if the text is not a filter name. */
    public static @Nullable OreFilter parse(String text) {
        String key = text.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s_]+", "-");

        return switch (key) {
            case "custom", "personalizzato", "manuale" -> CUSTOM;
            case "all", "tutti", "tutto" -> ALL;
            case "rare", "rari", "rare-only" -> RARE;
            case "valuable", "preziosi", "valore" -> VALUABLE;
            case "metals", "metalli" -> METALS;
            case "nether" -> NETHER;
            case "debris", "ancient-debris", "detriti", "netherite" -> DEBRIS;
            case "gold", "oro" -> GOLD;
            case "diamond", "diamante", "diamanti" -> DIAMOND;
            default -> null;
        };
    }
}
