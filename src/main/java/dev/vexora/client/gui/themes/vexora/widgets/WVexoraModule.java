/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.gui.themes.vexora.widgets;

import dev.vexora.client.gui.VexoraParticles;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraDecor;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.VexoraWidget;
import dev.vexora.client.gui.utils.AlignmentX;
import dev.vexora.client.gui.utils.Animation;
import dev.vexora.client.gui.widgets.pressable.WPressable;
import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.utils.render.color.Color;

import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;
import static dev.vexora.client.VexoraClient.mc;

/** A module in a list: its name, and a switch that shows whether it is on. */
public class WVexoraModule extends WPressable implements VexoraWidget {
    // Size of the switch, its knob, the room between it and the name, how far the knob draws out and the room of the
    // mark left of the name, before scaling
    private static final double SWITCH_WIDTH = 28, SWITCH_HEIGHT = 16, KNOB = 12, GAP = 8, STRETCH = 4, MARK = 8;

    // Shapes copy their colour as they are queued, so one of each is enough for all the rows
    private static final Color ROW = new Color(), EDGE = new Color(), TRACK = new Color(), FACE = new Color(), DARK = new Color();

    private final Module module;
    private final String title;

    private double titleWidth;

    private double switched;
    private boolean wasActive;

    public WVexoraModule(Module module, String title) {
        this.module = module;
        this.title = title;
        this.tooltip = module.description;

        wasActive = module.isActive();
        switched = wasActive ? 1 : 0;
    }

    @Override
    public double pad() {
        return theme.scale(4);
    }

    @Override
    protected void onCalculateSize() {
        double pad = pad();

        // Measured at every layout: the face changes with the style
        titleWidth = theme.textWidth(title);

        width = pad * 2 + theme.scale(MARK) + titleWidth + theme.scale(GAP + SWITCH_WIDTH) + pad * 2;
        height = pad + theme.textHeight() + pad;
    }

    @Override
    protected void onPressed(int button) {
        if (button == MOUSE_BUTTON_LEFT) module.toggle();
        else if (button == MOUSE_BUTTON_RIGHT) mc.gui.setScreen(theme.moduleScreen(module));
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        VexoraGuiTheme theme = theme();
        double pad = pad();
        boolean active = module.isActive();

        switched = Animation.approach(switched, active ? 1 : 0, renderer.delta, Animation.ENTRANCE);

        double lit = Math.max(hover(renderer, this, mouseOver), switched);
        if (lit > 0) {
            ROW.set(theme.moduleBackground.get());
            ROW.a = (int) (ROW.a * lit);
            renderer.roundedQuad(x + pad, y + theme.scale(1), width - pad * 2, height - theme.scale(2), theme.controlRadius(), Renderer2D.ALL, ROW);
        }

        double switchWidth = theme.scale(SWITCH_WIDTH);
        double switchHeight = Math.min(theme.scale(SWITCH_HEIGHT), height - theme.scale(4));
        double switchX = x + width - pad * 2 - switchWidth;
        double switchY = y + (height - switchHeight) / 2;

        renderSwitch(renderer, switchX, switchY, switchWidth, switchHeight);

        VexoraDecor.marker(renderer, theme, x + pad + theme.scale(2), y, height, switched);

        double textX = x + pad * 2 + theme.scale(MARK);
        double room = switchX - theme.scale(GAP) - textX;

        if (theme.moduleAlignment.get() == AlignmentX.Center) textX += room / 2 - titleWidth / 2;
        else if (theme.moduleAlignment.get() == AlignmentX.Right) textX += room - titleWidth;

        renderer.text(title, textX, y + pad, theme.textColor.get(), false);

        if (active && !wasActive) VexoraParticles.burst(theme, switchX + switchWidth / 2, switchY + switchHeight);
        wasActive = active;
    }

    private void renderSwitch(GuiRenderer renderer, double x, double y, double width, double height) {
        VexoraGuiTheme theme = theme();
        double radius = VexoraDecor.switchRadius(theme, height);

        Animation.mix(EDGE, theme.outlineColor.get(false, true, true), theme.accentColor.get(), switched);
        renderer.roundedQuad(x, y, width, height, radius, Renderer2D.ALL, Animation.mix(TRACK, theme.sliderRight.get(), theme.accentColor.get(), switched));
        renderer.roundedBorder(x, y, width, height, radius, Renderer2D.ALL, theme.scale(1), EDGE);

        double knob = Math.min(theme.scale(KNOB), height - theme.scale(2));
        double margin = (height - knob) / 2;
        // The knob draws out a little on its way across
        double length = knob + theme.scale(STRETCH) * 4 * switched * (1 - switched);
        double knobX = x + margin + (width - margin * 2 - length) * switched;

        DARK.set(theme.backgroundColor.get());
        DARK.a = 255;
        VexoraDecor.knob(renderer, theme, knobX, y + margin, length, knob, switched, Animation.mix(FACE, theme.textSecondaryColor.get(), DARK, switched));
    }
}
