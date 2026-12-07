/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets.pressable;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxGuiTheme;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.pressable.WConfirmedMinus;
import dev.vitrux.client.utils.render.color.Color;

public class WVitruxConfirmedMinus extends WConfirmedMinus implements VitruxWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VitruxGuiTheme theme = theme();
        double pad = pad();
        double s = theme.scale(3);

        double hover = hover(renderer, this, mouseOver);
        Color outline = theme.outlineColor.blend(pressed, hover);
        Color fg = pressedOnce ? theme.backgroundColor.blend(pressed, hover) : theme.minusColor.get();
        Color bg = pressedOnce ? theme.minusColor.get() : theme.backgroundColor.blend(pressed, hover);

        renderBackground(renderer, this, outline, bg);
        renderer.quad(x + pad, y + height / 2 - s / 2, width - pad * 2, s, fg);
    }
}
