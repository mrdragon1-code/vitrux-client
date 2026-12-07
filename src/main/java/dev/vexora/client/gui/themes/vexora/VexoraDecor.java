/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui.themes.vexora;

import dev.vexora.client.gui.VexoraSkin;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.renderer.packer.GuiTexture;
import dev.vexora.client.renderer.Renderer2D;
import dev.vexora.client.utils.render.color.Color;

/**
 * The ornaments of the styles. Sprites come from the one atlas of the GUI and shapes join those of the widgets, so none
 * of this adds a render pass. Nothing here changes where a click lands.
 */
public final class VexoraDecor {
    // Shapes copy their colour as they are queued, so one is enough for all the ornaments
    private static final Color TINT = new Color();

    private VexoraDecor() {
    }

    private static Color tint(Color base, double opacity) {
        TINT.set(base);
        TINT.a = (int) (TINT.a * Math.max(0, Math.min(1, opacity)));
        return TINT;
    }

    private static void sprite(GuiRenderer renderer, GuiTexture texture, double centerX, double centerY, double size, Color color) {
        renderer.quad(centerX - size / 2, centerY - size / 2, size, size, texture, color);
    }

    /** Around a window, drawn before it. */
    public static void frame(GuiRenderer renderer, VexoraGuiTheme theme, double x, double y, double width, double height) {
        Color accent = theme.accentColor.get();
        double radius = theme.windowRadius();
        double line = theme.scale(1);

        switch (theme.skin()) {
            case Hanami -> {
                // Little ears, where there is room above the window
                double size = theme.scale(18);
                if (y < size - theme.scale(3)) return;

                double top = y - size + theme.scale(3);
                renderer.rotatedQuad(x + theme.scale(12), top, size, size, -18, GuiRenderer.EAR, tint(accent, 0.95));
                renderer.rotatedQuad(x + width - theme.scale(12) - size, top, size, size, 18, GuiRenderer.EAR, tint(accent, 0.95));
            }
            case Kintsugi -> {
                renderer.roundedBorder(x - line, y - line, width + line * 2, height + line * 2, radius + line, Renderer2D.ALL, line, tint(accent, 0.6));

                double size = theme.scale(12);
                Color color = tint(accent, 1);
                renderer.rotatedQuad(x - line, y - line, size, size, 0, GuiRenderer.FLOURISH, color);
                renderer.rotatedQuad(x + width + line - size, y - line, size, size, 90, GuiRenderer.FLOURISH, color);
                renderer.rotatedQuad(x + width + line - size, y + height + line - size, size, size, 180, GuiRenderer.FLOURISH, color);
                renderer.rotatedQuad(x - line, y + height + line - size, size, size, 270, GuiRenderer.FLOURISH, color);
            }
            case Aquarium -> {
                renderer.roundedBorder(x - line, y - line, width + line * 2, height + line * 2, radius + line, Renderer2D.ALL, line, tint(accent, 0.55));
                renderer.roundedBorder(x - line * 3, y - line * 3, width + line * 6, height + line * 6, radius + line * 3, Renderer2D.ALL, line * 2, tint(accent, 0.16));
            }
            default -> {
            }
        }
    }

    /**
     * On the header of a window, under its title.
     *
     * @param titleWidth width of the title, which sits in the middle: ornaments keep clear of it
     * @param open how far the window is unfolded, 0 to 1
     */
    public static void header(GuiRenderer renderer, VexoraGuiTheme theme, double x, double y, double width, double height, double titleWidth, double open) {
        Color accent = theme.accentColor.get();
        double line = theme.scale(1);
        double side = (width - titleWidth) / 2;

        switch (theme.skin()) {
            case Plain -> underline(renderer, theme, x, y, width, height, open);
            case Hanami -> {
                underline(renderer, theme, x, y, width, height, open);
                // The bow takes the place of the category icon, so it stays away when those are on
                if (!theme.categoryIcons() && side > theme.scale(28)) sprite(renderer, GuiRenderer.BOW, x + theme.scale(18), y + height / 2, theme.scale(16), tint(accent, 1));
                if (side > theme.scale(48)) sprite(renderer, GuiRenderer.SPRIG, x + width - theme.scale(36), y + height / 2, theme.scale(22), tint(accent, 0.7));
            }
            case Kintsugi -> {
                renderer.quad(x, y + height - line, width, line, accent);
                renderer.quad(x + theme.scale(8), y + height - line * 4, width - theme.scale(16), line, tint(accent, 0.45));

                if (side > theme.scale(28)) {
                    sprite(renderer, GuiRenderer.DIAMOND, x + side - theme.scale(10), y + height / 2, theme.scale(8), tint(accent, 1));
                    sprite(renderer, GuiRenderer.DIAMOND, x + width - side + theme.scale(10), y + height / 2, theme.scale(8), tint(accent, 1));
                }
            }
            case Aquarium -> {
                // Whole waves only, centred, between the round corners
                double size = theme.scale(12);
                double inset = theme.windowRadius() / 2;
                int count = (int) ((width - inset * 2) / size);
                double left = x + (width - count * size) / 2;

                for (int i = 0; i < count; i++) renderer.quad(left + i * size, y + height - size / 2 - line * 2, size, size, GuiRenderer.WAVE, tint(accent, 0.85));
            }
            case Workshop -> {
                double radius = theme.windowRadius();
                renderer.quad(x, y + radius, theme.scale(4), height - radius * (open > 0 ? 1 : 2), accent);
                if (open > 0) renderer.quad(x, y + height - line, width, line, tint(accent, 0.55));
            }
        }
    }

    private static void underline(GuiRenderer renderer, VexoraGuiTheme theme, double x, double y, double width, double height, double open) {
        if (open > 0) renderer.quad(x, y + height - theme.scale(1), width, theme.scale(1), theme.accentColor.get());
    }

    /** The mark at the left of a module that is on. {@code on} grows from 0 to 1 as it is switched on. */
    public static void marker(GuiRenderer renderer, VexoraGuiTheme theme, double x, double y, double height, double on) {
        if (on <= 0) return;

        Color accent = theme.accentColor.get();
        double centerX = x + theme.scale(4), centerY = y + height / 2;

        switch (theme.skin()) {
            case Hanami -> sprite(renderer, GuiRenderer.HEART, centerX, centerY, theme.scale(8) * on, tint(accent, on));
            case Kintsugi -> sprite(renderer, GuiRenderer.DIAMOND, centerX, centerY, theme.scale(8) * on, tint(accent, on));
            case Aquarium -> {
                sprite(renderer, GuiRenderer.GLOW, centerX, centerY, theme.scale(16), tint(accent, on * 0.8));
                sprite(renderer, GuiRenderer.CIRCLE, centerX, centerY, theme.scale(5) * on, tint(accent, on));
            }
            case Workshop -> renderer.quad(x, y + theme.scale(3), theme.scale(3), (height - theme.scale(6)) * on, tint(accent, on));
            default -> {
            }
        }
    }

    /** Radius of the track of a switch. */
    public static double switchRadius(VexoraGuiTheme theme, double height) {
        if (theme.cornerRadius() <= 0) return 0;

        return switch (theme.skin()) {
            case Kintsugi -> theme.scale(2);
            case Workshop -> theme.scale(4);
            default -> height / 2;
        };
    }

    /** The knob of a switch, in a box that draws out while it moves. */
    public static void knob(GuiRenderer renderer, VexoraGuiTheme theme, double x, double y, double length, double size, double on, Color face) {
        double centerX = x + length / 2, centerY = y + size / 2;

        switch (theme.skin()) {
            case Hanami -> {
                double flower = size + theme.scale(3);
                renderer.rotatedQuad(centerX - flower / 2, centerY - flower / 2, flower, flower, on * 144, GuiRenderer.FLOWER, face);
            }
            case Kintsugi -> sprite(renderer, GuiRenderer.SEAL, centerX, centerY, size + theme.scale(1), face);
            case Aquarium -> {
                if (on > 0) sprite(renderer, GuiRenderer.GLOW, centerX, centerY, size * 2, tint(theme.textColor.get(), on * 0.55));
                renderer.roundedQuad(x, y, length, size, switchRadius(theme, size), Renderer2D.ALL, face);
            }
            case Workshop -> renderer.roundedQuad(x, y, length, size, switchRadius(theme, size) / 2, Renderer2D.ALL, face);
            case Plain -> renderer.roundedQuad(x, y, length, size, switchRadius(theme, size), Renderer2D.ALL, face);
        }
    }

    /** The mark of a ticked box, in a square of the given size around a point. */
    public static void check(GuiRenderer renderer, VexoraGuiTheme theme, double centerX, double centerY, double size, Color color) {
        switch (theme.skin()) {
            case Hanami -> sprite(renderer, GuiRenderer.HEART, centerX, centerY, size * 1.3, color);
            case Kintsugi -> sprite(renderer, GuiRenderer.SEAL, centerX, centerY, size * 1.2, color);
            case Aquarium -> {
                sprite(renderer, GuiRenderer.GLOW, centerX, centerY, size * 2, tint(color, 0.6));
                sprite(renderer, GuiRenderer.CIRCLE, centerX, centerY, size, color);
            }
            default -> renderer.roundedQuad(centerX - size / 2, centerY - size / 2, size, size, theme.controlRadius() / 2, Renderer2D.ALL, color);
        }
    }

    /** The track of a slider, filled up to {@code filled}. */
    public static void sliderTrack(GuiRenderer renderer, VexoraGuiTheme theme, double x, double centerY, double width, double filled) {
        if (theme.skin() == VexoraSkin.Workshop) {
            // Notches, like the marks of a ruler
            double step = theme.scale(8), notch = theme.scale(6), height = theme.scale(6);

            for (double at = 0; at < width; at += step) {
                renderer.quad(x + at, centerY - height / 2, Math.min(notch, width - at), height,
                    at + notch / 2 <= filled ? theme.sliderLeft.get() : theme.sliderRight.get());
            }

            return;
        }

        double height = theme.scale(theme.skin() == VexoraSkin.Aquarium ? 4 : 3);
        double radius = theme.controlRadius() > 0 ? height / 2 : 0;

        renderer.roundedQuad(x, centerY - height / 2, filled, height, radius, Renderer2D.LEFT, theme.sliderLeft.get());
        renderer.roundedQuad(x + filled, centerY - height / 2, width - filled, height, radius, Renderer2D.RIGHT, theme.sliderRight.get());
    }

    /** The handle of a slider, in a square of the given size. {@code hot} while the mouse is on it. */
    public static void sliderHandle(GuiRenderer renderer, VexoraGuiTheme theme, double x, double y, double size, boolean hot, Color color) {
        double centerX = x + size / 2, centerY = y + size / 2;

        switch (theme.skin()) {
            case Hanami -> sprite(renderer, GuiRenderer.FLOWER, centerX, centerY, size * 1.15, color);
            case Kintsugi -> sprite(renderer, GuiRenderer.DIAMOND, centerX, centerY, size * 1.1, color);
            case Aquarium -> {
                if (hot) sprite(renderer, GuiRenderer.GLOW, centerX, centerY, size * 2, tint(color, 0.7));
                sprite(renderer, GuiRenderer.CIRCLE, centerX, centerY, size, color);
            }
            case Workshop -> renderer.roundedQuad(centerX - size / 4, y, size / 2, size, theme.controlRadius() > 0 ? theme.scale(2) : 0, Renderer2D.ALL, color);
            case Plain -> sprite(renderer, GuiRenderer.CIRCLE, centerX, centerY, size, color);
        }
    }
}
