/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets.pressable;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.WWidget;
import dev.vitrux.client.gui.widgets.containers.WWindow;
import dev.vitrux.client.gui.widgets.pressable.WTriangle;

public class WVitruxTriangle extends WTriangle implements VitruxWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        // Shown on a header under the mouse, or while its window is folded, so eight headers do not each carry one
        boolean headerHovered = false;
        for (WWidget widget = parent; widget != null; widget = widget.parent) {
            // The header is the child of the window
            if (widget.parent instanceof WWindow) {
                headerHovered = widget.mouseOver;
                break;
            }
        }
        if (!headerHovered && !mouseOver && rotation == 0) return;

        // Coloured like text: the background colour vanishes on the dark headers
        renderer.rotatedQuad(x, y, width, height, rotation, GuiRenderer.TRIANGLE, pressed || mouseOver ? theme().textColor.get() : theme().textSecondaryColor.get());
    }
}
