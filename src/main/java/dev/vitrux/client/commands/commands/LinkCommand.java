/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.commands.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.vitrux.client.commands.Command;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.network.DiscordLink;
import dev.vitrux.client.utils.render.VitruxToast;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;

import static dev.vitrux.client.VitruxClient.mc;

/** Links this Minecraft account to a Discord account, with a code from /link of the Vitrux Discord bot. */
public class LinkCommand extends Command {
    /** What a press on Yes does, said before it happens. */
    private static final String CONSENT = "Vitrux will tell Mojang's session server that this account joins a server named by the code, "
        + "as any server join does. Your login stays in this game: nothing goes to Vitrux or Discord. For the next 30 seconds "
        + "the Vitrux Discord bot can then ask Mojang which account did it, and links it to the Discord account that asked "
        + "for the code. Only say yes to a code you got yourself from /link, never one someone sent you.";

    public LinkCommand() {
        super("link", "Links this Minecraft account to your Discord account, with the code from /link in the Vitrux Discord.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(_ -> {
            info("In the Vitrux Discord, use /link with your Minecraft name, then type .link and the code it gives you here.");
            return SINGLE_SUCCESS;
        });

        builder.then(argument("code", StringArgumentType.word()).executes(context -> {
            String code = DiscordLink.normalize(context.getArgument("code", String.class));
            if (!DiscordLink.isCode(code)) {
                error("That is not a link code. It has 8 letters and digits; use /link in the Vitrux Discord to get one.");
                return SINGLE_SUCCESS;
            }

            String name = mc.getUser().getName();
            Utils.screenToOpen = new ConfirmScreen(yes -> {
                mc.gui.setScreen(null);
                if (yes) prove(code);
            }, Component.literal("Link " + name + " to Discord?"), Component.literal(CONSENT));
            return SINGLE_SUCCESS;
        }));
    }

    private void prove(String code) {
        DiscordLink.prove(code, problem -> {
            String text = problem == null
                ? "Done. Now press Verify in Discord within 30 seconds."
                : problem;
            mc.gui.toastManager().addToast(new VitruxToast.Builder("Discord link").text(text).build());
            if (mc.player == null) return;
            if (problem == null) info("%s", text);
            else error("%s", text);
        });
    }
}
