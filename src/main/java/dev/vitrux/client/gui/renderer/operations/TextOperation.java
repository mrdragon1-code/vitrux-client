/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.renderer.operations;

import dev.vitrux.client.gui.renderer.GuiRenderOperation;
import dev.vitrux.client.renderer.text.TextRenderer;

public class TextOperation extends GuiRenderOperation<TextOperation> {
    private String text;
    private TextRenderer renderer;
    private double alpha;

    public boolean title;

    public TextOperation set(String text, TextRenderer renderer, boolean title, double alpha) {
        this.text = text;
        this.renderer = renderer;
        this.title = title;
        this.alpha = alpha;

        return this;
    }

    @Override
    protected void onRun() {
        renderer.setAlpha(alpha);
        renderer.render(text, x, y, color);
    }
}
