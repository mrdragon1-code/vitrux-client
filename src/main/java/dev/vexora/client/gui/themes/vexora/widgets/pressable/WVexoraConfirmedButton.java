/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets.pressable;

import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.renderer.packer.GuiTexture;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.widgets.pressable.WConfirmedButton;
import dev.vexora.client.utils.render.color.Color;

public class WVexoraConfirmedButton extends WConfirmedButton implements VexoraWidget {
    public WVexoraConfirmedButton(String text, String confirmText, GuiTexture texture) {
        super(text, confirmText, texture);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VexoraGuiTheme theme = theme();
        double pad = pad();

        double hover = hover(renderer, this, mouseOver);
        Color outline = theme.outlineColor.blend(pressed, hover);
        Color fg = pressedOnce ? theme.backgroundColor.blend(pressed, hover) : theme.textColor.get();
        Color bg = pressedOnce ? theme.textColor.get() : theme.backgroundColor.blend(pressed, hover);

        renderBackground(renderer, this, outline, bg);

        String text = getText();

        if (text != null) {
            renderer.text(text, x + width / 2 - textWidth / 2, y + pad, fg, false);
        } else {
            double ts = theme.textHeight();
            renderer.quad(x + width / 2 - ts / 2, y + pad, ts, ts, texture, fg);
        }
    }
}
