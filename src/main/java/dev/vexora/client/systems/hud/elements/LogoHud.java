/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.systems.hud.elements;

import dev.vexora.client.VexoraClient;
import dev.vexora.client.settings.BoolSetting;
import dev.vexora.client.settings.ColorSetting;
import dev.vexora.client.settings.DoubleSetting;
import dev.vexora.client.settings.Setting;
import dev.vexora.client.settings.SettingGroup;
import dev.vexora.client.systems.hud.Hud;
import dev.vexora.client.systems.hud.HudElement;
import dev.vexora.client.systems.hud.HudElementInfo;
import dev.vexora.client.systems.hud.HudRenderer;
import dev.vexora.client.utils.render.color.Color;
import dev.vexora.client.utils.render.color.SettingColor;
import net.minecraft.resources.Identifier;

/** The Vexora mark with the client name and version. */
public class LogoHud extends HudElement {
    public static final HudElementInfo<LogoHud> INFO = new HudElementInfo<>(Hud.GROUP, "vexora-logo", "The Vexora mark with the client name and version.", LogoHud::new);

    private static final Identifier LOGO = VexoraClient.identifier("textures/vexora.png");

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgBackground = settings.createGroup("Background");

    private final Setting<Boolean> showVersion = sgGeneral.add(new BoolSetting.Builder()
        .name("version")
        .description("Shows the version under the name.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> shadow = sgGeneral.add(new BoolSetting.Builder()
        .name("shadow")
        .description("Draws text with a shadow.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the logo and text.")
        .defaultValue(1)
        .min(0.5)
        .sliderRange(0.5, 3)
        .build()
    );

    private final Setting<SettingColor> logoColor = sgGeneral.add(new ColorSetting.Builder()
        .name("logo-color")
        .description("Colour of the mark.")
        .defaultValue(new SettingColor(255, 255, 255, 255))
        .build()
    );

    private final Setting<SettingColor> nameColor = sgGeneral.add(new ColorSetting.Builder()
        .name("name-color")
        .description("Colour of the client name.")
        .defaultValue(new SettingColor(255, 255, 255, 255))
        .build()
    );

    private final Setting<Boolean> background = sgBackground.add(new BoolSetting.Builder()
        .name("background")
        .description("Draws a panel behind the logo.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> backgroundColor = sgBackground.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Colour of the panel.")
        .visible(background::get)
        .defaultValue(new SettingColor(8, 8, 8, 160))
        .build()
    );

    private static final Color GREY = new Color(160, 160, 160);
    private static final int PADDING = 4;

    public LogoHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        double s = scale.get();
        boolean sh = shadow.get();

        String name = VexoraClient.NAME;
        String version = VexoraClient.VERSION == null ? "" : VexoraClient.VERSION + (VexoraClient.BUILD_NUMBER.isEmpty() ? "" : " " + VexoraClient.BUILD_NUMBER);
        boolean withVersion = showVersion.get() && !version.isEmpty();

        double textHeight = renderer.textHeight(sh, s);
        double icon = withVersion ? textHeight * 2 + 1 : textHeight + 4;
        double textWidth = Math.max(renderer.textWidth(name, sh, s), withVersion ? renderer.textWidth(version, sh, s) : 0);

        double w = PADDING * 2 + icon + 5 + textWidth;
        double h = PADDING * 2 + icon;
        setSize(w, h);

        if (background.get()) renderer.background(x, y, w, h, backgroundColor.get());

        double ix = x + PADDING;
        double iy = y + PADDING;
        Color tint = logoColor.get();
        renderer.post(() -> renderer.texture(LOGO, ix, iy, icon, icon, tint));

        double tx = ix + icon + 5;
        if (withVersion) {
            renderer.text(name, tx, iy, nameColor.get(), sh, s);
            renderer.text(version, tx, iy + textHeight + 1, GREY, sh, s);
        } else {
            renderer.text(name, tx, iy + (icon - textHeight) / 2, nameColor.get(), sh, s);
        }
    }
}
