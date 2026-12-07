/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets.pressable;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.pressable.WTriangle;

public class WVitruxTriangle extends WTriangle implements VitruxWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        // Coloured like text: the background colour vanishes on the dark headers
        renderer.rotatedQuad(x, y, width, height, rotation, GuiRenderer.TRIANGLE, pressed || mouseOver ? theme().textColor.get() : theme().textSecondaryColor.get());
    }
}
