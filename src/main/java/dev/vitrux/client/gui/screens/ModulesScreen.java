/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.screens;

import com.mojang.datafixers.util.Pair;
import dev.vitrux.client.gui.GuiTheme;
import dev.vitrux.client.gui.tabs.TabScreen;
import dev.vitrux.client.gui.tabs.Tabs;
import dev.vitrux.client.gui.utils.Cell;
import dev.vitrux.client.gui.utils.WindowConfig;
import dev.vitrux.client.gui.widgets.WWidget;
import dev.vitrux.client.gui.widgets.containers.WContainer;
import dev.vitrux.client.gui.widgets.containers.WSection;
import dev.vitrux.client.gui.widgets.containers.WVerticalList;
import dev.vitrux.client.gui.widgets.containers.WWindow;
import dev.vitrux.client.gui.widgets.input.WTextBox;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.modules.Category;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.utils.misc.NbtUtils;
import dev.vitrux.client.utils.misc.input.Input;
import dev.vitrux.client.utils.render.DisplayItemUtils;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.Items;
import org.apache.commons.lang3.SystemUtils;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.mojang.blaze3d.platform.InputConstants.*;
import static dev.vitrux.client.utils.Utils.getWindowHeight;
import static dev.vitrux.client.utils.Utils.getWindowWidth;

public class ModulesScreen extends TabScreen {
    private WCategoryController controller;
    private WWindow searchWindow;
    private WTextBox searchTextBox;

    public ModulesScreen(GuiTheme theme) {
        super(theme, Tabs.get().getFirst());
    }

    @Override
    public void initWidgets() {
        controller = add(new WCategoryController()).widget();

        // Help
        if (theme.modulesHelpText()) {
            WVerticalList help = add(theme.verticalList()).pad(4).bottom().widget();
            help.add(theme.label("Left click - Toggle module"));
            help.add(theme.label("Right click - Open module settings"));
        }
    }

    @Override
    protected void init() {
        super.init();
        controller.refresh();
    }

    // Category

    protected WWindow createCategory(WContainer c, Category category, List<Module> moduleList) {
        WWindow w = theme.window(category.name);
        w.id = category.name;
        w.padding = 0;
        w.spacing = 0;

        if (theme.categoryIcons()) {
            w.beforeHeaderInit = wContainer -> wContainer.add(theme.item(category.icon.get())).pad(2);
        }

        c.add(w);
        w.view.scrollOnlyWhenMouseOver = true;
        w.view.hasScrollBar = false;
        w.view.spacing = 0;

        for (Module module : moduleList) {
            w.add(theme.module(module)).expandX();
        }

        return w;
    }

    // Search

    protected void createSearchW(WContainer w, String text) {
        if (!text.isEmpty()) {
            // Titles
            List<Pair<Module, String>> modules = Modules.get().searchTitles(text);

            if (!modules.isEmpty()) {
                WSection section = w.add(theme.section("Modules")).expandX().widget();
                section.spacing = 0;

                int count = 0;
                for (Pair<Module, String> p : modules) {
                    if (count >= Config.get().moduleSearchCount.get() || count >= modules.size()) break;
                    section.add(theme.module(p.getFirst(), p.getSecond())).expandX();
                    count++;
                }
            }

            // Settings
            Set<Module> settings = Modules.get().searchSettingTitles(text);

            if (!settings.isEmpty()) {
                WSection section = w.add(theme.section("Settings")).expandX().widget();
                section.spacing = 0;

                int count = 0;
                for (Module module : settings) {
                    if (count >= Config.get().moduleSearchCount.get() || count >= settings.size()) break;
                    section.add(theme.module(module)).expandX();
                    count++;
                }
            }
        }
    }

    protected WWindow createSearch(WContainer c) {
        WWindow w = theme.window("Search");
        w.id = "search";
        searchWindow = w;

        if (theme.categoryIcons()) {
            w.beforeHeaderInit = wContainer -> wContainer.add(theme.item(DisplayItemUtils.toStack(Items.COMPASS))).pad(2);
        }

        c.add(w);
        w.view.scrollOnlyWhenMouseOver = true;
        w.view.hasScrollBar = false;
        w.view.maxHeight -= 20;

        WVerticalList l = theme.verticalList();

        WTextBox text = w.add(theme.textBox("")).minWidth(140).expandX().widget();
        text.setFocused(true);
        searchTextBox = text;
        text.action = () -> {
            l.clear();
            createSearchW(l, text.get());
        };

        w.add(l).expandX();
        createSearchW(l, text.get());

        return w;
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent input) {
        if (locked) return false;

        boolean ctrl = SystemUtils.IS_OS_MAC
            ? Input.modsMatch(input.modifiers(), MOD_SUPER)
            : Input.modsMatch(input.modifiers(), MOD_CONTROL);

        if (ctrl && input.key() == KEY_F) {
            if (searchWindow != null) searchWindow.setExpanded(true);
            if (searchTextBox != null) {
                searchTextBox.setFocused(true);
                searchTextBox.setCursorMax();
            }

            return true;
        }

        return super.keyPressed(input);
    }

    // Favorites

    protected Cell<WWindow> createFavorites(WContainer c) {
        boolean hasFavorites = Modules.get().getAll().stream().anyMatch(module -> module.favorite);
        if (!hasFavorites) return null;

        WWindow w = theme.window("Favorites");
        w.id = "favorites";
        w.padding = 0;
        w.spacing = 0;

        if (theme.categoryIcons()) {
            w.beforeHeaderInit = wContainer -> wContainer.add(theme.item(DisplayItemUtils.toStack(Items.NETHER_STAR))).pad(2);
        }

        Cell<WWindow> cell = c.add(w);
        w.view.scrollOnlyWhenMouseOver = true;
        w.view.hasScrollBar = false;
        w.view.spacing = 0;

        createFavoritesW(w);
        return cell;
    }

    protected boolean createFavoritesW(WWindow w) {
        List<Module> modules = new ArrayList<>();

        for (Module module : Modules.get().getAll()) {
            if (module.favorite) {
                modules.add(module);
            }
        }

        modules.sort((o1, o2) -> String.CASE_INSENSITIVE_ORDER.compare(o1.name, o2.name));

        for (Module module : modules) {
            w.add(theme.module(module)).expandX();
        }

        return !modules.isEmpty();
    }

    @Override
    public boolean toClipboard() {
        return NbtUtils.toClipboard(Modules.get());
    }

    @Override
    public boolean fromClipboard() {
        return NbtUtils.fromClipboard(Modules.get());
    }

    @Override
    public void reload() {
    }

    // Stuff

    protected class WCategoryController extends WContainer {
        public final List<WWindow> windows = new ArrayList<>();
        private Cell<WWindow> favorites;

        @Override
        public void init() {
            List<Module> moduleList = new ArrayList<>();
            for (Category category : Modules.loopCategories()) {
                for (Module module : Modules.get().getGroup(category)) {
                    if (!Config.get().hiddenModules.get().contains(module)) {
                        moduleList.add(module);
                    }
                }

                // Ensure empty categories are not shown
                if (!moduleList.isEmpty()) {
                    windows.add(createCategory(this, category, moduleList));
                    moduleList.clear();
                }
            }

            windows.add(createSearch(this));

            // The windows open in their columns: a place dragged to lasts until the screen closes, so none ends up over another
            for (WWindow window : windows) {
                if (window.id == null) continue;
                WindowConfig config = theme.getWindowConfig(window.id);
                config.x = -1;
                config.y = -1;
            }

            refresh();
        }

        protected void refresh() {
            if (favorites == null) {
                favorites = createFavorites(this);
                if (favorites != null) windows.add(favorites.widget());
            } else {
                favorites.widget().clear();

                if (!createFavoritesW(favorites.widget())) {
                    remove(favorites);
                    windows.remove(favorites.widget());
                    favorites = null;
                }
            }
        }

        @Override
        protected void onCalculateWidgetPositions() {
            if (cells.isEmpty()) return;

            double pad = theme.scale(4);
            double screenWidth = getWindowWidth();
            double screenHeight = getWindowHeight();

            // The search box has no column of its own: it sits on top of the last one
            List<Cell<?>> columns = new ArrayList<>();
            Cell<?> search = null;
            for (Cell<?> cell : cells) {
                if (cell.widget() == searchWindow) search = cell;
                else columns.add(cell);
            }
            if (columns.isEmpty()) {
                columns.add(search);
                search = null;
            }

            // Every window gets the width of the widest one, so the columns line up
            double columnWidth = 0;
            for (Cell<?> cell : cells) columnWidth = Math.max(columnWidth, cell.widget().width);

            int perRow = Math.max(1, (int) ((screenWidth - pad) / (columnWidth + pad)));
            int rows = (columns.size() + perRow - 1) / perRow;

            // Long lists reach down to the help text at the bottom, or to the screen edge without it; short ones end where they end
            double bottom = theme.modulesHelpText() ? theme.textHeight() * 2 + theme.scale(3) + theme.scale(8) : pad;
            double top = y + pad;
            // Rows share the height, so on a small screen with several rows the last one still shows
            double rowHeight = Math.max(theme.scale(40), (screenHeight - top - bottom - pad * (rows - 1)) / rows);

            double searchHeight = 0;
            if (search != null) {
                // At most half the column, so the list under it keeps room with many results
                fit(search, columnWidth, rowHeight / 2);
                searchHeight = search.widget().height + pad;
            }

            for (int i = 0; i < columns.size(); i++) {
                Cell<?> cell = columns.get(i);
                int row = i / perRow;
                int inRow = Math.min(perRow, columns.size() - row * perRow);
                double left = Math.max(0, Math.round((screenWidth - (inRow * columnWidth + (inRow - 1) * pad)) / 2));
                double cellX = left + (i % perRow) * (columnWidth + pad);
                double cellY = Math.round(top + row * (rowHeight + pad));
                boolean underSearch = search != null && i == columns.size() - 1;

                if (underSearch) {
                    place(search, cellX, cellY);
                    cellY += searchHeight;
                }

                fit(cell, columnWidth, rowHeight - (underSearch ? searchHeight : 0));
                place(cell, cellX, cellY);
            }
        }

        /** Sizes a window to the column width, with its list scrolling past the given height. */
        private void fit(Cell<?> cell, double width, double height) {
            WWidget widget = cell.widget();
            if (widget instanceof WWindow window) {
                double chrome = window.height - window.view.height;
                double maxHeight = Math.max(theme.scale(40), height - chrome);
                // The size pass already used this height unless the screen or the rows changed
                if (maxHeight != window.view.maxHeight) {
                    window.view.maxHeight = maxHeight;
                    window.calculateSize();
                }
            }
            widget.width = width;
        }

        private void place(Cell<?> cell, double cellX, double cellY) {
            cell.x = cellX;
            cell.y = cellY;
            cell.width = cell.widget().width;
            cell.height = cell.widget().height;
            cell.alignWidget();
        }
    }
}
