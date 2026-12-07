/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets.pressable;

import dev.vexora.client.gui.utils.Animation;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraDecor;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.pressable.WCheckbox;

public class WVexoraCheckbox extends WCheckbox implements VexoraWidget {
    private double animProgress;

    public WVexoraCheckbox(boolean checked) {
        super(checked);
        animProgress = checked ? 1 : 0;
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VexoraGuiTheme theme = theme();

        animProgress = Animation.approach(animProgress, checked ? 1 : 0, renderer.delta, Animation.ENTRANCE);

        renderBackground(renderer, this, pressed, mouseOver);

        if (animProgress > 0) {
            double cs = (width - theme.scale(2)) / 1.75 * animProgress;
            VexoraDecor.check(renderer, theme, x + width / 2, y + height / 2, cs, theme.checkboxColor.get());
        }
    }
}
