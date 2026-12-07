/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.widgets.WQuad;
import dev.vitrux.client.utils.render.color.Color;

public class WVitruxQuad extends WQuad {
    public WVitruxQuad(Color color) {
        super(color);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        renderer.quad(x, y, width, height, color);
    }
}
