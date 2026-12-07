/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import dev.vitrux.client.gui.VitruxBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void vitrux$styledButton(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!VitruxBackdrop.replacesMenus()) return;

        AbstractButton button = (AbstractButton) (Object) this;
        VitruxBackdrop.button(graphics, button.getX(), button.getY(), button.getWidth(), button.getHeight(), button.isHoveredOrFocused(), button.active, button.getAlpha());
        ci.cancel();
    }
}
