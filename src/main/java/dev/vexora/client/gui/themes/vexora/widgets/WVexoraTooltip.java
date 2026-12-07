/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.WTooltip;
import dev.vexora.client.renderer.text.TextRenderer;
import dev.vexora.client.renderer.text.VanillaTextRenderer;

public class WVexoraTooltip extends WTooltip implements VexoraWidget {
    public WVexoraTooltip(String text) {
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
