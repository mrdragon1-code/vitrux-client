/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vitrux.client.gui.VitruxBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Menu checkboxes in the style. */
@Mixin(Checkbox.class)
public abstract class CheckboxMixin {
    @Redirect(method = "extractContents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void vitrux$styledBox(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color) {
        if (!VitruxBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height, color);
            return;
        }

        Checkbox box = (Checkbox) (Object) this;
        VitruxBackdrop.checkbox(graphics, x, y, width, box.selected(), box.isFocused(), box.active, box.getAlpha());
    }
}
