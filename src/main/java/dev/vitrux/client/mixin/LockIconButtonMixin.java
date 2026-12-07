/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vitrux.client.gui.VitruxBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The difficulty lock in the style. */
@Mixin(LockIconButton.class)
public abstract class LockIconButtonMixin {
    @Redirect(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void vitrux$styledLock(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height) {
        if (!VitruxBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }

        LockIconButton button = (LockIconButton) (Object) this;
        VitruxBackdrop.lock(graphics, x, y, width, height, button.isLocked(), button.isHoveredOrFocused(), button.active, button.getAlpha());
    }
}
