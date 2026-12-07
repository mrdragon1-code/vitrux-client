/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vexora.client.utils.render;

import dev.vexora.client.gui.VexoraBackdrop;
import dev.vexora.client.gui.VexoraStyle;
import dev.vexora.client.utils.render.color.Color;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import static dev.vexora.client.VexoraClient.mc;

public class VexoraToast implements Toast {
    private static final int TEXT_COLOR = Color.fromRGBA(220, 220, 220, 255);
    private static final long DEFAULT_DURATION = 6000;
    private static final SimpleSoundInstance DEFAULT_SOUND = SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f, 1);

    // Toast fields
    private final @NonNull Component title;
    private final @Nullable Component text;
    private final @Nullable ItemStack icon;
    private final @Nullable SimpleSoundInstance customSound;
    private final long duration;
    private final int titleColor;

    // State variables
    private boolean playedSound;
    private long start = -1;
    private Visibility visibility = Visibility.HIDE;

    private VexoraToast(Builder builder) {
        this.title = builder.title;
        this.text = builder.text;
        this.icon = builder.icon;
        this.customSound = builder.customSound;
        this.duration = builder.duration;
        this.titleColor = ARGB.opaque(VexoraStyle.current().line);
    }

    public static class Builder {
        private final @NonNull Component title;
        private @Nullable Component text;
        private @Nullable ItemStack icon;
        private @Nullable SimpleSoundInstance customSound = DEFAULT_SOUND;
        private long duration = DEFAULT_DURATION;

        public Builder(@NonNull String title) {
            this.title = Component.literal(title).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(VexoraStyle.current().line)));
        }

        public Builder text(@Nullable String text) {
            this.text = text != null && !text.trim().isEmpty() ?
                Component.literal(text).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(TEXT_COLOR))) :
                null;
            return this;
        }

        public Builder icon(@Nullable Item item) {
            this.icon = item != null ? DisplayItemUtils.toStack(item) : null;
            return this;
        }

        public Builder sound(@Nullable SimpleSoundInstance sound) {
            this.customSound = sound;
            return this;
        }

        public Builder duration(long duration) {
            this.duration = Math.max(0, duration);
            return this;
        }

        public VexoraToast build() {
            return new VexoraToast(this);
        }
    }

    @Override
    public @NonNull Visibility getWantedVisibility() {
        return this.visibility;
    }

    @Override
    public void update(@NonNull ToastManager manager, long time) {
        if (start == -1) start = time;

        visibility = time - start >= duration ? Visibility.HIDE : Visibility.SHOW;

        if (!playedSound) {
            mc.getSoundManager().play(customSound);
            playedSound = true;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, @NonNull Font font, long fullyVisibleForMs) {
        VexoraBackdrop.panel(graphics, 0, 0, width(), height());

        int textX = icon != null ? 28 : 12;
        int titleY = 12;

        if (text != null) {
            graphics.text(font, text, textX, 18, TEXT_COLOR, false);
            titleY = 7;
        }

        graphics.text(font, title, textX, titleY, titleColor, false);

        if (icon != null) graphics.item(icon, 8, 8);
    }
}
