/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.commands.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vitrux.client.commands.Command;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.rewards.RewardTier;
import dev.vitrux.client.systems.rewards.Rewards;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Combat setups in one command, a thank-you for Supporter rewards and higher. */
public class PresetCommand extends Command {
    private static final RewardTier NEEDED = RewardTier.SUPPORTER;

    /** Module, its settings to set, and whether to turn it on. */
    private record Part(String module, Map<String, String> settings) {
    }

    private record Preset(String name, String description, List<Part> parts) {
    }

    private static final List<Preset> PRESETS = List.of(
        new Preset("duelist", "sword fights: one target at a time, the one you look at", List.of(
            new Part("kill-aura", Map.of("priority", "ClosestAngle", "max-targets", "1", "range", "3.5")),
            new Part("auto-weapon", Map.of("weapon", "Sword", "smart", "true")),
            new Part("criticals", Map.of("require-charge", "true")),
            new Part("auto-totem", Map.of("mode", "Smart"))
        )),
        new Preset("mace-smasher", "mace fights: the hardest-hitting mace, axe on shields, totems", List.of(
            new Part("mace-assist", Map.of("mace", "Auto", "strike-late", "true", "shield-break", "true")),
            new Part("auto-weapon", Map.of("weapon", "Axe", "smart", "true")),
            new Part("auto-totem", Map.of("mode", "Smart"))
        )),
        new Preset("bow-sniper", "bow fights: aim at the nearest target and lead its movement", List.of(
            new Part("bow-aimbot", Map.of("priority", "LowestDistance", "predict-movement", "true", "range", "60")),
            new Part("auto-totem", Map.of("mode", "Smart"))
        ))
    );

    public PresetCommand() {
        super("preset", "Sets up and turns on combat modules for a kind of fight (Supporter reward).");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            for (Preset preset : PRESETS) info(".preset %s: %s.", preset.name(), preset.description());
            if (!Rewards.has(NEEDED)) info("Presets are a thank-you for a %s reward or higher: see .reward.", NEEDED.title);
            return SINGLE_SUCCESS;
        });

        for (Preset preset : PRESETS) {
            builder.then(literal(preset.name()).executes(_ -> {
                apply(preset);
                return SINGLE_SUCCESS;
            }));
        }
    }

    private void apply(Preset preset) {
        if (!Rewards.has(NEEDED)) {
            error("Presets need a %s reward or higher. Invite friends to the Vitrux Discord, then use .reward with your code.", NEEDED.title);
            return;
        }

        List<String> problems = new ArrayList<>();
        List<String> turnedOn = new ArrayList<>();
        for (Part part : preset.parts()) {
            Module module = Modules.get().get(part.module());
            if (module == null) {
                problems.add("no module " + part.module());
                continue;
            }
            part.settings().forEach((name, value) -> {
                Setting<?> setting = module.settings.get(name);
                if (setting == null || !setting.parse(value)) problems.add(part.module() + " " + name);
            });
            if (!module.isActive()) {
                module.enable();
                turnedOn.add(module.title);
            }
        }

        info("Preset %s set up%s.", preset.name(), turnedOn.isEmpty() ? "" : ", turned on " + String.join(", ", turnedOn));
        if (!problems.isEmpty()) warning("Could not set: %s.", String.join(", ", problems));
    }
}
