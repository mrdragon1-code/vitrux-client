/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.gui.widgets;

import dev.vitrux.client.renderer.Renderer2D;
import dev.vitrux.client.commands.commands.DiscordCommand;
import dev.vitrux.client.utils.network.ViaCompat;
import dev.vitrux.client.gui.renderer.GuiRenderer;
import dev.vitrux.client.gui.tabs.Tab;
import dev.vitrux.client.gui.tabs.TabScreen;
import dev.vitrux.client.gui.tabs.Tabs;
import dev.vitrux.client.gui.widgets.containers.WHorizontalList;
import dev.vitrux.client.gui.widgets.pressable.WPressable;
import dev.vitrux.client.utils.render.color.Color;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.sdl.SDLMouse;

import static dev.vitrux.client.VitruxClient.mc;

public abstract class WTopBar extends WHorizontalList {
    protected abstract Color getButtonColor(boolean pressed, boolean hovered);

    protected abstract Color getNameColor();

    public WTopBar() {
        spacing = 0;
    }

    @Override
    public void init() {
        add(new WLogo());

        for (Tab tab : Tabs.get()) {
            add(new WTopBarButton(tab));
        }

        WVersionButton version = add(new WVersionButton()).widget();
        version.tooltip = ViaCompat.switcherHint();
        add(new WDiscordButton()).widget().tooltip = "Join the Vitrux Discord server.";
    }

    @Override
    protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
        double radius = theme.scale(theme.cornerRadius());

        renderer.newLayer();
        renderer.shadow(x, y, width, height, radius, Renderer2D.ALL);
        renderer.roundedQuad(x, y, width, height, radius, Renderer2D.ALL, getButtonColor(false, false));
    }

    /** A button of the bar lights up inside it, clear of its edge. */
    private void highlight(GuiRenderer renderer, WWidget button, boolean pressed, boolean hovered) {
        if (!pressed && !hovered) return;

        double inset = theme.scale(2);
        renderer.roundedQuad(button.x + inset, button.y + inset, button.width - inset * 2, button.height - inset * 2,
            theme.scale(theme.cornerRadius() * 2 / 3), Renderer2D.ALL, getButtonColor(pressed, hovered));
    }

    /** The Vitrux mark at the start of the bar, square and as tall as the tab buttons. */
    protected class WLogo extends WWidget {
        @Override
        protected void onCalculateSize() {
            double size = pad() + theme.textHeight() + pad();
            width = size;
            height = size;
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double inset = pad() * 0.5;
            renderer.quad(x + inset, y + inset, width - inset * 2, height - inset * 2, GuiRenderer.VITRUX, getNameColor());
        }
    }

    /** The game version spoken to servers: a click switches it, through ViaFabricPlus. */
    protected class WVersionButton extends WPressable {
        private String label = ViaCompat.chosenVersion();

        @Override
        protected void onCalculateSize() {
            double pad = pad();
            width = pad + theme.textWidth(label) + pad;
            height = pad + theme.textHeight() + pad;
        }

        @Override
        protected void onPressed(int button) {
            if (!ViaCompat.canSwitch()) return;
            label = ViaCompat.switchVersion();
            tooltip = ViaCompat.switcherHint();
            invalidate();
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            String chosen = ViaCompat.chosenVersion();
            if (!chosen.equals(label)) {
                label = chosen;
                tooltip = ViaCompat.switcherHint();
                invalidate();
            }
            double pad = pad();
            highlight(renderer, this, pressed, mouseOver);
            renderer.text(label, x + pad, y + pad, getNameColor(), false);
        }
    }

    /** The Discord mark at the end of the bar: opens the server invite in the browser. */
    protected class WDiscordButton extends WPressable {
        @Override
        protected void onCalculateSize() {
            double size = pad() + theme.textHeight() + pad();
            width = size;
            height = size;
        }

        @Override
        protected void onPressed(int button) {
            DiscordCommand.openInviteOrTell();
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double inset = pad() * 0.5;
            highlight(renderer, this, pressed, mouseOver);
            renderer.quad(x + inset, y + inset, width - inset * 2, height - inset * 2, GuiRenderer.DISCORD, getNameColor());
        }
    }

    protected class WTopBarButton extends WPressable {
        private final Tab tab;

        public WTopBarButton(Tab tab) {
            this.tab = tab;
        }

        @Override
        protected void onCalculateSize() {
            double pad = pad();

            width = pad + theme.textWidth(tab.name) + pad;
            height = pad + theme.textHeight() + pad;
        }

        @Override
        protected void onPressed(int button) {
            Screen screen = mc.gui.screen();

            if (!(screen instanceof TabScreen tabScreen) || tabScreen.tab != tab) {
                double mouseX = mc.mouseHandler.xpos();
                double mouseY = mc.mouseHandler.ypos();

                tab.openScreen(theme);
                SDLMouse.SDL_WarpMouseInWindow(mc.getWindow().handle(), (float) mouseX, (float) mouseY);
            }
        }

        @Override
        protected void onRender(GuiRenderer renderer, double mouseX, double mouseY, double delta) {
            double pad = pad();
            highlight(renderer, this, pressed || (mc.gui.screen() instanceof TabScreen tabScreen && tabScreen.tab == tab), mouseOver);
            renderer.text(tab.name, x + pad, y + pad, getNameColor(), false);
        }
    }
}
