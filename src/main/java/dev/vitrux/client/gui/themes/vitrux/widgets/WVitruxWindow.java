/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxDecor;
import dev.vitrux.client.gui.themes.vitrux.VitruxGuiTheme;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.WWidget;
import dev.vitrux.client.gui.widgets.containers.WWindow;
import dev.vitrux.client.renderer.Renderer2D;
import dev.vitrux.client.utils.render.color.Color;

public class WVitruxWindow extends WWindow implements VitruxWidget {
    /** Brightest a header may be and still carry its white title. */
    private static final double HEADER_LUMA = 100;

    public WVitruxWindow(WWidget icon, String title) {
        super(icon, title);
    }

    @Override
    protected WHeader header(WWidget icon) {
        return new WVitruxHeader(icon);
    }

    @Override
    protected void renderFrame(GuiRenderer renderer) {
        // A layer for each window, so the texts of one underneath do not show through it
        renderer.newLayer();
        renderer.shadow(x, y, width, visibleHeight(), theme().windowRadius(), Renderer2D.ALL);
        VitruxDecor.frame(renderer, theme(), x, y, width, visibleHeight());
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (expanded || animProgress > 0) {
            VitruxGuiTheme theme = theme();
            double bodyHeight = visibleHeight() - header.height;

            if (theme.usesStyle()) renderer.patternedPanel(x, y + header.height, width, bodyHeight, theme.windowRadius(), Renderer2D.BOTTOM, theme.backgroundColor.get());
            else renderer.roundedQuad(x, y + header.height, width, bodyHeight, theme.windowRadius(), Renderer2D.BOTTOM, theme.backgroundColor.get());
        }
    }

    private class WVitruxHeader extends WHeader {
        public WVitruxHeader(WWidget icon) {
            super(icon);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            VitruxGuiTheme theme = theme();
            Color head = theme.headerColor.get();
            double luma = 0.299 * head.r + 0.587 * head.g + 0.114 * head.b;
            double shade = luma > HEADER_LUMA ? HEADER_LUMA / luma : 1;

            renderer.roundedQuad(x, y, width, height, theme.windowRadius(), animProgress > 0 ? Renderer2D.TOP : Renderer2D.ALL,
                new Color((int) (head.r * shade), (int) (head.g * shade), (int) (head.b * shade), head.a));

            VitruxDecor.header(renderer, theme, x, y, width, height, theme.textWidth(title, title.length(), true), animProgress);
        }
    }
}
