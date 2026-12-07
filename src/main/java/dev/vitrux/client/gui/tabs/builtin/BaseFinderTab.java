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
import dev.vitrux.client.gui.widgets.pressable.WButton;
import dev.vitrux.client.gui.widgets.pressable.WCheckbox;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Area;
import dev.vitrux.client.systems.modules.world.basefinder.BaseFinder;
import dev.vitrux.client.utils.render.color.Color;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One page for Base Finder: switch it on, say how far to search and what counts, and look at the possible bases found.
 */
public class BaseFinderTab extends Tab {
    private static final double TEXT_WIDTH = 460;
    private static final double CONTENTS_WIDTH = 230;
    private static final int LISTED = 20;
    private static final Color HINT = new Color(150, 150, 150);
    private static final Color ALERT = new Color(255, 70, 70);

    public BaseFinderTab() {
        super("Base Finder");
    }

    @Override
    public TabScreen createScreen(GuiTheme theme) {
        return new BaseFinderScreen(theme, this);
    }

    @Override
    public boolean isScreen(Screen screen) {
        return screen instanceof BaseFinderScreen;
    }

    private static class BaseFinderScreen extends WindowTabScreen {
        private record Distance(Area area, WLabel label) {
        }

        private final List<Distance> distances = new ArrayList<>();
        private WLabel statusLabel;
        private WLabel leftOutLabel;
        private WTable found;
        private int shownVersion;
        private int ticks;

        public BaseFinderScreen(GuiTheme theme, Tab tab) {
            super(theme, tab);
        }

        @Override
        public void initWidgets() {
            BaseFinder module = Modules.get().get(BaseFinder.class);

            WHorizontalList top = add(theme.horizontalList()).expandX().widget();
            top.add(theme.label("Base Finder", true));
            WCheckbox active = top.add(theme.checkbox(module.isActive())).expandCellX().right().widget();
            active.tooltip = "Turns Base Finder on or off.";
            active.action = () -> {
                if (active.checked != module.isActive()) module.toggle();
                reload();
            };

            statusLabel = add(theme.label("", true)).expandX().widget();
            add(theme.label("Looks for storage, furnaces and beds close together. It only sees the chunks the server sends: it cannot look past the view distance, and a server that hides containers hides them from it too.", TEXT_WIDTH))
                .expandX().widget().color = HINT;

            add(theme.horizontalSeparator("1. How to search")).expandX();

            WHorizontalList radiusRow = add(theme.horizontalList()).expandX().widget();
            radiusRow.add(theme.label("Radius (chunks)"));
            WIntEdit radius = radiusRow.add(theme.intEdit(module.radius.get(), BaseFinder.MIN_RADIUS, BaseFinder.MAX_RADIUS, BaseFinder.MIN_RADIUS, BaseFinder.MAX_RADIUS)).expandX().widget();
            radius.tooltip = "How many chunks around you are searched. One chunk is 16 blocks.";
            radius.action = () -> {
                module.radius.set(radius.get());
                if (radius.get() != module.radius.get()) radius.set(module.radius.get());
            };

            WHorizontalList needsRow = add(theme.horizontalList()).expandX().widget();
            needsRow.add(theme.label("A base needs"));
            WDropdown<BaseFinder.Requirement> needs = needsRow.add(theme.dropdown(module.requirement.get())).expandCellX().right().widget();
            needs.tooltip = "Of the three main groups: storage (chests, barrels, shulker boxes), furnaces and beds.";
            needs.action = () -> module.requirement.set(needs.get());

            WTable options = add(theme.table()).expandX().widget();
            option(options, "Hide villages", module.hideVillages);
            option(options, "Hide other generated structures", module.hideStructures);
            option(options, "Red alert on screen", module.alertOnScreen);
            option(options, "Alert in chat", module.alertChat);

            WSection what = add(theme.section("What counts", true)).expandX().widget();
            WTable kinds = what.add(theme.table()).expandX().widget();
            module.counted().forEach((kind, setting) -> option(kinds, kind.many.substring(0, 1).toUpperCase(Locale.ROOT) + kind.many.substring(1), setting));

            add(theme.horizontalSeparator("2. Possible bases")).expandX();

            found = add(theme.table()).expandX().widget();
            leftOutLabel = add(theme.label("", TEXT_WIDTH)).expandX().widget();
            leftOutLabel.color = HINT;
            fill(module);

            WHorizontalList buttons = add(theme.horizontalList()).expandX().widget();
            WButton here = buttons.add(theme.button("Ignore my position")).expandX().widget();
            here.tooltip = "For your own base: nothing within " + BaseFinder.IGNORE_RANGE + " blocks of where you stand is reported.";
            here.action = module::ignoreHere;

            WButton reset = buttons.add(theme.button("Reset ignored")).expandX().widget();
            reset.tooltip = "Reports ignored places again.";
            reset.action = module::resetIgnored;

            WButton clear = buttons.add(theme.button("Clear results")).expandX().widget();
            clear.tooltip = "Forgets what was found in this dimension and reads the chunks around you again.";
            clear.action = module::clearResults;

            refreshStatus(module);
        }

        private void option(WTable table, String name, Setting<Boolean> setting) {
            table.add(theme.label(name));
            WCheckbox box = table.add(theme.checkbox(setting.get())).expandCellX().right().widget();
            box.tooltip = setting.description;
            box.action = () -> setting.set(box.checked);
            table.row();
        }

        private void fill(BaseFinder module) {
            found.clear();
            distances.clear();
            shownVersion = module.version();

            List<Area> bases = module.bases();
            if (bases.isEmpty()) {
                found.add(theme.label(module.isActive() ? "No possible base found yet." : "Turn Base Finder on to search."));
                return;
            }

            for (Area area : bases.subList(0, Math.min(bases.size(), LISTED))) {
                found.add(theme.label(BaseFinder.coordinates(area.point()))).widget().color = ALERT;
                found.add(theme.label(area.terrain().title));
                WLabel distance = found.add(theme.label(blocks(module, area))).widget();
                distances.add(new Distance(area, distance));
                found.add(theme.label(module.contents(area), CONTENTS_WIDTH)).expandCellX().widget().color = HINT;

                WButton go = found.add(theme.button(BaseFinder.canPath() ? "Goto" : "Copy")).widget();
                go.tooltip = BaseFinder.canPath() ? "Paths to the exact spot." : "Copies the coordinates of the exact spot. Walking there by itself needs Baritone.";
                go.action = () -> module.goTo(area);

                WButton ignore = found.add(theme.button("Ignore")).widget();
                ignore.tooltip = "Never report this place again.";
                ignore.action = () -> module.ignore(area.point());
                found.row();
            }

            if (bases.size() > LISTED) found.add(theme.label((bases.size() - LISTED) + " more, farther away."));
        }

        private static String blocks(BaseFinder module, Area area) {
            return Math.round(module.distanceTo(area)) + " blocks";
        }

        @Override
        public void tick() {
            super.tick();
            if (++ticks % 5 != 0) return;

            BaseFinder module = Modules.get().get(BaseFinder.class);
            refreshStatus(module);
            if (module.version() != shownVersion) fill(module);
            else for (Distance distance : distances) distance.label().set(blocks(module, distance.area()));
        }

        private void refreshStatus(BaseFinder module) {
            if (!module.isActive()) statusLabel.set("Off");
            else if (module.pendingChunks() > 0) statusLabel.set("Reading chunks: " + module.pendingChunks() + " left");
            else statusLabel.set("Watching. Possible bases: " + module.bases().size());

            leftOutLabel.set("Left out: " + module.hiddenVillages() + " in villages, " + module.hiddenStructures() + " in other generated structures, "
                + module.ignoredPlaces() + " ignored.");
        }
    }
}
