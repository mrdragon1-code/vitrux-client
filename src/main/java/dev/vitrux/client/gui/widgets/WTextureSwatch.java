/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.gui.widgets;

import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.utils.render.color.Color;
import net.minecraft.resources.Identifier;

import static dev.vitrux.client.VitruxClient.mc;

/** A colour swatch that shows a texture, such as an ore, inside a frame of the colour. */
public class WTextureSwatch extends WQuad {
    private final Identifier texture;

    public WTextureSwatch(Color color, Identifier texture) {
        super(color);
        this.texture = texture;
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        double frame = Math.max(2, theme.scale(3));
        renderer.quad(x, y, width, height, color);
        renderer.texture(x + frame, y + frame, width - frame * 2, height - frame * 2, 0, mc.getTextureManager().getTexture(texture));
    }
}
