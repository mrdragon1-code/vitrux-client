/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets.pressable;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.pressable.WConfirmedMinus;
import dev.vexora.client.utils.render.color.Color;

public class WVexoraConfirmedMinus extends WConfirmedMinus implements VexoraWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VexoraGuiTheme theme = theme();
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
