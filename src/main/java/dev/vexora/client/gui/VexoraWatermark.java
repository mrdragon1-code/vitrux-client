/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.systems.config.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import static dev.vexora.client.VexoraClient.mc;

/** Faint Vexora mark behind the widgets of menu screens: right side on the game menu, centred everywhere else. */
public final class VexoraWatermark {
    private static final Identifier LOGO = VexoraClient.identifier("textures/vexora_large.png");
    private static final int TEXTURE_SIZE = 512;

    public enum Motion {
        Still,
        Breathing
    }

    private VexoraWatermark() {
    }

    public static void render(Screen screen, GuiGraphicsExtractor graphics) {
        Config config = Config.get();
        if (config == null || !config.menuWatermark.get()) return;

        boolean gameMenu = screen instanceof PauseScreen;
        // The Vexora GUI draws its own backdrop, which already contains the mark, and so does the menu artwork.
        if (screen instanceof WidgetScreen || mc.level == null && VexoraBackdrop.replacesMenus()) return;
        // Inventories, chests and other in-world interfaces keep their own look.
        if (screen.isInGameUi() && !gameMenu) return;
        // Chat and the game mode switcher leave the world in plain view: a mark there would sit across it.
        if (screen instanceof ChatScreen || screen instanceof GameModeSwitcherScreen) return;

        int alpha = config.menuWatermarkOpacity.get();
        if (alpha <= 0) return;
        int color = (alpha << 24) | 0xFFFFFF;

        int width = screen.width;
        int height = screen.height;

        // Always centred. The game menu gets a much bigger mark that fills most of the screen.
        double scale = gameMenu ? 1.0 : 0.62;
        int size = Mth.clamp((int) (Math.min(width, height) * scale), 96, gameMenu ? 1200 : 420);
        float breath = config.menuWatermarkMotion.get() == Motion.Breathing ? (float) (1 + 0.025 * Math.sin(System.nanoTime() / 1.0e9 * 0.8)) : 1;

        graphics.pose().pushMatrix();
        graphics.pose().translate(width / 2.0F, height / 2.0F);
        graphics.pose().scale(breath);
        graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO, -size / 2, -size / 2, 0.0F, 0.0F, size, size, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, color);
        graphics.pose().popMatrix();
    }
}
