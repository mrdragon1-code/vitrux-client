/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets.input;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxDecor;
import dev.vitrux.client.gui.themes.vitrux.VitruxGuiTheme;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.input.WSlider;

public class WVitruxSlider extends WSlider implements VitruxWidget {
    public WVitruxSlider(double value, double min, double max) {
        super(value, min, max);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        double valueWidth = valueWidth();

        renderBar(renderer, valueWidth);
        renderHandle(renderer, valueWidth);
    }

    private void renderBar(GuiRenderer renderer, double valueWidth) {
        VitruxGuiTheme theme = theme();

        double handleSize = handleSize();

        VitruxDecor.sliderTrack(renderer, theme, x + handleSize / 2, y + height / 2, width - handleSize, valueWidth);
    }

    private void renderHandle(GuiRenderer renderer, double valueWidth) {
        VitruxGuiTheme theme = theme();
        double s = handleSize();

        VitruxDecor.sliderHandle(renderer, theme, x + valueWidth, y, s, dragging || handleMouseOver, theme.sliderHandle.get(dragging, handleMouseOver));
    }
}
