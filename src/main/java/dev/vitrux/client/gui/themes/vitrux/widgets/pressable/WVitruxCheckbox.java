/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets.pressable;

import dev.vitrux.client.gui.utils.Animation;
import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxDecor;
import dev.vitrux.client.gui.themes.vitrux.VitruxGuiTheme;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.pressable.WCheckbox;

public class WVitruxCheckbox extends WCheckbox implements VitruxWidget {
    private double animProgress;

    public WVitruxCheckbox(boolean checked) {
        super(checked);
        animProgress = checked ? 1 : 0;
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VitruxGuiTheme theme = theme();

        animProgress = Animation.approach(animProgress, checked ? 1 : 0, renderer.delta, Animation.ENTRANCE);

        renderBackground(renderer, this, pressed, mouseOver);

        if (animProgress > 0) {
            double cs = (width - theme.scale(2)) / 1.75 * animProgress;
            VitruxDecor.check(renderer, theme, x + width / 2, y + height / 2, cs, theme.checkboxColor.get());
        }
    }
}
