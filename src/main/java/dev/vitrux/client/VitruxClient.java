/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package dev.vitrux.client;

import dev.vitrux.client.addons.AddonManager;
import dev.vitrux.client.addons.VitruxAddon;
import dev.vitrux.client.events.vitrux.KeyInputEvent;
import dev.vitrux.client.events.vitrux.MouseClickEvent;
import dev.vitrux.client.events.world.TickEvent;
import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.gui.WidgetScreen;
import dev.vitrux.client.gui.tabs.Tabs;
import dev.vitrux.client.systems.Systems;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.hud.screens.AddHudElementScreen;
import dev.vitrux.client.systems.hud.screens.HudEditorScreen;
import dev.vitrux.client.systems.hud.screens.HudElementPresetsScreen;
import dev.vitrux.client.systems.hud.screens.HudElementScreen;
import dev.vitrux.client.systems.modules.Categories;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.misc.ServerSpoof;
import dev.vitrux.client.utils.PostInit;
import dev.vitrux.client.utils.PreInit;
import dev.vitrux.client.utils.ReflectInit;
import dev.vitrux.client.utils.RemoteOreCheck;
import dev.vitrux.client.utils.Utils;
import dev.vitrux.client.utils.VitruxSelfTest;
import dev.vitrux.client.utils.perf.VitruxBenchmark;
import dev.vitrux.client.utils.files.SharedWorldData;
import dev.vitrux.client.utils.misc.Version;
import dev.vitrux.client.utils.misc.input.KeyAction;
import dev.vitrux.client.utils.misc.input.KeyBinds;
import dev.vitrux.client.utils.network.OnlinePlayers;
import meteordevelopment.orbit.EventBus;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.IEventBus;
import dev.vitrux.client.utils.misc.OldSettings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

import java.io.File;
import java.lang.invoke.MethodHandles;

public class VitruxClient implements ClientModInitializer {
    public static final String MOD_ID = "vitrux-client";
    public static final ModMetadata MOD_META;
    public static final String NAME;
    public static final Version VERSION;
    public static final String BUILD_NUMBER;

    public static VitruxClient INSTANCE;
    public static VitruxAddon ADDON;

    public static Minecraft mc;
    public static final IEventBus EVENT_BUS = new EventBus();
    public static final File FOLDER;
    public static final Logger LOG;

    static {
        MOD_META = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().getMetadata();

        NAME = MOD_META.getName();
        LOG = LoggerFactory.getLogger(NAME);
        FOLDER = OldSettings.folder(FabricLoader.getInstance().getGameDir(), MOD_ID, LOG);

        String versionString = MOD_META.getVersion().getFriendlyString();
        if (versionString.contains("-")) versionString = versionString.split("-")[0];
        // When building and running through IntelliJ and not Gradle it doesn't replace the version so just use a dummy
        if (versionString.equals("${version}")) versionString = "0.0.0";

        VERSION = new Version(versionString);
        BUILD_NUMBER = MOD_META.getCustomValue(VitruxClient.MOD_ID + ":build_number").getAsString();
    }

    @Override
    public void onInitializeClient() {
        if (INSTANCE == null) {
            INSTANCE = this;
            return;
        }

        // Global minecraft client accessor
        mc = Minecraft.getInstance();

        if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
            LOG.info("Force loading mixins");
            MixinEnvironment.getCurrentEnvironment().audit();
        }

        LOG.info("Initializing {}", NAME);

        // Pre-load
        if (!FOLDER.exists()) {
            FOLDER.getParentFile().mkdirs();
            FOLDER.mkdir();
            Systems.addPreLoadTask(() -> Modules.get().get(ServerSpoof.class).enable());
        }

        SharedWorldData.copyToWorlds(FOLDER.toPath(), FabricLoader.getInstance().getGameDir().resolve("saves"));

        // Register addons
        AddonManager.init();

        // Register event handlers
        AddonManager.ADDONS.forEach(addon -> {
            try {
                EVENT_BUS.registerLambdaFactory(addon.getPackage(), (lookupInMethod, klass) -> (MethodHandles.Lookup) lookupInMethod.invoke(null, klass, MethodHandles.lookup()));
            } catch (AbstractMethodError e) {
                throw new RuntimeException("Addon \"%s\" is too old and cannot be ran.".formatted(addon.name), e);
            }
        });

        // Register init classes
        ReflectInit.registerPackages();

        // Pre init
        ReflectInit.init(PreInit.class);

        // Register module categories
        Categories.init();

        // Load systems
        Systems.init();

        // Subscribe after systems are loaded
        EVENT_BUS.subscribe(this);

        // Initialise addons
        AddonManager.ADDONS.forEach(VitruxAddon::onInitialize);

        // Sort modules after addons have added their own
        Modules.get().sortModules();

        // Load configs
        Systems.load();

        // Post init
        ReflectInit.init(PostInit.class);

        // Automatic checks, only with -Dvitrux.selftest=true
        VitruxSelfTest.installIfRequested();
        RemoteOreCheck.installIfRequested();
        VitruxBenchmark.installIfRequested();

        // Save on shutdown
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            OnlinePlayers.leave();
            Systems.save();
            GuiThemes.save();
        }));
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.gui.screen() == null && mc.gui.overlay() == null && KeyBinds.OPEN_COMMANDS.consumeClick()) {
            mc.gui.setScreen(new ChatScreen(Config.get().prefix.get(), true));
        }
    }

    @EventHandler
    private void onKey(KeyInputEvent event) {
        if (event.action == KeyAction.Press && KeyBinds.OPEN_GUI.matches(event.input)) {
            toggleGui();
        }
    }

    @EventHandler
    private void onMouseClick(MouseClickEvent event) {
        if (event.action == KeyAction.Press && KeyBinds.OPEN_GUI.matchesMouse(event.click)) {
            toggleGui();
        }
    }

    private void toggleGui() {
        if (Utils.canCloseGui()) mc.gui.screen().onClose();
        else if (Utils.canOpenGui()) Tabs.get().getFirst().openScreen(GuiThemes.get());
    }

    // Hide HUD

    public static boolean shouldHideHud() {
        if (!GuiThemes.get().hideHUD()) return false;

        Screen screen = mc.gui.screen();
        if (!(screen instanceof WidgetScreen)) return false;

        return !(screen instanceof HudEditorScreen)
            && !(screen instanceof AddHudElementScreen)
            && !(screen instanceof HudElementScreen)
            && !(screen instanceof HudElementPresetsScreen);
    }

    public static Identifier identifier(String path) {
        return Identifier.fromNamespaceAndPath(VitruxClient.MOD_ID, path);
    }
}
