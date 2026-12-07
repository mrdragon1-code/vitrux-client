/*
 * This file is part of the Vexora Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vexora Client contributors. Licensed under GPL-3.0.
 */

package dev.vexora.client.utils;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vexora.client.gui.GuiThemes;
import dev.vexora.client.gui.VexoraStyle;
import dev.vexora.client.gui.WidgetScreen;
import dev.vexora.client.gui.tabs.Tabs;
import dev.vexora.client.gui.themes.vexora.VexoraGuiTheme;
import dev.vexora.client.gui.themes.vexora.widgets.WVexoraModule;
import dev.vexora.client.gui.utils.WindowConfig;
import dev.vexora.client.gui.widgets.WWidget;
import dev.vexora.client.gui.widgets.containers.WContainer;
import dev.vexora.client.gui.widgets.containers.WWindow;
import dev.vexora.client.gui.widgets.input.WDropdown;
import dev.vexora.client.gui.widgets.input.WTextBox;
import dev.vexora.client.mixin.MinecraftAccessor;
import dev.vexora.client.systems.config.Config;
import dev.vexora.client.systems.modules.Categories;
import dev.vexora.client.systems.modules.Module;
import dev.vexora.client.systems.modules.Modules;
import dev.vexora.client.systems.modules.misc.BetterBeacons;
import dev.vexora.client.systems.modules.movement.Flight;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static dev.vexora.client.VexoraClient.mc;

/**
 * The part of the self test that uses the GUI as a player does: the entrance of the windows, a switch, the settings of a
 * module, the search, scrolling, dragging and folding a window, and the frame rate with and without all of it.
 */
final class GuiCheck {
    /** Slow enough for the screenshots to catch the animations half way. */
    private static final double SLOW = 0.25;

    private final VexoraSelfTest test;
    private final Module switched = Modules.get().get(BetterBeacons.class);
    private final Module opened = Modules.get().get(Flight.class);
    private final boolean wasSwitched = switched.isActive();

    private final boolean vsync = mc.options.enableVsync().get();
    private final int frameLimit = mc.options.framerateLimit().get();
    private final InactivityFpsLimit inactivity = mc.options.inactivityFpsLimit().get();

    private @Nullable VexoraGuiTheme theme;
    private boolean animations;
    private double speed;
    private @Nullable WindowConfig dragged;
    private double draggedX, draggedY;
    private boolean draggedExpanded;

    private @Nullable WidgetScreen modules;
    private int step;
    private int ticks;
    private boolean before;
    private double mark;
    private int fps;

    GuiCheck(VexoraSelfTest test) {
        this.test = test;
    }

    /** One tick of the check; true once it is over. */
    boolean tick() {
        ticks++;

        switch (step) {
            case 0 -> prepare();
            case 1 -> entrance();
            case 2 -> switchModule();
            case 3 -> settings();
            case 4 -> search();
            case 5 -> scroll();
            case 6 -> drag();
            case 7 -> fold();
            case 8 -> frameRate("without the GUI", this::closeScreen, this::openModules);
            case 9 -> frameRate("with the GUI open, animations and petals on", null, () -> {
                theme.animations.set(false);
                closeScreen();
                openModules();
            });
            case 10 -> frameRate("with the GUI open, animations off", null, () -> {
                closeScreen();
                openModules();
            });
            case 11 -> withoutAnimations();
            default -> {
                restore();
                return true;
            }
        }

        return false;
    }

    private void next() {
        step++;
        ticks = 0;
    }

    private void prepare() {
        if (ticks == 1) {
            GuiThemes.select("Vexora");
            Config.get().style.set(VexoraStyle.Sakura);
            theme = (VexoraGuiTheme) GuiThemes.get();
            animations = theme.animations.get();
            speed = theme.animationSpeed.get();
            theme.animations.set(true);
            theme.animationSpeed.set(SLOW);

            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(260);
            mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
            mc.getWindow().setWindowed(1600, 900);
            mc.options.guiScale().set(2);
            mc.resizeGui();
        }

        if (ticks == 40) {
            openModules();
            next();
        }
    }

    /** The windows come in one after the other, and what does not show yet takes no clicks. */
    private void entrance() {
        if (ticks == 3) {
            before = switched.isActive();
            click(row(switched), InputConstants.MOUSE_BUTTON_LEFT);
            test.log("gui: click on a row of a window that has not entered yet -> " + (switched.isActive() == before ? "IGNORED" : "TOOK EFFECT (WRONG)"));
            test.shoot("anim-entrance-1");
        }
        if (ticks == 12) {
            test.take();
            test.shoot("anim-entrance-2");
        }
        if (ticks == 80) {
            test.take();
            next();
        }
    }

    private void switchModule() {
        if (ticks == 1 && switched.isActive()) click(row(switched), InputConstants.MOUSE_BUTTON_LEFT);
        if (ticks == 30) {
            click(row(switched), InputConstants.MOUSE_BUTTON_LEFT);
            test.log("gui: left click on a row after the entrance -> " + (switched.isActive() ? "SWITCHED ON" : "NOTHING (WRONG)"));
        }
        if (ticks == 35) test.shoot("anim-switch-petals");
        if (ticks == 90) {
            test.take();
            test.shoot("gui-switch-on");
        }
        if (ticks == 100) {
            test.take();
            click(row(switched), InputConstants.MOUSE_BUTTON_LEFT);
            test.log("gui: second click on the row -> " + (switched.isActive() ? "STILL ON (WRONG)" : "SWITCHED OFF"));
            next();
        }
    }

    private void settings() {
        if (ticks == 1) {
            click(row(opened), InputConstants.MOUSE_BUTTON_RIGHT);
            test.log("gui: right click on a row -> " + (mc.gui.screen() != modules ? "SETTINGS OPENED" : "NOTHING (WRONG)"));
        }
        if (ticks == 60) test.shoot("gui-module-settings");
        if (ticks == 70) {
            test.take();
            WWidget dropdown = first(widget -> widget instanceof WDropdown<?>);
            if (dropdown == null) test.log("gui: no dropdown in the settings of " + opened.name);
            else click(dropdown, InputConstants.MOUSE_BUTTON_LEFT);
        }
        if (ticks == 73) test.shoot("anim-dropdown");
        if (ticks == 100) {
            test.take();
            test.shoot("gui-dropdown");
        }
        if (ticks == 110) {
            test.take();
            screen().onClose();
        }
        if (ticks == 120) {
            test.log("gui: closing the settings -> " + (mc.gui.screen() == modules ? "BACK TO THE MODULES" : "ELSEWHERE (WRONG): " + mc.gui.screen()));
        }
        if (ticks == 180) next();
    }

    private void search() {
        if (ticks == 1) {
            WWidget box = first(widget -> widget instanceof WTextBox);
            click(box, InputConstants.MOUSE_BUTTON_LEFT);
            before = rows(opened).size() == 1;
            for (char c : "flig".toCharArray()) screen().charTyped(new CharacterEvent(c));
        }
        if (ticks == 30) {
            test.log("gui: typing in the search adds the module found -> " + (before && rows(opened).size() == 2 ? "FOUND" : "WRONG, rows=" + rows(opened).size()));
            test.shoot("gui-search");
        }
        if (ticks == 40) {
            test.take();
            WTextBox box = (WTextBox) first(widget -> widget instanceof WTextBox);
            box.set("");
            box.action.run();
            next();
        }
    }

    private void scroll() {
        if (ticks == 10) {
            WWidget row = rows(Categories.Combat.name).getFirst();
            mark = row.y;
            WWindow window = window(Categories.Combat.name);
            move(window.x + window.width / 2, window.y + window.height / 2);
            screen().mouseScrolled(0, 0, 0, -4);
        }
        if (ticks == 40) {
            double moved = mark - rows(Categories.Combat.name).getFirst().y;
            test.log("gui: scrolling a window moves its rows by " + (int) moved + " px -> " + (moved > 0 ? "SCROLLS" : "DOES NOT SCROLL (fine only if the list fits the window)"));
            test.shoot("gui-scrolled");
        }
        if (ticks == 50) {
            test.take();
            screen().mouseScrolled(0, 0, 0, 40);
        }
        if (ticks == 80) next();
    }

    private void drag() {
        WWindow window = window(Categories.Combat.name);

        if (ticks == 1) {
            dragged = theme.getWindowConfig(Categories.Combat.name);
            draggedX = dragged.x;
            draggedY = dragged.y;
            draggedExpanded = dragged.expanded;

            double x = window.x, y = window.y;
            dragHeader(window, 120, 60);
            test.log("gui: dragging a header by 120, 60 moved the window by " + (int) (window.x - x) + ", " + (int) (window.y - y)
                + ", still unfolded=" + dragged.expanded);
        }
        if (ticks == 10) test.shoot("gui-dragged");
        if (ticks == 20) {
            test.take();
            dragHeader(window, -120, -60);
            next();
        }
    }

    private void fold() {
        if (ticks == 1) {
            clickHeader(window(Categories.Combat.name));
            test.log("gui: click on a header -> " + (dragged.expanded ? "STILL OPEN (WRONG)" : "FOLDS"));
        }
        if (ticks == 5) test.shoot("anim-fold");
        if (ticks == 40) {
            test.take();
            clickHeader(window(Categories.Combat.name));
            test.log("gui: click on the folded header -> " + (dragged.expanded ? "UNFOLDS" : "STILL FOLDED (WRONG)"));
        }
        if (ticks == 80) {
            theme.animationSpeed.set(1.0);
            closeScreen();
            next();
        }
    }

    /** Averages the frame rate over a few seconds, after a pause that lets it settle, then moves on. */
    private void frameRate(String what, @Nullable Runnable start, Runnable end) {
        if (ticks == 1) {
            fps = 0;
            if (start != null) start.run();
        }
        if (ticks > 60 && ticks % 20 == 0) fps += MinecraftAccessor.vexora$getFps();
        if (ticks == 160) {
            test.log("gui: frame rate " + what + " = " + fps / 5);
            end.run();
            next();
        }
    }

    private void withoutAnimations() {
        if (ticks == 3) {
            before = switched.isActive();
            click(row(switched), InputConstants.MOUSE_BUTTON_LEFT);
            test.log("gui: animations off, click right after opening -> " + (switched.isActive() != before ? "TAKES EFFECT AT ONCE" : "IGNORED (WRONG)"));
            test.shoot("gui-no-animations");
        }
        if (ticks == 30) {
            test.take();
            closeScreen();
            next();
        }
    }

    /** Puts back everything the check changed; safe to call twice. */
    void restore() {
        if (theme == null) return;

        if (switched.isActive() != wasSwitched) switched.toggle();
        theme.animations.set(animations);
        theme.animationSpeed.set(speed);
        if (dragged != null) {
            dragged.x = draggedX;
            dragged.y = draggedY;
            dragged.expanded = draggedExpanded;
        }
        mc.options.enableVsync().set(vsync);
        mc.options.framerateLimit().set(frameLimit);
        mc.options.inactivityFpsLimit().set(inactivity);
        theme = null;
    }

    private void openModules() {
        Tabs.get().getFirst().openScreen(theme);
        modules = screen();
    }

    private void closeScreen() {
        mc.gui.setScreen(null);
    }

    private WidgetScreen screen() {
        if (mc.gui.screen() instanceof WidgetScreen screen) return screen;
        throw new IllegalStateException("no GUI screen open in step " + step + ": " + mc.gui.screen());
    }

    private List<WWidget> all(Predicate<WWidget> wanted) {
        List<WWidget> found = new ArrayList<>();
        screen().loopWidgets(widget -> {
            if (wanted.test(widget)) found.add(widget);
        });
        return found;
    }

    private @Nullable WWidget first(Predicate<WWidget> wanted) {
        List<WWidget> found = all(wanted);
        return found.isEmpty() ? null : found.getFirst();
    }

    /** The rows of a module: one in its category, and another while the search shows it. */
    private List<WWidget> rows(Module module) {
        return all(widget -> widget instanceof WVexoraModule && module.description.equals(widget.tooltip));
    }

    private WWidget row(Module module) {
        return rows(module).getFirst();
    }

    private WWindow window(String id) {
        return (WWindow) all(widget -> widget instanceof WWindow window && id.equals(window.id)).getFirst();
    }

    private List<WWidget> rows(String category) {
        List<WWidget> found = new ArrayList<>();
        collect(window(category), found);
        return found;
    }

    private void collect(WWidget widget, List<WWidget> rows) {
        if (widget instanceof WVexoraModule) rows.add(widget);
        if (widget instanceof WContainer container) {
            for (var cell : container.cells) collect(cell.widget(), rows);
        }
    }

    /** Moves the mouse to a point given in the pixels of the widgets. */
    private void move(double x, double y) {
        double scale = mc.getWindow().getGuiScale();
        // Twice: a list passes the movement on to its rows only once it knows the mouse is over it, as after any real movement
        screen().mouseMoved(x / scale, y / scale);
        screen().mouseMoved(x / scale, y / scale);
    }

    private static MouseButtonEvent event(double x, double y, int button) {
        double scale = mc.getWindow().getGuiScale();
        return new MouseButtonEvent(x / scale, y / scale, new MouseButtonInfo(button, 0));
    }

    private void click(double x, double y, int button) {
        move(x, y);
        WidgetScreen screen = screen();
        screen.mouseClicked(event(x, y, button), false);
        screen.mouseReleased(event(x, y, button));
    }

    private void click(WWidget widget, int button) {
        click(widget.x + widget.width / 2, widget.y + widget.height / 2, button);
    }

    private static WWidget header(WWindow window) {
        return window.cells.getFirst().widget();
    }

    private void clickHeader(WWindow window) {
        WWidget header = header(window);
        click(header.x + header.width / 4, header.y + header.height / 2, InputConstants.MOUSE_BUTTON_LEFT);
    }

    private void dragHeader(WWindow window, double dx, double dy) {
        WWidget header = header(window);
        double x = header.x + header.width / 4, y = header.y + header.height / 2;

        move(x, y);
        screen().mouseClicked(event(x, y, InputConstants.MOUSE_BUTTON_LEFT), false);
        move(x + dx, y + dy);
        screen().mouseReleased(event(x + dx, y + dy, InputConstants.MOUSE_BUTTON_LEFT));
    }
}
