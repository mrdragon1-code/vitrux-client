/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.gui.tabs.builtin;

import dev.vitrux.client.gui.GuiTheme;
import dev.vitrux.client.gui.tabs.Tab;
import dev.vitrux.client.gui.tabs.TabScreen;
import dev.vitrux.client.gui.tabs.WindowTabScreen;
import dev.vitrux.client.gui.widgets.WLabel;
import dev.vitrux.client.gui.widgets.containers.WHorizontalList;
import dev.vitrux.client.gui.widgets.containers.WSection;
import dev.vitrux.client.gui.widgets.containers.WTable;
import dev.vitrux.client.gui.widgets.input.WDropdown;
import dev.vitrux.client.gui.widgets.input.WIntEdit;
import dev.vitrux.client.gui.widgets.input.WTextBox;
import dev.vitrux.client.gui.widgets.pressable.WButton;
import dev.vitrux.client.gui.widgets.pressable.WCheckbox;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.render.seedxray.OreCategory;
import dev.vitrux.client.systems.modules.render.seedxray.OreFilter;
import dev.vitrux.client.systems.modules.render.seedxray.SeedXray;
import dev.vitrux.client.utils.render.color.Color;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * One page for Seed XRay, laid out as a short path: switch it on, read what state it is in and what to do about it, set or
 * detect the seed, pick what to see, and look at the nearest predicted ores.
 */
public class SeedXrayTab extends Tab {
    private static final double TEXT_WIDTH = 420;
    private static final Color HINT = new Color(150, 150, 150);

    public SeedXrayTab() {
        super("Seed XRay");
    }

    @Override
    public TabScreen createScreen(GuiTheme theme) {
        return new SeedXrayScreen(theme, this);
    }

    @Override
    public boolean isScreen(Screen screen) {
        return screen instanceof SeedXrayScreen;
    }

    private static class SeedXrayScreen extends WindowTabScreen {
        private WTextBox seedBox;
        private String shownSeed = "";
        private boolean enterFromSeedBox;
        private WLabel statusLabel;
        private WLabel hintLabel;
        private WTable nearestTable;
        private final java.util.Map<OreCategory, WLabel> countLabels = new java.util.EnumMap<>(OreCategory.class);
        private int ticks;

        public SeedXrayScreen(GuiTheme theme, Tab tab) {
            super(theme, tab);
        }

        @Override
        public void initWidgets() {
            SeedXray module = Modules.get().get(SeedXray.class);

            // 1. Switch and state
            WHorizontalList top = add(theme.horizontalList()).expandX().widget();
            top.add(theme.label("Seed XRay", true));
            WCheckbox active = top.add(theme.checkbox(module.isActive())).expandCellX().right().widget();
            active.tooltip = "Turns Seed XRay on or off.";
            active.action = () -> {
                if (active.checked != module.isActive()) module.toggle();
                refreshStatus(module);
            };

            statusLabel = add(theme.label("", true)).expandX().widget();
            hintLabel = add(theme.label("", TEXT_WIDTH)).expandX().widget();
            hintLabel.color = HINT;
            refreshStatus(module);

            // 2. Seed
            add(theme.horizontalSeparator("1. The seed")).expandX();

            WHorizontalList seedRow = add(theme.horizontalList()).expandX().widget();
            shownSeed = module.seedText();
            seedBox = seedRow.add(theme.textBox(shownSeed, "world seed (a number or a word)")).minWidth(260).expandX().widget();
            seedBox.tooltip = "The seed of this world or server. A number, or a word: both work like on the world creation screen.";

            WButton apply = seedRow.add(theme.button("Set")).widget();
            apply.tooltip = "Use the seed typed on the left.";
            apply.action = () -> {
                module.setSeedText(seedBox.get());
                if (!module.isActive()) module.enable();
                refreshStatus(module);
            };
            enterAction = () -> {
                if (enterFromSeedBox) apply.action.run();
                enterFromSeedBox = false;
            };

            WHorizontalList buttons = add(theme.horizontalList()).expandX().widget();
            WButton detect = buttons.add(theme.button("Detect automatically")).expandX().widget();
            detect.tooltip = "Finds the seed by itself: seeds you already know, the server's /seed answer, then a search.";
            detect.action = () -> {
                module.restartAutoDetect();
                if (!module.isActive()) module.enable();
                refreshStatus(module);
            };

            WButton clear = buttons.add(theme.button("Forget seed")).expandX().widget();
            clear.tooltip = "Removes the seed saved for this world or server.";
            clear.action = () -> {
                module.setSeedText("");
                module.restartAutoDetect();
                shownSeed = "";
                seedBox.set(shownSeed);
                refreshStatus(module);
            };

            // 3. What to see: a drop-down with ready-made sets, and a list of materials to switch one by one.
            add(theme.horizontalSeparator("2. Which ores to show")).expandX();

            WHorizontalList presetRow = add(theme.horizontalList()).expandX().widget();
            presetRow.add(theme.label("Quick choice"));
            WDropdown<OreFilter> presetDropdown = presetRow.add(theme.dropdown(module.currentPreset())).expandCellX().right().widget();
            presetDropdown.tooltip = "Pick a ready-made set. It switches the materials below for you, and you can still change them one by one.";
            presetDropdown.action = () -> {
                OreFilter chosen = presetDropdown.get();
                if (chosen == OreFilter.CUSTOM) return;

                module.applyPreset(chosen);
                if (!module.isActive()) module.enable();
                reload();
            };

            add(theme.label("Sets: " + describeAll(), TEXT_WIDTH)).expandX().widget().color = HINT;

            WHorizontalList radiusRow = add(theme.horizontalList()).expandX().widget();
            radiusRow.add(theme.label("Radius (chunks)"));
            WIntEdit radius = radiusRow.add(theme.intEdit(module.radius(), SeedXray.MIN_RADIUS, SeedXray.MAX_RADIUS, SeedXray.MIN_RADIUS, SeedXray.MAX_RADIUS)).expandX().widget();
            radius.tooltip = "How far around you Seed XRay looks. One chunk is 16 blocks. A bigger radius sees farther but takes more work.";
            radius.action = () -> {
                module.setRadius(radius.get());
                // A typed value outside the limits is clamped by the module: show the one in use.
                if (radius.get() != module.radius()) radius.set(module.radius());
            };
            radius.actionOnRelease = module::refreshNow;

            WSection materialsSection = add(theme.section("Choose the ores one by one", true)).expandX().widget();

            WHorizontalList bulk = materialsSection.add(theme.horizontalList()).expandX().widget();
            WButton all = bulk.add(theme.button("Select all")).expandX().widget();
            all.action = () -> {
                module.applyPreset(OreFilter.ALL);
                reload();
            };
            WButton none = bulk.add(theme.button("Select none")).expandX().widget();
            none.action = () -> {
                module.disableAllMaterials();
                reload();
            };

            WHorizontalList heightRow = materialsSection.add(theme.horizontalList()).expandX().widget();
            heightRow.add(theme.label("Show ores at any height"));
            WCheckbox anyHeight = heightRow.add(theme.checkbox(module.verticalRange() == 0)).expandCellX().right().widget();
            anyHeight.tooltip = "Off: only ores within 48 blocks above or below you are marked.";
            anyHeight.action = () -> module.setVerticalRange(anyHeight.checked ? 0 : 48);

            WTable materials = materialsSection.add(theme.table()).expandX().widget();
            countLabels.clear();
            for (OreCategory category : OreCategory.values()) {
                WLabel name = materials.add(theme.label(category.title)).widget();
                name.color = new Color(0xFF000000 | module.materialRgb(category));

                WLabel count = materials.add(theme.label(Integer.toString(module.materialCount(category)))).expandCellX().right().widget();
                count.tooltip = "How many are marked right now.";
                countLabels.put(category, count);

                WCheckbox enabled = materials.add(theme.checkbox(module.isMaterialEnabled(category))).widget();
                enabled.tooltip = "Mark " + category.title + ".";
                enabled.action = () -> {
                    module.setMaterialEnabled(category, enabled.checked);
                    presetDropdown.set(module.currentPreset());
                    fillNearest(module);
                };
                materials.row();
            }

            // 4. Nearest
            WSection nearestSection = add(theme.section("Nearest ores", true)).expandX().widget();
            nearestTable = nearestSection.add(theme.table()).expandX().widget();
            fillNearest(module);

            WButton refresh = nearestSection.add(theme.button("Refresh list")).expandX().widget();
            refresh.action = this::reload;

            add(theme.label("Tip: in chat, .ores diamond lists the nearest diamonds and .ores filter debris shows only debris.", TEXT_WIDTH)).expandX().widget().color = HINT;
        }

        private static String describeAll() {
            StringBuilder text = new StringBuilder();
            for (OreFilter preset : OreFilter.values()) {
                if (preset == OreFilter.CUSTOM) continue;
                if (!text.isEmpty()) text.append("; ");
                text.append(preset.title).append(" = ").append(describe(preset).toLowerCase(java.util.Locale.ROOT).replace(".", ""));
            }
            return text + ".";
        }

        private static String describe(OreFilter preset) {
            return switch (preset) {
                case ALL -> "Every material.";
                case RARE -> "Diamond, emerald and ancient debris.";
                case VALUABLE -> "Diamond, emerald, gold, lapis, redstone, ancient debris and Nether gold.";
                case METALS -> "Iron, copper, gold and Nether gold.";
                case NETHER -> "Ancient debris, Nether gold and Nether quartz.";
                case DEBRIS -> "Only ancient debris.";
                case GOLD -> "Gold and Nether gold.";
                case DIAMOND -> "Only diamond.";
                case CUSTOM -> "Your own mix, set with the boxes in the list.";
            };
        }

        @Override
        public boolean keyPressed(@NonNull KeyEvent input) {
            // Read the focus before the key is handled: Enter takes it away from the text box.
            enterFromSeedBox = seedBox != null && seedBox.isFocused();
            return super.keyPressed(input);
        }

        @Override
        public void tick() {
            super.tick();
            if (++ticks % 10 != 0) return;

            SeedXray module = Modules.get().get(SeedXray.class);
            refreshStatus(module);
            // A seed found or changed elsewhere replaces the box, so "Set" never sends back an old text.
            if (!seedBox.isFocused() && !module.seedText().equals(shownSeed)) {
                shownSeed = module.seedText();
                seedBox.set(shownSeed);
            }
            for (var entry : countLabels.entrySet()) entry.getValue().set(Integer.toString(module.materialCount(entry.getKey())));
        }

        private void refreshStatus(SeedXray module) {
            if (statusLabel == null) return;

            SeedXray.StatusView view = module.statusView();
            statusLabel.set(view.title());
            statusLabel.color = new Color(0xFF000000 | view.rgb());
            hintLabel.set(view.hint());
        }

        private void fillNearest(SeedXray module) {
            nearestTable.clear();
            List<SeedXray.NearbyOre> ores = module.nearestShown(6);

            if (ores.isEmpty()) {
                nearestTable.add(theme.label(module.isActive() ? "Nothing marked yet." : "Turn Seed XRay on to see predicted ores."));
                return;
            }

            for (SeedXray.NearbyOre ore : ores) {
                WLabel name = nearestTable.add(theme.label(ore.category().title)).widget();
                name.color = new Color(0xFF000000 | module.materialRgb(ore.category()));
                nearestTable.add(theme.label(Math.round(ore.distance()) + " blocks")).expandCellX().right();
                nearestTable.add(theme.label(ore.pos().getX() + " " + ore.pos().getY() + " " + ore.pos().getZ()));
                nearestTable.row();
            }
        }
    }
}
