/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.commands.commands.DiscordCommand;
import dev.vitrux.client.gui.VitruxBackdrop;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.utils.network.ViaCompat;
import dev.vitrux.client.utils.player.TitleScreenCredits;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    public TitleScreenMixin(Component title) {
        super(title);
    }

    /** The Discord button takes the free place after the row of icon buttons. */
    @Inject(method = "init", at = @At("TAIL"))
    private void vitrux$addDiscordButton(CallbackInfo ci) {
        // The game version switcher, top right under the credits: ViaFabricPlus speaks the chosen version to the next server
        ViaCompat.applyPending();
        Button version = Button.builder(vitrux$versionLabel(), button -> {
                ViaCompat.switchVersion();
                button.setMessage(vitrux$versionLabel());
                button.setTooltip(Tooltip.create(Component.literal(ViaCompat.switcherHint())));
            })
            .bounds(width - 77, TitleScreenCredits.bottom() + 2, 74, 20)
            .tooltip(Tooltip.create(Component.literal(ViaCompat.switcherHint())))
            .build();
        version.active = ViaCompat.canSwitch();
        addRenderableWidget(version);

        if (!VitruxBackdrop.replacesMenus()) return;

        SpriteIconButton last = null;
        for (GuiEventListener child : children()) {
            if (child instanceof SpriteIconButton icon && (last == null || icon.getX() > last.getX())) last = icon;
        }
        if (last == null) return;

        SpriteIconButton discord = SpriteIconButton.builder(Component.literal("Vitrux Discord"), _ -> DiscordCommand.openInviteOrTell(), true)
            .width(20)
            .sprite(VitruxClient.identifier("discord"), 15, 15)
            .withTootip()
            .build();
        discord.setPosition(last.getX() + last.getWidth() + 4, last.getY());
        addRenderableWidget(discord);
    }

    @Unique
    private static Component vitrux$versionLabel() {
        return Component.literal("Ver. " + ViaCompat.chosenVersion());
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
    private void vitrux$wordmark(LogoRenderer logo, GuiGraphicsExtractor graphics, int screenWidth, float alpha) {
        if (VitruxBackdrop.replacesMenus()) VitruxBackdrop.wordmark(graphics, screenWidth, alpha);
        else logo.extractRenderState(graphics, screenWidth, alpha);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onExtractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
        // Minecraft 26.3 renders startup frames before Minecraft.<init> returns.
        // Vitrux initializes its systems at constructor TAIL; credits become
        // available on the first frame after that normal initialization completes.
        Config config = Config.get();
        if (config != null && config.titleScreenCredits.get()) TitleScreenCredits.render(graphics);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        Config config = Config.get();
        if (config != null && config.titleScreenCredits.get() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (TitleScreenCredits.onClicked(event.x(), event.y())) cir.setReturnValue(true);
        }
    }
}
