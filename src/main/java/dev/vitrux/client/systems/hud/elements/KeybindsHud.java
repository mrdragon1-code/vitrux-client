/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.hud.elements;

import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.hud.HudElement;
import dev.vitrux.client.systems.hud.HudElementInfo;
import dev.vitrux.client.systems.hud.HudRenderer;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;

import java.util.ArrayList;
import java.util.List;

/** The modules that have a key, with that key. */
public class KeybindsHud extends HudElement {
    public static final HudElementInfo<KeybindsHud> INFO = new HudElementInfo<>(Hud.GROUP, "keybinds", "The modules that have a key bound to them.", KeybindsHud::new);

    private static final Color GREY = new Color(150, 150, 150);
    private static final double PADDING = 6;
    private static final double GAP = 16;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> onlyActive = sgGeneral.add(new BoolSetting.Builder()
        .name("only-active")
        .description("Shows only the modules that are on.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> maxRows = sgGeneral.add(new IntSetting.Builder()
        .name("max-rows")
        .description("How many modules are listed at most.")
        .defaultValue(12)
        .min(1)
        .sliderRange(1, 30)
        .build()
    );

    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the list.")
        .defaultValue(1)
        .min(0.5)
        .sliderRange(0.5, 3)
        .build()
    );

    private final Setting<SettingColor> activeColor = sgGeneral.add(new ColorSetting.Builder()
        .name("active-color")
        .description("Colour of the modules that are on.")
        .defaultValue(new SettingColor(80, 230, 120))
        .build()
    );

    private final Setting<SettingColor> background = sgGeneral.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Colour of the panel.")
        .defaultValue(new SettingColor(8, 8, 8, 160))
        .build()
    );

    private final List<Module> bound = new ArrayList<>();

    public KeybindsHud() {
        super(INFO);
    }

    @Override
    public void tick(HudRenderer renderer) {
        bound.clear();

        for (Module module : Modules.get().getAll()) {
            if (!module.keybind.isSet() || (onlyActive.get() && !module.isActive())) continue;
            bound.add(module);
            if (bound.size() >= maxRows.get()) break;
        }
    }

    @Override
    public void render(HudRenderer renderer) {
        double s = scale.get();
        double line = renderer.textHeight(true, s) + 2;

        double inner = renderer.textWidth("Keybinds", true, s);
        for (Module module : bound) {
            inner = Math.max(inner, renderer.textWidth(module.title, true, s) + GAP * s + renderer.textWidth(module.keybind.toString(), true, s));
        }

        // Nothing is drawn while no module has a key, except in the editor where it has to be found
        if (bound.isEmpty() && !isInEditor()) {
            setSize(inner + PADDING * 2, line + PADDING * 2);
            return;
        }

        double width = inner + PADDING * 2;
        double height = line * (bound.size() + 1) + PADDING * 2;
        setSize(width, height);

        renderer.background(x, y, width, height, background.get());

        double textY = y + PADDING;
        renderer.text("Keybinds", x + PADDING, textY, Color.WHITE, true, s);

        for (Module module : bound) {
            textY += line;
            String key = module.keybind.toString();
            Color color = module.isActive() ? activeColor.get() : GREY;

            renderer.text(module.title, x + PADDING, textY, color, true, s);
            renderer.text(key, x + width - PADDING - renderer.textWidth(key, true, s), textY, color, true, s);
        }
    }
}
