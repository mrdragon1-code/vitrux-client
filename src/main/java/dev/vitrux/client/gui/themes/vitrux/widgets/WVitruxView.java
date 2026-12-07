/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets;

import dev.vitrux.client.renderer.Renderer2D;
import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.containers.WView;

public class WVitruxView extends WView implements VitruxWidget {
    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (canScroll && hasScrollBar) {
            renderer.roundedQuad(handleX(), handleY(), handleWidth(), handleHeight(), Math.min(theme().controlRadius(), handleWidth() / 2), Renderer2D.ALL, theme().scrollbarColor.get(focused, handleMouseOver));
        }
    }
}
