/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.utils.render.color.Color;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The petals of the Sakura style: a few drifting down behind the GUI, and two or three falling from a switch turned on. */
public final class VexoraParticles {
    private static final Identifier PETAL = VexoraClient.identifier("textures/icons/gui/petal.png");
    private static final int PETAL_SIZE = 64;
    private static final int DRIFTING = 12, MAX_FALLING = 40;
    private static final double LIFE = 0.7;

    private static final List<Petal> falling = new ArrayList<>();

    private VexoraParticles() {
    }

    private static boolean enabled(GuiTheme theme) {
        // The black and white theme takes nothing from the style
        return theme instanceof VexoraGuiTheme vexora && vexora.usesStyle() && theme.animated() && VexoraStyle.current() == VexoraStyle.Sakura;
    }

    /** Two or three petals falling from a point of the GUI, in window pixels. */
    public static void burst(GuiTheme theme, double x, double y) {
        if (!enabled(theme)) return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        int count = 2 + random.nextInt(2);

        for (int i = 0; i < count && falling.size() < MAX_FALLING; i++) {
            falling.add(new Petal(x + random.nextDouble(-8, 8), y, random.nextDouble(-35, 35), random.nextDouble(30, 70),
                random.nextDouble(360), random.nextDouble(-220, 220)));
        }
    }

    /** Draws the falling petals over everything else of the screen. */
    public static void renderBursts(GuiRenderer renderer, GuiTheme theme) {
        if (falling.isEmpty()) return;

        if (!enabled(theme)) {
            falling.clear();
            return;
        }

        renderer.newLayer();

        for (Iterator<Petal> it = falling.iterator(); it.hasNext(); ) {
            Petal petal = it.next();
            petal.age += renderer.delta;

            if (petal.age >= LIFE) {
                it.remove();
                continue;
            }

            double size = theme.scale(10);
            Color color = new Color(0xFF000000 | VexoraStyle.Sakura.line);
            color.a = (int) (255 * (1 - petal.age / LIFE));

            renderer.rotatedQuad(petal.x + theme.scale(petal.speedX * petal.age) - size / 2,
                petal.y + theme.scale(petal.speedY * petal.age + 60 * petal.age * petal.age) - size / 2,
                size, size, petal.angle + petal.spin * petal.age, GuiRenderer.PETAL, color);
        }
    }

    public static void clear() {
        falling.clear();
    }

    /** The petals drifting slowly over the artwork, behind everything. Their places follow from the time alone. */
    static void drift(GuiGraphicsExtractor g, int width, int height, double time, double fade) {
        if (Config.get() == null || !enabled(GuiThemes.get())) return;

        for (int i = 0; i < DRIFTING; i++) {
            double fall = fraction(i * 0.37 + time * (0.018 + 0.012 * fraction(i * 0.73)));
            double x = fraction(i * 0.61803 + time * 0.006) * width + Math.sin(time * 0.5 + i) * 12;
            double y = fall * (height + 40) - 20;
            int size = 7 + i % 4 * 2;

            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) y);
            g.pose().rotate((float) ((time * (0.3 + 0.05 * i) + i) % (Math.PI * 2)));
            g.blit(RenderPipelines.GUI_TEXTURED, PETAL, -size / 2, -size / 2, 0.0F, 0.0F, size, size, PETAL_SIZE, PETAL_SIZE, PETAL_SIZE, PETAL_SIZE,
                ((int) (150 * fade) << 24) | VexoraStyle.Sakura.line);
            g.pose().popMatrix();
        }
    }

    private static double fraction(double value) {
        return value - Math.floor(value);
    }

    private static final class Petal {
        private final double x, y, speedX, speedY, angle, spin;
        private double age;

        private Petal(double x, double y, double speedX, double speedY, double angle, double spin) {
            this.x = x;
            this.y = y;
            this.speedX = speedX;
            this.speedY = speedY;
            this.angle = angle;
            this.spin = spin;
        }
    }
}
