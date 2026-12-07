/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.gui.VitruxStyle;
import dev.vitrux.client.gui.tabs.Tabs;
import dev.vitrux.client.systems.config.Config;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    /** The grid of the options has five rows of two buttons; Vitrux's two make a sixth. */
    @ModifyArg(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToContents(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private LayoutElement vitrux$addButtons(LayoutElement contents) {
        if (Config.get() != null && contents instanceof GridLayout grid) {
            grid.addChild(Button.builder(Component.literal("Vitrux GUI"), _ -> Tabs.get().getFirst().openScreen(GuiThemes.get())).build(), 5, 0);
            grid.addChild(Button.builder(vitrux$styleLabel(), button -> {
                Config.get().style.set(VitruxStyle.current().next());
                button.setMessage(vitrux$styleLabel());
            }).build(), 5, 1);
        }

        return contents;
    }

    @Unique
    private static Component vitrux$styleLabel() {
        return Component.literal("Theme: " + VitruxStyle.current());
    }
}
