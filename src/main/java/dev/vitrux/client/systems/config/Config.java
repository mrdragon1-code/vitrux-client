/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client.systems.config;

import dev.vitrux.client.gui.VitruxWatermark;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.gui.VitruxStyle;
import dev.vitrux.client.gui.WidgetScreen;
import dev.vitrux.client.systems.rewards.Rewards;
import dev.vitrux.client.utils.render.VitruxToast;
import dev.vitrux.client.renderer.Fonts;
import dev.vitrux.client.renderer.text.FontFace;
import dev.vitrux.client.settings.*;
import dev.vitrux.client.systems.System;
import dev.vitrux.client.systems.Systems;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.utils.render.color.SettingColor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

import static dev.vitrux.client.VitruxClient.mc;

public class Config extends System<Config> {
    public final Settings settings = new Settings();

    private final SettingGroup sgVisual = settings.createGroup("Visual");
    private final SettingGroup sgModules = settings.createGroup("Modules");
    private final SettingGroup sgChat = settings.createGroup("Chat");
    private final SettingGroup sgMisc = settings.createGroup("Misc");

    // Visual

    /** A style kept for a reward can be picked by anyone: say why the GUI does not change. */
    private static void styleChosen(VitruxStyle style) {
        // Only for a pick in the GUI, not while the config loads
        if (mc.gui != null && mc.gui.screen() instanceof WidgetScreen && !Rewards.has(style.reward)) {
            mc.gui.toastManager().addToast(new VitruxToast.Builder(style.toString()).text("Needs a " + style.reward.title + " reward: see .reward").build());
        }
        GuiThemes.applyStyle(style);
    }

    public final Setting<VitruxStyle> style = sgVisual.add(new EnumSetting.Builder<VitruxStyle>()
        .name("style")
        .description("Artwork of the menus and colours of the Vitrux GUI. Colors you changed yourself stay as they are.")
        .defaultValue(VitruxStyle.Sakura)
        .onChanged(Config::styleChosen)
        .build()
    );

    public final Setting<Boolean> mainMenu = sgVisual.add(new BoolSetting.Builder()
        .name("vitrux-main-menu")
        .description("Shows Vitrux's artwork, name, Discord button, buttons and sliders on the game's menus. Switch off for the vanilla menus.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> customFont = sgVisual.add(new BoolSetting.Builder()
        .name("custom-font")
        .description("Use a custom font.")
        .defaultValue(true)
        .build()
    );

    public final Setting<FontFace> font = sgVisual.add(new FontFaceSetting.Builder()
        .name("font")
        .description("Custom font to use.")
        .visible(customFont::get)
        .onChanged(Fonts::load)
        .build()
    );

    public final Setting<Double> rainbowSpeed = sgVisual.add(new DoubleSetting.Builder()
        .name("rainbow-speed")
        .description("The global rainbow speed.")
        .defaultValue(0.5)
        .range(0, 10)
        .sliderMax(5)
        .build()
    );

    public final Setting<String> discordInvite = sgVisual.add(new StringSetting.Builder()
        .name("discord-invite")
        .description("Invite link of the Vitrux Discord server, opened by the .discord command.")
        .defaultValue("https://discord.gg/VZaTYw5uN6")
        .build()
    );

    public final Setting<Boolean> guiBackdrop = sgVisual.add(new BoolSetting.Builder()
        .name("gui-backdrop")
        .description("Shows the artwork of the style behind the Vitrux GUI while in a world.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> menuWatermark = sgVisual.add(new BoolSetting.Builder()
        .name("menu-watermark")
        .description("Shows a faint Vitrux mark behind menu screens.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Integer> menuWatermarkOpacity = sgVisual.add(new IntSetting.Builder()
        .name("menu-watermark-opacity")
        .description("Opacity of the menu watermark.")
        .defaultValue(40)
        .range(0, 255)
        .sliderRange(0, 120)
        .visible(menuWatermark::get)
        .build()
    );

    public final Setting<VitruxWatermark.Motion> menuWatermarkMotion = sgVisual.add(new EnumSetting.Builder<VitruxWatermark.Motion>()
        .name("menu-watermark-motion")
        .description("Keeps the menu watermark still, or lets it grow and shrink slowly.")
        .defaultValue(VitruxWatermark.Motion.Still)
        .visible(menuWatermark::get)
        .build()
    );

    public final Setting<Boolean> titleScreenCredits = sgVisual.add(new BoolSetting.Builder()
        .name("title-screen-credits")
        .description("Show Vitrux credits on title screen")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> titleScreenSplashes = sgVisual.add(new BoolSetting.Builder()
        .name("title-screen-splashes")
        .description("Show Vitrux splash texts on title screen")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> customWindowTitle = sgVisual.add(new BoolSetting.Builder()
        .name("custom-window-title")
        .description("Show custom text in the window title.")
        .defaultValue(false)
        .onModuleActivated(_ -> mc.updateTitle())
        .onChanged(_ -> mc.updateTitle())
        .build()
    );

    public final Setting<String> customWindowTitleText = sgVisual.add(new StringSetting.Builder()
        .name("window-title-text")
        .description("The text it displays in the window title.")
        .visible(customWindowTitle::get)
        .defaultValue("Minecraft {mc_version} - {vitrux.name} {vitrux.version}")
        .onChanged(_ -> mc.updateTitle())
        .build()
    );

    public final Setting<SettingColor> friendColor = sgVisual.add(new ColorSetting.Builder()
        .name("friend-color")
        .description("The color used to show friends.")
        .defaultValue(new SettingColor(0, 255, 180))
        .build()
    );

    public final Setting<Boolean> syncListSettingWidths = sgVisual.add(new BoolSetting.Builder()
        .name("sync-list-setting-widths")
        .description("Prevents the list setting screens from moving around as you add & remove elements.")
        .defaultValue(false)
        .build()
    );

    public final Setting<ButtonPosition> accountButtonAnchor = sgVisual.add(new EnumSetting.Builder<ButtonPosition>()
        .name("accounts-button")
        .description("Controls the position and visibility of the accounts button in the multiplayer screen.")
        .defaultValue(ButtonPosition.TopRight)
        .build()
    );

    public final Setting<Boolean> showAccountStatus = sgVisual.add(new BoolSetting.Builder()
        .name("account-status")
        .description("Shows information about the current account in the multiplayer screen.")
        .defaultValue(true)
        .build()
    );

    public final Setting<ButtonPosition> proxiesButtonAnchor = sgVisual.add(new EnumSetting.Builder<ButtonPosition>()
        .name("proxies-button")
        .description("Controls the position and visibility of the proxies button in the multiplayer screen.")
        .defaultValue(ButtonPosition.TopRight)
        .build()
    );

    public final Setting<Boolean> showProxiesStatus = sgVisual.add(new BoolSetting.Builder()
        .name("proxy-status")
        .description("Shows information about the current proxy in the multiplayer screen.")
        .defaultValue(true)
        .build()
    );

    // Modules

    public final Setting<List<Module>> hiddenModules = sgModules.add(new ModuleListSetting.Builder()
        .name("hidden-modules")
        .description("Prevent these modules from being rendered as options in the clickgui.")
        .build()
    );

    public final Setting<Integer> moduleSearchCount = sgModules.add(new IntSetting.Builder()
        .name("module-search-count")
        .description("Amount of modules and settings to be shown in the module search bar.")
        .defaultValue(8)
        .min(1).sliderMax(12)
        .build()
    );

    public final Setting<Boolean> moduleAliases = sgModules.add(new BoolSetting.Builder()
        .name("search-module-aliases")
        .description("Whether or not module aliases will be used in the module search bar.")
        .defaultValue(true)
        .build()
    );

    // Chat

    public final Setting<String> prefix = sgChat.add(new StringSetting.Builder()
        .name("prefix")
        .description("Prefix.")
        .defaultValue(".")
        .build()
    );

    public final Setting<Boolean> chatFeedback = sgChat.add(new BoolSetting.Builder()
        .name("chat-feedback")
        .description("Sends chat feedback when vitrux performs certain actions.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> deleteChatFeedback = sgChat.add(new BoolSetting.Builder()
        .name("delete-chat-feedback")
        .description("Delete previous matching chat feedback to keep chat clear.")
        .visible(chatFeedback::get)
        .defaultValue(true)
        .build()
    );

    // Misc

    public final Setting<Integer> rotationHoldTicks = sgMisc.add(new IntSetting.Builder()
        .name("rotation-hold")
        .description("Hold long to hold server side rotation when not sending any packets.")
        .defaultValue(4)
        .build()
    );

    public final Setting<Boolean> ignoreTeammates = sgMisc.add(new BoolSetting.Builder()
        .name("ignore-teammates")
        .description("Combat modules leave players of your own scoreboard team alone, as they do friends.")
        .defaultValue(false)
        .build()
    );

    public final Setting<Boolean> useTeamColor = sgMisc.add(new BoolSetting.Builder()
        .name("use-team-color")
        .description("Uses player's team color for rendering things like esp and tracers.")
        .defaultValue(true)
        .build()
    );

    public List<String> dontShowAgainPrompts = new ArrayList<>();

    public Config() {
        super("config");
    }

    public static Config get() {
        return Systems.get(Config.class);
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        tag.putString("version", VitruxClient.VERSION.toString());
        tag.put("settings", settings.toTag());
        tag.put("dontShowAgainPrompts", listToTag(dontShowAgainPrompts));

        return tag;
    }

    @Override
    public Config fromTag(CompoundTag tag) {
        if (tag.contains("settings")) settings.fromTag(tag.getCompoundOrEmpty("settings"));
        if (tag.contains("dontShowAgainPrompts")) dontShowAgainPrompts = listFromTag(tag, "dontShowAgainPrompts");

        return this;
    }

    private ListTag listToTag(List<String> list) {
        ListTag nbt = new ListTag();
        for (String item : list) nbt.add(StringTag.valueOf(item));
        return nbt;
    }

    private List<String> listFromTag(CompoundTag tag, String key) {
        List<String> list = new ArrayList<>();
        for (Tag item : tag.getListOrEmpty(key)) list.add(item.asString().orElse(""));
        return list;
    }

    public enum ButtonPosition {
        TopLeft,
        TopRight,
        BottomLeft,
        BottomRight,
        Hidden,
    }
}
