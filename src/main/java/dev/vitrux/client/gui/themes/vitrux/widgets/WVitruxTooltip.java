/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets;

import dev.vitrux.client.renderer.Renderer2D;
import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.WTooltip;
import dev.vitrux.client.renderer.text.TextRenderer;
import dev.vitrux.client.renderer.text.VanillaTextRenderer;

public class WVitruxTooltip extends WTooltip implements VitruxWidget {
    public WVitruxTooltip(String text) {
        super(text);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        if (TextRenderer.get() == VanillaTextRenderer.INSTANCE) {
            renderer.fill(this, theme().backgroundColor.get());
        } else {
            renderer.shadow(x, y, width, height, theme().controlRadius(), Renderer2D.ALL);
            renderer.roundedQuad(x, y, width, height, theme().controlRadius(), Renderer2D.ALL, theme().backgroundColor.get());
        }
    }
}
