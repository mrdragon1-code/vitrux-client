/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.misc;

import dev.vitrux.client.settings.EnumSetting;
import dev.vitrux.client.settings.IntSetting;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.settings.SettingGroup;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.render.latency.FramePacer;
import dev.vitrux.client.utils.render.latency.PacingModel;

/** Settings and switch of {@link FramePacer}; the pacing itself runs from the game's frame loop. */
public class LowLatency extends Module {
    public enum Mode {
        Balanced(PacingModel.Mode.BALANCED),
        Lowest(PacingModel.Mode.LOWEST);

        final PacingModel.Mode pacing;

        Mode(PacingModel.Mode pacing) {
            this.pacing = pacing;
        }
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Balanced: input as late as possible, frames handed over just as the graphics card is free. Lowest: waits for the card every frame, a little less delay and fewer FPS.")
        .defaultValue(Mode.Balanced)
        .onChanged(_ -> apply())
        .build()
    );

    private final Setting<Integer> maxWait = sgGeneral.add(new IntSetting.Builder()
        .name("max-wait")
        .description("Longest wait for the graphics card in one frame, in milliseconds.")
        .defaultValue(20)
        .range(1, 50)
        .sliderRange(1, 50)
        .onChanged(_ -> apply())
        .build()
    );

    public LowLatency() {
        super(Categories.Misc, "low-latency", "Less delay between your input and the picture, on any graphics card. Helps most when the graphics card limits your FPS; costs a few FPS there.");
    }

    @Override
    public void onActivate() {
        FramePacer.enable(mode.get().pacing, maxWaitNs(), this::onGiveUp);
    }

    private void onGiveUp(String reason) {
        error("Switched off: %s.", reason);
        if (isActive()) toggle();
    }

    @Override
    public void onDeactivate() {
        FramePacer.disable();
    }

    @Override
    public String getInfoString() {
        return "%.1f ms".formatted(FramePacer.lastWaitNs() / 1_000_000.0);
    }

    private void apply() {
        if (isActive()) FramePacer.configure(mode.get().pacing, maxWaitNs());
    }

    private long maxWaitNs() {
        return maxWait.get() * 1_000_000L;
    }
}
