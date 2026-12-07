/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.containers.WView;

public class WVexoraView extends WView implements VexoraWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (canScroll && hasScrollBar) {
            renderer.roundedQuad(handleX(), handleY(), handleWidth(), handleHeight(), Math.min(theme().controlRadius(), handleWidth() / 2), Renderer2D.ALL, theme().scrollbarColor.get(focused, handleMouseOver));
        }
    }
}
