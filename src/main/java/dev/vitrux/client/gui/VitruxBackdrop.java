/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.gui;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.systems.config.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The artwork of the current style: the painted background, a ring that turns slowly and the Vitrux mark in the
 * middle. It is drawn behind the Vitrux GUI and, unless switched off, behind the game's menus in place of the panorama,
 * where the title screen also gets the Vitrux wordmark and buttons, sliders, checkboxes and tabs are drawn in the style.
 */
public final class VitruxBackdrop {
    private static final Identifier LOGO = VitruxClient.identifier("textures/vitrux_large.png");

    private static final int ART_WIDTH = 1920, ART_HEIGHT = 1080;
    private static final int LOGO_SIZE = 512, RING_SIZE = 1024, PANEL_SIZE = 256;
    private static final int WORDMARK_TEXTURE_WIDTH = 1024, WORDMARK_TEXTURE_HEIGHT = 200;
    private static final int WORDMARK_WIDTH = 256, WORDMARK_HEIGHT = 50, WORDMARK_Y = 26;

    // Radius of the circle painted on the background, as a part of its height, and what sits on it, in radii
    private static final double CIRCLE = 0.455, MARK = 2.255, RING = 2.34;

    private VitruxBackdrop() {
    }

    /** Whether the game's menus show Vitrux's artwork instead of the vanilla one. */
    public static boolean replacesMenus() {
        Config config = Config.get();
        return config != null && config.mainMenu.get();
    }

    /**
     * Behind the GUI, letting a trace of the world through.
     *
     * @param progress how far the GUI has opened, 0 to 1; everything fades in with it
     */
    public static void render(GuiGraphicsExtractor g, int w, int h, double progress) {
        double p = Math.max(0, Math.min(1, progress));
        p = p * p * (3 - 2 * p);
        if (p <= 0.001) return;

        art(g, w, h, 0.94 * p);

        // Thin accent line along the top.
        g.fill(0, 0, w, 1, argb(0xB0, VitruxStyle.current().line, p));
    }

    /** The artwork, covering a screen of any shape. */
    public static void art(GuiGraphicsExtractor g, int w, int h, double fade) {
        VitruxStyle style = VitruxStyle.current();
        double time = System.nanoTime() / 1.0e9;

        double scale = Math.max(w / (double) ART_WIDTH, h / (double) ART_HEIGHT);
        int artWidth = (int) Math.ceil(ART_WIDTH * scale);
        int artHeight = (int) Math.ceil(ART_HEIGHT * scale);
        g.blit(RenderPipelines.GUI_TEXTURED, style.background, (w - artWidth) / 2, (h - artHeight) / 2, 0.0F, 0.0F,
            artWidth, artHeight, ART_WIDTH, ART_HEIGHT, ART_WIDTH, ART_HEIGHT, argb(255, 0xFFFFFF, fade));

        double radius = artHeight * CIRCLE;
        g.pose().pushMatrix();
        g.pose().translate(w / 2.0F, h / 2.0F);
        centred(g, LOGO, LOGO_SIZE, radius * MARK, argb(66, style.light, fade));
        g.pose().rotate((float) (time * 0.035 % (Math.PI * 2)));
        centred(g, style.ring, RING_SIZE, radius * RING, argb(255, 0xFFFFFF, fade));
        g.pose().popMatrix();

        VitruxParticles.drift(g, w, h, time, fade);
    }

    /** The Vitrux name, where the title screen has the game's logo. */
    public static void wordmark(GuiGraphicsExtractor g, int screenWidth, float alpha) {
        g.blit(RenderPipelines.GUI_TEXTURED, VitruxStyle.current().wordmark, screenWidth / 2 - WORDMARK_WIDTH / 2, WORDMARK_Y, 0.0F, 0.0F,
            WORDMARK_WIDTH, WORDMARK_HEIGHT, WORDMARK_TEXTURE_WIDTH, WORDMARK_TEXTURE_HEIGHT, WORDMARK_TEXTURE_WIDTH, WORDMARK_TEXTURE_HEIGHT,
            argb(255, 0xFFFFFF, alpha));
    }

    /** A floating panel of the style, as toasts use it. */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        frame(g, x, y, width, height, false, true, 1);
    }

    /** A menu button: the frame and an accent bar on the left. */
    public static void button(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean highlighted, boolean active, float alpha) {
        frame(g, x, y, width, height, highlighted, active, alpha);
        int inset = Math.max(1, radius(height));
        g.fill(x + 1, y + inset, x + 3, y + height - inset, argb(255, VitruxStyle.current().line, fade(active, alpha)));
    }

    /**
     * The body of a button and the track of a slider: dark fill, the panel pattern and a thin border. On a disabled widget
     * the fill stays, so its grey label can still be read over a bright background.
     */
    public static void frame(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean highlighted, boolean active, float alpha) {
        VitruxStyle style = VitruxStyle.current();
        double fade = fade(active, alpha);
        boolean lit = highlighted && active;

        int radius = radius(Math.min(width, height));

        fill(g, x, y, width, height, radius, argb(0xCC, style.dark, alpha));
        if (lit) fill(g, x, y, width, height, radius, argb(0x38, style.line, fade));

        pattern(g, style, x, y, width, height, radius, argb(255, 0xFFFFFF, fade));

        border(g, x, y, width, height, radius, argb(lit ? 245 : 130, style.line, fade));
    }

    /** The handle of a slider: see-through, because the label is written across it. */
    public static void handle(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean highlighted, boolean active, float alpha) {
        VitruxStyle style = VitruxStyle.current();
        double fade = fade(active, alpha);
        boolean lit = highlighted && active;
        int radius = radius(Math.min(width, height));
        fill(g, x, y, width, height, radius, argb(lit ? 0x80 : 0x50, style.line, fade));
        border(g, x, y, width, height, radius, argb(255, lit ? style.light : style.line, fade));
    }

    /** The box of a checkbox, filled when it is ticked. */
    public static void checkbox(GuiGraphicsExtractor g, int x, int y, int size, boolean checked, boolean highlighted, boolean active, float alpha) {
        frame(g, x, y, size, size, highlighted, active, alpha);
        if (checked) fill(g, x + 4, y + 4, size - 8, size - 8, radius(size - 8) / 2, argb(255, VitruxStyle.current().line, fade(active, alpha)));
    }

    /** A button with a padlock, open or shut. */
    public static void lock(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean locked, boolean highlighted, boolean active, float alpha) {
        frame(g, x, y, width, height, highlighted, active, alpha);

        int color = argb(255, VitruxStyle.current().light, fade(active, alpha));
        int left = x + width / 2 - 4;
        int top = y + height / 2 - 6;
        int lift = locked ? 0 : 2;
        g.fill(left + 1, top + 1 - lift, left + 7, top + 3 - lift, color);
        g.fill(left + 1, top + 3 - lift, left + 3, top + 6, color);
        g.fill(left + 5, top + 3 - lift, left + 7, top + 6 - lift * 2, color);
        g.fill(left, top + 6, left + 8, top + 12, color);
    }

    /** A tab at the top of a menu; the selected one has a bar along its upper edge. */
    public static void tab(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean selected, boolean highlighted, boolean active, float alpha) {
        frame(g, x, y, width, height, selected || highlighted, active, alpha);
        int inset = radius(Math.min(width, height));
        if (selected) g.fill(x + inset, y, x + width - inset, y + 2, argb(255, VitruxStyle.current().line, fade(active, alpha)));
    }

    /** Radius of the corners of the menus in their own units: that of the GUI theme, brought down to their scale. */
    private static int radius(int side) {
        GuiTheme theme = GuiThemes.get();
        int radius = theme == null ? 4 : (int) Math.round(theme.cornerRadius() / 3);
        return Math.max(0, Math.min(radius, side / 2));
    }

    /** How far the given row of a rounded corner starts from the side. */
    private static int inset(int radius, int row) {
        double dy = radius - row - 0.5;
        return radius - (int) Math.round(Math.sqrt(radius * radius - dy * dy));
    }

    private static void fill(GuiGraphicsExtractor g, int x, int y, int width, int height, int radius, int color) {
        for (int row = 0; row < radius; row++) {
            int inset = inset(radius, row);
            g.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            g.fill(x + inset, y + height - row - 1, x + width - inset, y + height - row, color);
        }

        g.fill(x, y + radius, x + width, y + height - radius, color);
    }

    /** The panel pattern of the style, cut to the same rounded shape. */
    private static void pattern(GuiGraphicsExtractor g, VitruxStyle style, int x, int y, int width, int height, int radius, int color) {
        int w = Math.min(width, PANEL_SIZE);
        int h = Math.min(height, PANEL_SIZE);

        for (int row = 0; row < radius; row++) {
            int inset = inset(radius, row);
            strip(g, style, x + inset, y + row, inset, row, w - inset * 2, 1, color);
            if (height - row - 1 < h) strip(g, style, x + inset, y + height - row - 1, inset, height - row - 1, w - inset * 2, 1, color);
        }

        strip(g, style, x, y + radius, 0, radius, w, Math.min(h, height - radius) - radius, color);
    }

    private static void strip(GuiGraphicsExtractor g, VitruxStyle style, int x, int y, int u, int v, int width, int height, int color) {
        if (width <= 0 || height <= 0) return;

        g.blit(RenderPipelines.GUI_TEXTURED, style.panel, x, y, u, v, width, height, width, height, PANEL_SIZE, PANEL_SIZE, color);
    }

    private static void border(GuiGraphicsExtractor g, int x, int y, int width, int height, int radius, int color) {
        int edge = radius == 0 ? 1 : radius;

        // The straight sides, then the corners row by row, each row reaching back to where the one above starts
        g.fill(x + (radius == 0 ? 0 : inset(radius, 0)), y, x + width - (radius == 0 ? 0 : inset(radius, 0)), y + 1, color);
        g.fill(x + (radius == 0 ? 0 : inset(radius, 0)), y + height - 1, x + width - (radius == 0 ? 0 : inset(radius, 0)), y + height, color);
        g.fill(x, y + edge, x + 1, y + height - edge, color);
        g.fill(x + width - 1, y + edge, x + width, y + height - edge, color);

        for (int row = 1; row < radius; row++) {
            int from = inset(radius, row);
            int to = Math.max(from + 1, inset(radius, row - 1));

            g.fill(x + from, y + row, x + to, y + row + 1, color);
            g.fill(x + width - to, y + row, x + width - from, y + row + 1, color);
            g.fill(x + from, y + height - row - 1, x + to, y + height - row, color);
            g.fill(x + width - to, y + height - row - 1, x + width - from, y + height - row, color);
        }
    }

    private static double fade(boolean active, float alpha) {
        return active ? alpha : alpha * 0.45;
    }

    /** A square texture centred on the origin of the pose. */
    private static void centred(GuiGraphicsExtractor g, Identifier texture, int textureSize, double size, int color) {
        int side = (int) Math.round(size);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, -side / 2, -side / 2, 0.0F, 0.0F, side, side, textureSize, textureSize, textureSize, textureSize, color);
    }

    private static int argb(int alpha, int rgb, double fade) {
        int a = Math.max(0, Math.min(255, (int) (alpha * fade)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
