/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets.input;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraDecor;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.input.WSlider;

public class WVexoraSlider extends WSlider implements VexoraWidget {
    public WVexoraSlider(double value, double min, double max) {
        super(value, min, max);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        double valueWidth = valueWidth();

        renderBar(renderer, valueWidth);
        renderHandle(renderer, valueWidth);
    }

    private void renderBar(GuiRenderer renderer, double valueWidth) {
        VexoraGuiTheme theme = theme();

        double handleSize = handleSize();

        VexoraDecor.sliderTrack(renderer, theme, x + handleSize / 2, y + height / 2, width - handleSize, valueWidth);
    }

    private void renderHandle(GuiRenderer renderer, double valueWidth) {
        VexoraGuiTheme theme = theme();
        double s = handleSize();

        VexoraDecor.sliderHandle(renderer, theme, x + valueWidth, y, s, dragging || handleMouseOver, theme.sliderHandle.get(dragging, handleMouseOver));
    }
}
