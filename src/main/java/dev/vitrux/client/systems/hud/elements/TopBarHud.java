/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.hud.elements;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.mixin.MinecraftAccessor;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.hud.HudElement;
import dev.vitrux.client.systems.hud.HudElementInfo;
import dev.vitrux.client.systems.hud.HudRenderer;
import dev.vitrux.client.utils.player.PlayerUtils;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** One bar with the client name, the Discord invite, the ping and the frame rate. */
public class TopBarHud extends HudElement {
    public static final HudElementInfo<TopBarHud> INFO = new HudElementInfo<>(Hud.GROUP, "top-bar", "Client name, Discord invite, ping and FPS in one bar.", TopBarHud::new);

    private static final Identifier LOGO = VitruxClient.identifier("textures/vitrux.png");
    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color GREY = new Color(150, 150, 150);
    private static final Color GOOD = new Color(80, 230, 120);
    private static final Color MIDDLE = new Color(250, 200, 60);
    private static final Color BAD = new Color(255, 80, 80);
    private static final double PADDING = 6;
    private static final double GAP = 14;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> showDiscord = sgGeneral.add(new BoolSetting.Builder()
        .name("discord")
        .description("Shows the Discord invite.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showPing = sgGeneral.add(new BoolSetting.Builder()
        .name("ping")
        .description("Shows your ping.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showFps = sgGeneral.add(new BoolSetting.Builder()
        .name("fps")
        .description("Shows your frame rate.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the bar.")
        .defaultValue(1)
        .min(0.5)
        .sliderRange(0.5, 3)
        .build()
    );

    private final Setting<SettingColor> accent = sgGeneral.add(new ColorSetting.Builder()
        .name("accent-color")
        .description("Colour of the line under the bar.")
        .defaultValue(new SettingColor(255, 140, 190))
        .build()
    );

    private final Setting<SettingColor> background = sgGeneral.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Colour of the bar.")
        .defaultValue(new SettingColor(8, 8, 8, 170))
        .build()
    );

    private record Part(String text, Color color) {}

    private final List<Part> parts = new ArrayList<>();

    public TopBarHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        double s = scale.get();

        parts.clear();
        parts.add(new Part(VitruxClient.NAME, WHITE));
        if (showDiscord.get()) parts.add(new Part(Config.get().discordInvite.get().replaceFirst("^https?://", ""), GREY));
        if (showPing.get()) {
            int ping = isInEditor() ? 25 : PlayerUtils.getPing();
            parts.add(new Part(ping + " ms", ping < 80 ? GOOD : ping < 160 ? MIDDLE : BAD));
        }
        if (showFps.get()) {
            int fps = MinecraftAccessor.vitrux$getFps();
            parts.add(new Part(fps + " FPS", fps >= 60 ? GOOD : fps >= 30 ? MIDDLE : BAD));
        }

        double textHeight = renderer.textHeight(true, s);
        double icon = textHeight;
        double width = PADDING * 2 * s + icon + 5 * s + GAP * s * (parts.size() - 1);
        for (Part part : parts) width += renderer.textWidth(part.text, true, s);
        double height = textHeight + PADDING * 2 * s;
        setSize(width, height);

        renderer.background(x, y, width, height, background.get());
        renderer.quad(x + PADDING * s, y + height - 2 * s, width - PADDING * 2 * s, 2 * s, accent.get());

        double iconX = x + PADDING * s;
        double textY = y + PADDING * s;
        renderer.post(() -> renderer.texture(LOGO, iconX, textY, icon, icon, WHITE));

        double textX = iconX + icon + 5 * s;
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            if (i > 0) {
                renderer.quad(textX + GAP * s / 2, textY + 2 * s, Math.max(1, s), textHeight - 4 * s, GREY);
                textX += GAP * s;
            }
            renderer.text(part.text, textX, textY, part.color, true, s);
            textX += renderer.textWidth(part.text, true, s);
        }
    }
}
