/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.hud.elements;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.gui.VitruxStyle;
import dev.vitrux.client.settings.BoolSetting;
import dev.vitrux.client.settings.ColorSetting;
import dev.vitrux.client.settings.DoubleSetting;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.settings.SettingGroup;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.hud.HudElement;
import dev.vitrux.client.systems.hud.HudElementInfo;
import dev.vitrux.client.systems.hud.HudRenderer;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.seedxray.OreCategory;
import dev.vitrux.client.systems.modules.render.seedxray.SeedXray;
import dev.vitrux.client.utils.render.color.Color;
import dev.vitrux.client.utils.render.color.SettingColor;
import net.minecraft.resources.Identifier;

import java.util.EnumMap;
import java.util.Map;

/** Status panel of the Seed XRay module: seed check, simulation progress, how many marks per material, nearest mark. */
public class SeedXrayHud extends HudElement {
    public static final HudElementInfo<SeedXrayHud> INFO = new HudElementInfo<>(Hud.GROUP, "seed-xray", "Status of Seed XRay: seed check, progress and marks per material.", SeedXrayHud::new);

    private static final Color WHITE = new Color(255, 255, 255);
    private static final Color GREY = new Color(170, 170, 170);

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgBackground = settings.createGroup("Background");

    private final Setting<Boolean> shadow = sgGeneral.add(new BoolSetting.Builder()
        .name("shadow")
        .description("Draws text with a shadow.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showMaterials = sgGeneral.add(new BoolSetting.Builder()
        .name("materials")
        .description("One row per material with the number of marks.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showNearest = sgGeneral.add(new BoolSetting.Builder()
        .name("nearest")
        .description("Shows the nearest mark and its distance.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> showProgress = sgGeneral.add(new BoolSetting.Builder()
        .name("progress")
        .description("Shows how many chunks are simulated and how many are queued.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale")
        .description("Scale of the text.")
        .defaultValue(1)
        .min(0.5)
        .sliderRange(0.5, 3)
        .build()
    );

    private final Setting<Boolean> background = sgBackground.add(new BoolSetting.Builder()
        .name("background")
        .description("Draws a panel behind the text.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> backgroundColor = sgBackground.add(new ColorSetting.Builder()
        .name("background-color")
        .description("Colour of the panel.")
        .visible(background::get)
        .defaultValue(new SettingColor(10, 20, 26, 150))
        .build()
    );

    private final Setting<SettingColor> accentColor = sgBackground.add(new ColorSetting.Builder()
        .name("accent-color")
        .description("Colour of the title and the panel edge. Left at its default, it follows the chosen style.")
        .defaultValue(new SettingColor(0, 200, 170, 255))
        .build()
    );

    private static final int PADDING = 4;
    private static final Identifier LOGO = VitruxClient.identifier("textures/vitrux.png");

    public SeedXrayHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        SeedXray module = Modules.get().get(SeedXray.class);
        SeedXray.HudSnapshot data = isInEditor() || module == null ? sample() : module.snapshot();

        if (!data.active()) {
            setSize(0, 0);
            return;
        }

        double s = scale.get();
        boolean sh = shadow.get();
        double lineHeight = renderer.textHeight(sh, s) + 1;

        Color accent = accentColor.wasChanged() ? accentColor.get() : new Color(0xFF000000 | VitruxStyle.current().line);

        // Rows are built first so the box can be sized before anything is drawn.
        java.util.List<Row> rows = new java.util.ArrayList<>();
        rows.add(new Row("Vitrux · Seed XRay", accent, null, null));
        rows.add(new Row("Seed: " + data.status(), new Color(255, 255, 255), null, new Color(0xFF000000 | data.statusRgb())));

        if (data.active()) {
            if (showProgress.get()) {
                rows.add(new Row("Chunks: " + data.chunksReady() + (data.chunksPending() > 0 ? "  (+" + data.chunksPending() + " queued)" : ""), GREY, null, null));
            }

            if (showMaterials.get()) {
                for (OreCategory category : OreCategory.values()) {
                    Integer count = data.counts().get(category);
                    if (count == null || count == 0) continue;
                    rows.add(new Row(category.title + ": " + count, WHITE, new Color(0xFF000000 | category.rgb), null));
                }
            }

            if (showNearest.get() && data.nearest() != null) {
                rows.add(new Row("Nearest: " + data.nearest().title + "  " + Math.round(data.nearestDistance()) + "m", GREY, new Color(0xFF000000 | data.nearest().rgb), null));
            }
        }

        double width = 0;
        double markPad = renderer.textHeight(sh, s) + 3;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            width = Math.max(width, renderer.textWidth(row.text, sh, s) + (row.swatch != null ? 8 : 0) + (i == 0 ? markPad : 0));
        }

        double w = width + PADDING * 2;
        double h = rows.size() * lineHeight + PADDING * 2;
        setSize(w, h);

        if (background.get()) {
            renderer.background(x, y, w, h, backgroundColor.get());
            renderer.quad(x, y + renderer.cornerRadius(), 2, h - renderer.cornerRadius() * 2, accent);
        }

        double cy = y + PADDING;
        boolean first = true;
        for (Row row : rows) {
            double cx = x + PADDING + 2;

            // The title row carries the Vitrux mark.
            if (first) {
                double markSize = renderer.textHeight(sh, s);
                double markX = cx;
                double markY = cy;
                Color markColor = row.color;
                renderer.post(() -> renderer.texture(LOGO, markX, markY, markSize, markSize, markColor));
                cx += markSize + 3;
                first = false;
            }
            if (row.swatch != null) {
                renderer.quad(cx, cy + 1, 5, renderer.textHeight(sh, s) - 2, row.swatch);
                cx += 8;
            }

            // The status row is split so only the value carries the status colour.
            if (row.valueColor != null) {
                String label = "Seed: ";
                renderer.text(label, cx, cy, row.color, sh, s);
                renderer.text(row.text.substring(label.length()), cx + renderer.textWidth(label, sh, s), cy, row.valueColor, sh, s);
            } else {
                renderer.text(row.text, cx, cy, row.color, sh, s);
            }
            cy += lineHeight;
        }
    }

    private static SeedXray.HudSnapshot sample() {
        Map<OreCategory, Integer> counts = new EnumMap<>(OreCategory.class);
        counts.put(OreCategory.DIAMOND, 12);
        counts.put(OreCategory.ANCIENT_DEBRIS, 3);
        counts.put(OreCategory.GOLD, 27);
        return new SeedXray.HudSnapshot(true, "seed verified", 0x3DDC84, 120, 4, counts, OreCategory.DIAMOND, 18);
    }

    private record Row(String text, Color color, Color swatch, Color valueColor) {
    }
}
