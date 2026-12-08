/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.hud.elements;

import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.hud.HudElement;
import dev.vitrux.client.systems.hud.HudElementInfo;
import dev.vitrux.client.systems.hud.HudRenderer;
import dev.vitrux.client.systems.rewards.RewardTier;
import dev.vitrux.client.systems.rewards.Rewards;
import dev.vitrux.client.utils.combat.CombatStats;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;

/** Hits, criticals, mace smashes and kills since joining the world. A thank-you for Supporter rewards and higher. */
public class CombatStatsHud extends HudElement {
    public static final HudElementInfo<CombatStatsHud> INFO = new HudElementInfo<>(Hud.GROUP, "combat-stats", "Your hits, criticals, mace smashes and kills this session (Supporter reward).", CombatStatsHud::new);

    private static final RewardTier NEEDED = RewardTier.SUPPORTER;
    private static final Color GREY = new Color(150, 150, 150);
    private static final double PADDING = 6;
    private static final double GAP = 16;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the panel.")
        .defaultValue(1)
        .min(0.5)
        .sliderRange(0.5, 3)
        .build()
    );

    private final Setting<SettingColor> valueColor = sgGeneral.add(new ColorSetting.Builder()
        .name("value-color")
        .description("Colour of the numbers.")
        .defaultValue(new SettingColor(240, 240, 240))
        .build()
    );

    private final Setting<SettingColor> background = sgGeneral.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Colour of the panel.")
        .defaultValue(new SettingColor(8, 8, 8, 160))
        .build()
    );

    public CombatStatsHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        double s = scale.get();
        double line = renderer.textHeight(true, s) + 2;

        String[][] rows = Rewards.has(NEEDED)
            ? new String[][]{
                {"Hits", Integer.toString(CombatStats.hits())},
                {"Criticals", Integer.toString(CombatStats.crits())},
                {"Mace smashes", Integer.toString(CombatStats.smashes())},
                {"Best smash", String.format("%.1f blocks", CombatStats.bestFall())},
                {"Kills", Integer.toString(CombatStats.kills())},
                {"Streak", CombatStats.streak() + " (best " + CombatStats.bestStreak() + ")"}}
            : new String[][]{{"Needs a " + NEEDED.title + " reward", ".reward"}};

        double inner = renderer.textWidth("Combat", true, s);
        for (String[] row : rows) inner = Math.max(inner, renderer.textWidth(row[0], true, s) + GAP * s + renderer.textWidth(row[1], true, s));

        double width = inner + PADDING * 2;
        double height = line * (rows.length + 1) + PADDING * 2;
        setSize(width, height);
        renderer.background(x, y, width, height, background.get());

        double textY = y + PADDING;
        renderer.text("Combat", x + PADDING, textY, Color.WHITE, true, s);
        for (String[] row : rows) {
            textY += line;
            renderer.text(row[0], x + PADDING, textY, GREY, true, s);
            renderer.text(row[1], x + width - PADDING - renderer.textWidth(row[1], true, s), textY, valueColor.get(), true, s);
        }
    }
}
