/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.combat;

import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.ESP;
import dev.vitrux.client.systems.modules.render.Nametags;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

/** One switch for the modules used in a fight. Switching it off switches off only those it switched on. */
public class PvpBoost extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<List<Module>> modules = sgGeneral.add(new ModuleListSetting.Builder()
        .name("modules")
        .description("Switched on together with this one.")
        .defaultValue(AutoWeapon.class, Criticals.class, MaceAssist.class, BowAimbot.class, AutoTotem.class, AutoArmor.class, ESP.class, Nametags.class)
        .build()
    );

    /** Saved, so that it is still known after a restart. */
    private final Setting<List<String>> switchedOn = sgGeneral.add(new StringListSetting.Builder()
        .name("switched-on")
        .description("Modules this one switched on.")
        .visible(() -> false)
        .build()
    );

    private boolean loading;

    public PvpBoost() {
        super(Categories.Combat, "pvp-boost", "Switches your fighting modules on and off together.");
    }

    // Done on toggling only: onActivate and onDeactivate also run each time a world is left or joined
    @Override
    public void toggle() {
        super.toggle();
        if (loading) return;

        if (isActive()) switchOn();
        else switchOff();
    }

    @Override
    public Module fromTag(CompoundTag tag) {
        // The saved state of every module is restored by itself
        loading = true;
        try {
            return super.fromTag(tag);
        } finally {
            loading = false;
        }
    }

    private void switchOn() {
        List<String> names = new ArrayList<>(switchedOn.get());

        for (Module module : modules.get()) {
            if (module == this || module.isActive()) continue;

            module.enable();
            names.add(module.name);
        }

        switchedOn.set(names);
    }

    private void switchOff() {
        for (String name : switchedOn.get()) {
            Module module = Modules.get().get(name);
            if (module != null) module.disable();
        }

        switchedOn.set(new ArrayList<>());
    }
}
