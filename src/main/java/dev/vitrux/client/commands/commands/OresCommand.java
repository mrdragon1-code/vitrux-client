/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.commands.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vitrux.client.commands.Command;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.seedxray.OreCategory;
import dev.vitrux.client.systems.modules.render.seedxray.SeedXray;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.world.Dimension;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.commands.SharedSuggestionProvider;

import java.util.Arrays;
import java.util.List;

/** {@code .ores [material]}: lists the nearest ores Seed XRay predicts, with distance and coordinates. */
public class OresCommand extends Command {
    private static final int LIMIT = 8;

    public OresCommand() {
        super("ores", "Lists the nearest ores predicted by Seed XRay.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            list(null);
            return SINGLE_SUCCESS;
        });

        builder.then(literal("filter")
            .executes(_ -> {
                SeedXray module = Modules.get().get(SeedXray.class);
                info("Showing: %s. Use .ores filter <all|rare|valuable|metals|nether|debris|gold|diamond>, or name materials: .ores filter debris gold.", module.currentPreset().title);
                return SINGLE_SUCCESS;
            })
            .then(argument("what", StringArgumentType.greedyString())
                .suggests((_, suggestions) -> SharedSuggestionProvider.suggest(List.of("all", "rare", "valuable", "metals", "nether", "debris", "gold", "diamond", "custom"), suggestions))
                .executes(context -> {
                    SeedXray module = Modules.get().get(SeedXray.class);
                    String[] error = new String[1];
                    String done = module.applyFilterText(StringArgumentType.getString(context, "what"), error);

                    if (done == null) error("%s", error[0]);
                    else {
                        if (!module.isActive()) module.enable();
                        info("%s", done);
                    }
                    return SINGLE_SUCCESS;
                })));

        builder.then(argument("material", StringArgumentType.greedyString())
            .suggests((_, suggestions) -> SharedSuggestionProvider.suggest(Arrays.stream(OreCategory.values()).map(c -> c.settingName), suggestions))
            .executes(context -> {
                String name = StringArgumentType.getString(context, "material");
                OreCategory category = OreCategory.parse(name);

                if (category == null) {
                    error("I don't know the material \"%s\", or it fits more than one. Try: %s.", name, String.join(", ", Arrays.stream(OreCategory.values()).map(c -> c.settingName).toList()));
                    return SINGLE_SUCCESS;
                }

                list(category);
                return SINGLE_SUCCESS;
            }));
    }

    private void list(OreCategory category) {
        SeedXray module = Modules.get().get(SeedXray.class);
        if (!module.isActive()) {
            warning("Seed XRay is off. Turn it on first.");
            return;
        }

        List<SeedXray.NearbyOre> ores = module.nearest(category, LIMIT);
        if (ores.isEmpty()) {
            boolean netherOnly = category == OreCategory.ANCIENT_DEBRIS || category == OreCategory.NETHER_GOLD || category == OreCategory.NETHER_QUARTZ;
            if (netherOnly && PlayerUtils.getDimension() != Dimension.Nether) {
                info("%s only generates in the Nether. Go there and run the command again.", category.title);
                return;
            }

            info("No %s marks yet. Is the seed set (status: %s) and the material switched on?", category == null ? "ore" : category.title, module.getInfoString());
            return;
        }

        info("%d nearest %s:", ores.size(), category == null ? "ores" : category.title);
        for (SeedXray.NearbyOre ore : ores) {
            info("  %s  %d blocks  at %d %d %d%s", ore.category().title, Math.round(ore.distance()), ore.pos().getX(), ore.pos().getY(), ore.pos().getZ(), ore.visible() ? "  (already visible)" : "");
        }
    }
}
