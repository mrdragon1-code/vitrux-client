/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.vitrux.client.gui.VitruxBackdrop;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The tabs at the top of menus, such as the ones of world creation, in the style. */
@Mixin(targets = "net.minecraft.client.gui.components.tabs.MenuTabBar$MenuTabButton")
public abstract class MenuTabButtonMixin {
    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void vitrux$styledTab(GuiGraphicsExtractor graphics, RenderPipeline pipeline, Identifier sprite, int x, int y, int width, int height) {
        if (!VitruxBackdrop.replacesMenus()) {
            graphics.blitSprite(pipeline, sprite, x, y, width, height);
            return;
        }

        TabButton tab = (TabButton) (Object) this;
        VitruxBackdrop.tab(graphics, x, y, width, height, tab.isSelected(), tab.isHoveredOrFocused(), tab.active, tab.getAlpha());
    }
}
