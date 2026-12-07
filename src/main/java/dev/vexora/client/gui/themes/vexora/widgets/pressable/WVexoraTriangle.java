/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets.pressable;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.pressable.WTriangle;

public class WVexoraTriangle extends WTriangle implements VexoraWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        // Coloured like text: the background colour vanishes on the dark headers
        renderer.rotatedQuad(x, y, width, height, rotation, GuiRenderer.TRIANGLE, pressed || mouseOver ? theme().textColor.get() : theme().textSecondaryColor.get());
    }
}
