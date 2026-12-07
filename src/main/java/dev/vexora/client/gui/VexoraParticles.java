/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.gui;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.gui.renderer.GuiRenderer;
import dev.vexora.client.gui.renderer.packer.GuiTexture;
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

/**
 * The particles of a style: a few drifting behind the GUI, and two or three leaving a switch turned on. Sakura drops
 * petals, Ink Gold gold dust, Matcha Neko leaves and Snowfall snow; Night Teal lets bubbles rise and the stars of Galaxy
 * twinkle where they are. Slate Red has none.
 */
public final class VexoraParticles {
    private static final Identifier PETAL = VexoraClient.identifier("textures/icons/gui/petal.png");
    private static final Identifier DUST = VexoraClient.identifier("textures/icons/gui/diamond.png");
    private static final Identifier BUBBLE = VexoraClient.identifier("textures/icons/gui/bubble.png");
    private static final Identifier LEAF = VexoraClient.identifier("textures/icons/gui/leaf.png");
    private static final Identifier STAR = VexoraClient.identifier("textures/icons/gui/star.png");
    private static final Identifier SNOWFLAKE = VexoraClient.identifier("textures/icons/gui/snowflake.png");
    private static final int SPRITE_SIZE = 64;
    private static final int DRIFTING = 12, MAX_FALLING = 40;
    private static final double LIFE = 0.7;

    private static final List<Petal> falling = new ArrayList<>();

    private VexoraParticles() {
    }

    private static boolean enabled(GuiTheme theme) {
        // The black and white theme takes nothing from the style
        VexoraSkin skin = theme.skin();
        return theme instanceof VexoraGuiTheme && theme.animated() && skin != VexoraSkin.Plain && skin != VexoraSkin.Workshop;
    }

    /** Two or three particles leaving a point of the GUI, in window pixels. */
    public static void burst(GuiTheme theme, double x, double y) {
        if (!enabled(theme)) return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        int count = 2 + random.nextInt(2);

        for (int i = 0; i < count && falling.size() < MAX_FALLING; i++) {
            falling.add(new Petal(x + random.nextDouble(-8, 8), y, random.nextDouble(-35, 35), random.nextDouble(30, 70),
                random.nextDouble(360), random.nextDouble(-220, 220)));
        }
    }

    /** Draws the particles of the switches over everything else of the screen. */
    public static void renderBursts(GuiRenderer renderer, GuiTheme theme) {
        if (falling.isEmpty()) return;

        if (!enabled(theme)) {
            falling.clear();
            return;
        }

        renderer.newLayer();

        VexoraSkin skin = theme.skin();
        GuiTexture texture = switch (skin) {
            case Aquarium -> GuiRenderer.BUBBLE;
            case Kintsugi -> GuiRenderer.DIAMOND;
            case Neko -> GuiRenderer.LEAF;
            case Cosmos -> GuiRenderer.STAR;
            case Frost -> GuiRenderer.SNOWFLAKE;
            default -> GuiRenderer.PETAL;
        };
        Color color = new Color(0xFF000000 | VexoraStyle.current().line);

        for (Iterator<Petal> it = falling.iterator(); it.hasNext(); ) {
            Petal petal = it.next();
            petal.age += renderer.delta;

            if (petal.age >= LIFE) {
                it.remove();
                continue;
            }

            color.a = (int) (255 * (1 - petal.age / LIFE));

            // Petals and leaves fall ever faster, dust and snow settle slowly, bubbles go up and stars fly apart
            double size = theme.scale(skin == VexoraSkin.Kintsugi ? 6 : skin == VexoraSkin.Aquarium ? 8 : 10);
            double drop = switch (skin) {
                case Aquarium -> -petal.speedY * petal.age - 40 * petal.age * petal.age;
                case Kintsugi, Frost -> petal.speedY * petal.age * 0.5;
                case Cosmos -> (petal.speedY - 50) * petal.age * 1.4;
                default -> petal.speedY * petal.age + 60 * petal.age * petal.age;
            };
            double angle = skin == VexoraSkin.Aquarium ? 0 : petal.angle + petal.spin * petal.age;

            renderer.rotatedQuad(petal.x + theme.scale(petal.speedX * petal.age) - size / 2, petal.y + theme.scale(drop) - size / 2,
                size, size, angle, texture, color);
        }
    }

    public static void clear() {
        falling.clear();
    }

    /** The particles drifting slowly over the artwork, behind everything. Their places follow from the time alone. */
    static void drift(GuiGraphicsExtractor g, int width, int height, double time, double fade) {
        if (Config.get() == null || !enabled(GuiThemes.get())) return;

        VexoraSkin skin = GuiThemes.get().skin();
        Identifier texture = switch (skin) {
            case Aquarium -> BUBBLE;
            case Kintsugi -> DUST;
            case Neko -> LEAF;
            case Cosmos -> STAR;
            case Frost -> SNOWFLAKE;
            default -> PETAL;
        };
        int line = VexoraStyle.current().line;

        for (int i = 0; i < DRIFTING; i++) {
            double fall = fraction(i * 0.37 + time * (0.018 + 0.012 * fraction(i * 0.73)));
            double x = fraction(i * 0.61803 + time * 0.006) * width + Math.sin(time * 0.5 + i) * 12;
            double y = (skin == VexoraSkin.Aquarium ? 1 - fall : fall) * (height + 40) - 20;
            int size = skin == VexoraSkin.Kintsugi ? 3 + i % 3 : 7 + i % 4 * 2;
            double shine = 1;

            if (skin == VexoraSkin.Cosmos) {
                // Stars keep their places and brighten and dim, each at its own pace
                x = fraction(i * 0.61803) * width;
                y = fraction(i * 0.37 + 0.11) * height;
                shine = 0.5 + 0.5 * Math.sin(time * (0.9 + 0.17 * i) + i);
            }

            g.pose().pushMatrix();
            g.pose().translate((float) x, (float) y);
            if (skin != VexoraSkin.Aquarium && skin != VexoraSkin.Cosmos) g.pose().rotate((float) ((time * (0.3 + 0.05 * i) + i) % (Math.PI * 2)));
            g.blit(RenderPipelines.GUI_TEXTURED, texture, -size / 2, -size / 2, 0.0F, 0.0F, size, size, SPRITE_SIZE, SPRITE_SIZE, SPRITE_SIZE, SPRITE_SIZE,
                ((int) (150 * fade * shine) << 24) | line);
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
