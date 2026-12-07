/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraDecor;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.gui.widgets.containers.WWindow;
import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.utils.render.color.Color;

public class WVexoraWindow extends WWindow implements VexoraWidget {
    /** Brightest a header may be and still carry its white title. */
    private static final double HEADER_LUMA = 100;

    public WVexoraWindow(WWidget icon, String title) {
        super(icon, title);
    }

    @Override
    protected WHeader header(WWidget icon) {
        return new WVexoraHeader(icon);
    }

    @Override
    protected void renderFrame(GuiRenderer renderer) {
        // A layer for each window, so the texts of one underneath do not show through it
        renderer.newLayer();
        renderer.shadow(x, y, width, visibleHeight(), theme().windowRadius(), Renderer2D.ALL);
        VexoraDecor.frame(renderer, theme(), x, y, width, visibleHeight());
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (expanded || animProgress > 0) {
            VexoraGuiTheme theme = theme();
            double bodyHeight = visibleHeight() - header.height;

            if (theme.usesStyle()) renderer.patternedPanel(x, y + header.height, width, bodyHeight, theme.windowRadius(), Renderer2D.BOTTOM, theme.backgroundColor.get());
            else renderer.roundedQuad(x, y + header.height, width, bodyHeight, theme.windowRadius(), Renderer2D.BOTTOM, theme.backgroundColor.get());
        }
    }

    private class WVexoraHeader extends WHeader {
        public WVexoraHeader(WWidget icon) {
            super(icon);
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            VexoraGuiTheme theme = theme();
            Color head = theme.headerColor.get();
            double luma = 0.299 * head.r + 0.587 * head.g + 0.114 * head.b;
            double shade = luma > HEADER_LUMA ? HEADER_LUMA / luma : 1;

            renderer.roundedQuad(x, y, width, height, theme.windowRadius(), animProgress > 0 ? Renderer2D.TOP : Renderer2D.ALL,
                new Color((int) (head.r * shade), (int) (head.g * shade), (int) (head.b * shade), head.a));

            VexoraDecor.header(renderer, theme, x, y, width, height, theme.textWidth(title, title.length(), true), animProgress);
        }
    }
}
