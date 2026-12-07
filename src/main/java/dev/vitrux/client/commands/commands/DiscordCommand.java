/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.commands.commands;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vitrux.client.commands.Command;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.utils.render.VitruxToast;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import org.jspecify.annotations.Nullable;

import java.net.URI;

import static dev.vitrux.client.VitruxClient.mc;

/** Opens the Vitrux Discord server. The invite link is a setting (Config tab, "discord-invite"). */
public class DiscordCommand extends Command {
    public DiscordCommand() {
        super("discord", "Opens the Vitrux Discord server.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            String problem = openInvite();
            if (problem != null) warning("%s", problem);
            return SINGLE_SUCCESS;
        });
    }

    /** For the buttons outside a world, where there is no chat to answer in. */
    public static void openInviteOrTell() {
        String problem = openInvite();
        if (problem != null) mc.gui.toastManager().addToast(new VitruxToast.Builder("Discord").text(problem).build());
    }

    /**
     * Opens the invite link of the Config tab in the browser.
     *
     * @return what is wrong with the link, or {@code null} if it was opened
     */
    public static @Nullable String openInvite() {
        String invite = Config.get().discordInvite.get().trim();
        if (invite.isEmpty()) return "The Discord invite is not set. Put it in the Config tab, setting \"discord-invite\".";

        try {
            URI uri = URI.create(invite);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equals("https") || scheme.equals("http"))) return "The Discord invite must be an http or https link.";

            Blaze3D.openUri(uri);
            return null;
        } catch (IllegalArgumentException e) {
            return "The Discord invite is not a valid link.";
        }
    }
}
