/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux;

import dev.vitrux.client.gui.utils.Animation;
import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.utils.BaseWidget;
import dev.vitrux.client.gui.widgets.WWidget;
import dev.vitrux.client.renderer.Renderer2D;
import dev.vitrux.client.utils.render.color.Color;

public interface VitruxWidget extends BaseWidget {
    default VitruxGuiTheme theme() {
        return (VitruxGuiTheme) getTheme();
    }

    default void renderBackground(GuiRenderer renderer, WWidget widget, Color outlineColor, Color backgroundColor) {
        VitruxGuiTheme theme = theme();
        double s = theme.scale(2);
        double radius = theme.controlRadius();

        renderer.roundedQuad(widget.x + s, widget.y + s, widget.width - s * 2, widget.height - s * 2, radius - s, Renderer2D.ALL, backgroundColor);
        renderer.roundedBorder(widget.x, widget.y, widget.width, widget.height, radius, Renderer2D.ALL, s, outlineColor);
    }

    /** The background of a list that drops down from a widget: nearly opaque, round at the bottom. */
    default void renderPopup(GuiRenderer renderer, WWidget popup) {
        VitruxGuiTheme theme = theme();
        double radius = theme.controlRadius();
        Color background = new Color(theme.backgroundColor.get());
        background.a = Math.min(255, background.a + background.a / 2);

        renderer.roundedQuad(popup.x, popup.y, popup.width, popup.height, radius, Renderer2D.BOTTOM, background);
        renderer.roundedBorder(popup.x, popup.y, popup.width, popup.height, radius, Renderer2D.BOTTOM, theme.scale(1), theme.outlineColor.get(false, true, true));
    }

    /** Fades a widget towards or away from its hovered look and returns how far it is. */
    default double hover(GuiRenderer renderer, WWidget widget, boolean mouseOver) {
        widget.hover = Animation.approach(widget.hover, mouseOver && !theme().disableHoverColor ? 1 : 0, renderer.delta, Animation.RESPONSE);
        return widget.hover;
    }

    default void renderBackground(GuiRenderer renderer, WWidget widget, boolean pressed, boolean mouseOver) {
        VitruxGuiTheme theme = theme();
        double hover = hover(renderer, widget, mouseOver);
        renderBackground(renderer, widget, theme.outlineColor.blend(pressed, hover), theme.backgroundColor.blend(pressed, hover));
    }
}
