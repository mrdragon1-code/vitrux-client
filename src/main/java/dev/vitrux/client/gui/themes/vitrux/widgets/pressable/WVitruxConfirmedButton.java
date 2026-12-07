/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.themes.vitrux.widgets.pressable;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.renderer.packer.GuiTexture;
import dev.vitrux.client.gui.themes.vitrux.VitruxGuiTheme;
import dev.vitrux.client.gui.themes.vitrux.VitruxWidget;
import dev.vitrux.client.gui.widgets.pressable.WConfirmedButton;
import dev.vitrux.client.utils.render.color.Color;

public class WVitruxConfirmedButton extends WConfirmedButton implements VitruxWidget {
    public WVitruxConfirmedButton(String text, String confirmText, GuiTexture texture) {
        super(text, confirmText, texture);
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VitruxGuiTheme theme = theme();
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
