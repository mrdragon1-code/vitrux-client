/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vitrux.client.gui.VitruxBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Menu sliders in the style: the first sprite drawn is the track, the second the handle. */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))
    private void vitrux$styledTrack(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color) {
        if (!VitruxBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height, color);
            return;
        }

        AbstractSliderButton slider = (AbstractSliderButton) (Object) this;
        VitruxBackdrop.frame(graphics, x, y, width, height, slider.isHoveredOrFocused(), slider.active, slider.getAlpha());
    }

    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 1))
    private void vitrux$styledHandle(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height, int color) {
        if (!VitruxBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height, color);
            return;
        }

        AbstractSliderButton slider = (AbstractSliderButton) (Object) this;
        VitruxBackdrop.handle(graphics, x, y, width, height, slider.isHoveredOrFocused(), slider.active, slider.getAlpha());
    }
}
