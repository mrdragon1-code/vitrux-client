/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.misc;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.Blaze3D;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.gui.GuiTheme;
import dev.vitrux.client.gui.WidgetScreen;
import dev.vitrux.client.gui.utils.StarscriptTextBoxRenderer;
import dev.vitrux.client.gui.widgets.WWidget;
import dev.vitrux.client.gui.widgets.pressable.WButton;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.settings.SettingGroup;
import dev.vitrux.client.settings.StringSetting;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.misc.VitruxStarscript;
import dev.vitrux.client.utils.network.DiscordIpc;
import dev.vitrux.client.utils.render.VitruxToast;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.jspecify.annotations.Nullable;
import org.meteordev.starscript.Script;

import java.io.IOException;
import java.net.URI;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * Discord Rich Presence under Vitrux's own name. Discord takes the name from a Discord application: the default is
 * Vitrux's, never another project's. Nothing about the player or the server is sent unless it is written into the two
 * lines.
 */
public class DiscordPresence extends Module {
    private static final String PORTAL = "https://discord.com/developers/applications";
    /** The ID of the Discord application "Vitrux Client". It is public, and no secret goes with it. */
    private static final String VITRUX_APPLICATION = "1578461453114146901";
    private static final String VITRUX_PICTURE = "https://raw.githubusercontent.com/mrdragon1-code/vitrux-client/master/tools/discord/vitrux-night-teal.png";
    private static final int POLL_TICKS = 20;
    private static final int RETRY_TICKS = 600;
    // In polls. Discord accepts only a few changes every twenty seconds, and a closed Discord only shows on a write.
    private static final int CHANGE_POLLS = 5, REPEAT_POLLS = 30, ANSWER_POLLS = 30;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<String> applicationId = sgGeneral.add(new StringSetting.Builder()
        .name("application-id")
        .description("ID of the Discord application whose name Discord shows. The default is Vitrux's own. Switch the module off and on after changing it.")
        .defaultValue(VITRUX_APPLICATION)
        .build()
    );

    private final Setting<String> imageKey = sgGeneral.add(new StringSetting.Builder()
        .name("image-key")
        .description("Picture of the activity: an https address, or the name of an art asset uploaded to the application.")
        .defaultValue(VITRUX_PICTURE)
        .build()
    );

    private final Setting<String> firstLine = sgGeneral.add(new StringSetting.Builder()
        .name("line-1")
        .description("First line while in a world.")
        .defaultValue("Minecraft {mc_version}")
        .renderer(StarscriptTextBoxRenderer.class)
        .onChanged(_ -> compile())
        .build()
    );

    private final Setting<String> secondLine = sgGeneral.add(new StringSetting.Builder()
        .name("line-2")
        .description("Second line while in a world. Variables such as {server} or {player} show that to everyone who sees your activity.")
        .defaultValue("In game")
        .renderer(StarscriptTextBoxRenderer.class)
        .onChanged(_ -> compile())
        .build()
    );

    private @Nullable DiscordIpc discord;
    private Script firstScript, secondScript;
    private @Nullable String sent;
    private int ticks, polls, unanswered;
    private long startedAt;
    private boolean reportedMissing;

    public DiscordPresence() {
        super(Categories.Misc, "discord-presence", "Shows Vitrux Client, with its icon, as your activity on Discord.");

        runInMainMenu = true;
    }

    @Override
    public void onActivate() {
        if (parseId() <= 0) {
            fail("application-id is not the ID of a Discord application. Reset the setting to use Vitrux's.");
            return;
        }

        compile();
        startedAt = System.currentTimeMillis() / 1000L;
        reportedMissing = false;
        ticks = 0;
    }

    @Override
    public void onDeactivate() {
        disconnect();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (--ticks > 0) return;
        ticks = POLL_TICKS;

        if (discord == null && !connect()) {
            ticks = RETRY_TICKS;
            return;
        }

        try {
            String refusal = discord.poll();
            if (refusal != null) {
                fail("Discord refused: " + refusal);
            } else if (discord.isReady()) {
                update();
            } else if (++unanswered >= ANSWER_POLLS) {
                // A Discord that closed before answering looks just like a slow one: start over
                disconnect();
                ticks = RETRY_TICKS;
            }
        } catch (IOException e) {
            VitruxClient.LOG.info("Discord Presence lost Discord: {}", e.getMessage());
            disconnect();
            ticks = RETRY_TICKS;
        }
    }

    private boolean connect() {
        discord = DiscordIpc.connect(parseId());

        if (discord == null) {
            if (!reportedMissing) report("Discord was not found. Trying again every 30 seconds.");
            reportedMissing = true;
            return false;
        }

        reportedMissing = false;
        unanswered = 0;
        return true;
    }

    private void disconnect() {
        if (discord != null) discord.close();
        discord = null;
        sent = null;
    }

    private void update() throws IOException {
        boolean inWorld = Utils.canUpdate();
        String details = inWorld ? line(firstScript) : "Minecraft " + SharedConstants.getCurrentVersion().name();
        String state = inWorld ? line(secondScript) : menuState();
        JsonObject activity = activity(details, state);
        String text = activity.toString();

        polls++;
        if (sent != null && polls < (text.equals(sent) ? REPEAT_POLLS : CHANGE_POLLS)) return;

        discord.setActivity(activity);
        sent = text;
        polls = 0;
    }

    private JsonObject activity(@Nullable String details, @Nullable String state) {
        JsonObject activity = new JsonObject();
        if (details != null) activity.addProperty("details", details);
        if (state != null) activity.addProperty("state", state);

        JsonObject timestamps = new JsonObject();
        timestamps.addProperty("start", startedAt);
        activity.add("timestamps", timestamps);

        String key = imageKey.get().trim();
        if (!key.isEmpty()) {
            JsonObject assets = new JsonObject();
            assets.addProperty("large_image", key);
            assets.addProperty("large_text", VitruxClient.NAME + " " + VitruxClient.VERSION);
            activity.add("assets", assets);
        }

        return activity;
    }

    private String menuState() {
        Screen screen = mc.gui.screen();
        if (screen instanceof WidgetScreen) return "In the Vitrux menu";
        if (screen instanceof SelectWorldScreen) return "Choosing a world";
        if (screen instanceof JoinMultiplayerScreen) return "Choosing a server";
        return "In the main menu";
    }

    /** What a line shows, or {@code null} to leave it out: Discord takes 2 to 128 characters. */
    private static @Nullable String line(Script script) {
        if (script == null) return null;

        String text = VitruxStarscript.run(script);
        if (text == null || text.strip().length() < 2) return null;

        text = text.strip();
        return text.length() > 128 ? text.substring(0, 128) : text;
    }

    private void compile() {
        firstScript = VitruxStarscript.compile(firstLine.get());
        secondScript = VitruxStarscript.compile(secondLine.get());
    }

    /** @return the application ID, or -1 if the setting does not hold one */
    private long parseId() {
        String id = applicationId.get().trim();
        if (id.length() < 17) return -1;

        try {
            return Long.parseLong(id);
        } catch (NumberFormatException _) {
            return -1;
        }
    }

    private void fail(String message) {
        report(message);
        disable();
    }

    /** Chat feedback does not exist in the main menu, so a toast says it too. */
    private void report(String message) {
        VitruxClient.LOG.warn("Discord Presence: {}", message);
        error("%s", message);
        mc.gui.toastManager().addToast(new VitruxToast.Builder(title).text(message).duration(8000).build());
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        WButton portal = theme.button("Open the Discord developer portal");
        portal.action = () -> Blaze3D.openUri(URI.create(PORTAL));
        return portal;
    }
}
