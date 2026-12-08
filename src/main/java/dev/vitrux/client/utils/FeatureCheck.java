/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils;

import com.mojang.authlib.GameProfile;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.commands.Commands;
import dev.vitrux.client.gui.VitruxStyle;
import dev.vitrux.client.systems.config.Config;
import dev.vitrux.client.systems.hud.Hud;
import dev.vitrux.client.systems.hud.HudElement;
import dev.vitrux.client.systems.hud.elements.CombatStatsHud;
import dev.vitrux.client.systems.modules.Module;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.combat.KillAura;
import dev.vitrux.client.systems.modules.combat.MaceAssist;
import dev.vitrux.client.systems.modules.misc.LowLatency;
import dev.vitrux.client.systems.rewards.RewardCode;
import dev.vitrux.client.systems.rewards.Rewards;
import dev.vitrux.client.utils.combat.CombatStats;
import dev.vitrux.client.utils.network.DiscordLink;
import dev.vitrux.client.utils.render.latency.FramePacer;
import dev.vitrux.client.utils.render.latency.LatencyProbe;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * The part of the self test about rewards, the Discord link, the mace and low latency. It overwrites hotbar slots, so
 * run it on a world that can be thrown away. The reward code and link code to try come from the files
 * {@code selftest-reward} and {@code selftest-link} in the Vitrux folder; without them those checks are skipped.
 */
final class FeatureCheck {
    private static final int X = 300, Y = 200, Z = 300;
    private static final float PIG_HEALTH = 500;

    private final VitruxSelfTest test;
    private int step;
    private int ticks;
    private double highest;
    private float healthBefore;
    private boolean rewarded;
    private int shieldRound, latencyRound, hitsBefore;
    private InactivityFpsLimit inactivityLimit;
    private LatencyProbe probe;
    private volatile Player dummy;

    FeatureCheck(VitruxSelfTest test) {
        this.test = test;
    }

    /** @return whether the check is over */
    boolean tick() {
        ticks++;
        switch (step) {
            case 0 -> {
                Rewards.get().clear();
                dispatch("preset duelist");
                result("preset refused without a reward", !module(KillAura.class).isActive());
                Config.get().style.set(VitruxStyle.Ember);
                result("Ember falls back without a reward", VitruxStyle.current() == VitruxStyle.Sakura);
                dispatch("reward garbage");
                result("a made-up code gives nothing", Rewards.get().payload() == null);
                dispatch("link ABCDEFGH");
                advance();
            }
            case 1 -> {
                if (ticks < 20) return false;
                result(".link asks before doing anything", mc.gui.screen() instanceof ConfirmScreen);
                test.shoot("link-consent");
                advance();
            }
            case 2 -> {
                if (!test.shotReady()) return false;
                test.take();
                mc.gui.setScreen(null);
                String link = read("selftest-link");
                if (link != null) {
                    DiscordLink.prove(link, problem -> test.log("feature: link joined " + link + " as " + mc.getUser().getName() + ": " + (problem == null ? "OK" : problem)));
                }
                String code = read("selftest-reward");
                if (code != null) {
                    RewardCode.Result redeemed = Rewards.get().redeem(code);
                    rewarded = redeemed.valid();
                    result("the bot's code is accepted" + (rewarded ? " (" + redeemed.payload().tier() + ")" : ": " + redeemed.problem()), rewarded);
                } else test.log("feature: no reward code given, reward checks skipped");
                if (rewarded) {
                    result("Ember unlocked", VitruxStyle.current() == VitruxStyle.Ember);
                    for (String preset : new String[]{"duelist", "mace-smasher", "bow-sniper"}) dispatch("preset " + preset);
                    result("presets turn their modules on", module(KillAura.class).isActive() && module(MaceAssist.class).isActive());
                    for (String name : new String[]{"kill-aura", "auto-weapon", "criticals", "auto-totem", "mace-assist", "bow-aimbot"}) {
                        Module on = Modules.get().get(name);
                        if (on.isActive()) on.disable();
                    }
                }
                module(LowLatency.class).enable();
                advance();
            }
            case 3 -> {
                // A platform in the sky, a pig that stands still on it, and the player high above with a mace
                test.runServerCommand("gamemode survival @a");
                test.runServerCommand("tp @a " + X + ".5 " + (Y + 1) + " " + Z + ".5");
                test.runServerCommand("effect give @a minecraft:resistance 120 4 true");
                advance();
            }
            case 4 -> {
                if (ticks < 100) return false;
                result("low latency stays on", module(LowLatency.class).isActive());
                module(LowLatency.class).disable();
                test.runServerCommand("fill " + (X - 4) + " " + Y + " " + (Z - 4) + " " + (X + 4) + " " + Y + " " + (Z + 4) + " minecraft:stone");
                test.runServerCommand("item replace entity @a hotbar.0 with minecraft:mace");
                test.runServerCommand("item replace entity @a hotbar.1 with minecraft:air");
                test.runServerCommand("item replace entity @a hotbar.8 with minecraft:stick");
                test.runServerCommand("summon minecraft:pig " + (X + 2) + ".0 " + (Y + 1) + " " + Z + ".5 {NoAI:1b,Tags:[\"vitruxtest\"],attributes:[{id:\"minecraft:max_health\",base:" + (int) PIG_HEALTH + "}],Health:" + (int) PIG_HEALTH + "f}");
                test.runServerCommand("tp @a " + X + ".8 " + (Y + 1) + " " + Z + ".5");
                mc.player.getInventory().setSelectedSlot(8);
                advance();
            }
            case 5 -> {
                if (ticks < 40) return false;
                MaceAssist mace = module(MaceAssist.class);
                mace.settings.get("entities").parse("pig");
                mace.settings.get("wind-charge").parse("false");
                mace.enable();
                healthBefore = pigHealth();
                test.runServerCommand("tp @a " + X + ".8 " + (Y + 16) + " " + Z + ".5");
                advance();
            }
            case 6 -> {
                if (ticks < 80) return false;
                float damage = healthBefore - pigHealth();
                result("mace smash from 15 blocks: " + damage + " damage, " + CombatStats.smashes() + " smash counted", damage > 20 && CombatStats.smashes() >= 1);
                if (rewarded) {
                    Hud.get().add(CombatStatsHud.INFO, 4, 120);
                    test.shoot("combat-stats");
                }
                advance();
            }
            case 7 -> {
                if (rewarded) {
                    if (!test.shotReady()) return false;
                    test.take();
                    List<HudElement> added = new ArrayList<>();
                    Hud.get().iterator().forEachRemaining(element -> {
                        if (element instanceof CombatStatsHud) added.add(element);
                    });
                    added.forEach(HudElement::remove);
                    test.runServerCommand("item replace entity @a hotbar.1 with minecraft:wind_charge 16");
                }
                test.runServerCommand("tp @a " + (X - 1) + ".8 " + (Y + 1) + " " + Z + ".5");
                advance();
            }
            case 8 -> {
                if (!rewarded) return finish();
                if (ticks == 30) {
                    healthBefore = pigHealth();
                    highest = mc.player.getY();
                    module(MaceAssist.class).settings.get("wind-charge").parse("true");
                    module(MaceAssist.class).settings.get("delay").parse("100");
                }
                if (ticks <= 30) return false;
                highest = Math.max(highest, mc.player.getY());
                if (ticks < 120) return false;
                module(MaceAssist.class).settings.get("wind-charge").parse("false");
                result("wind charge launches: " + String.format("%.1f", highest - (Y + 1)) + " blocks up, then " + (healthBefore - pigHealth()) + " damage", highest - (Y + 1) > 3);
                advance();
            }
            // A stand-in player holding a shield up, first without shield break (the control: the smash is blocked), then with
            // it. It has to be a player: the game lets an axe knock down only a player's shield, never a mob's
            case 9 -> {
                if (ticks < 40) return false;
                MaceAssist mace = module(MaceAssist.class);
                mace.settings.get("entities").parse("player");
                mace.settings.get("shield-break").parse(Boolean.toString(shieldRound == 1));
                Module fake = Modules.get().get("fake-player");
                if (fake.isActive()) fake.disable();
                test.runServerCommand("kill @e[tag=vitruxtest]");
                test.runServerCommand("item replace entity @a hotbar.1 with minecraft:air");
                test.runServerCommand("item replace entity @a hotbar.2 with minecraft:netherite_axe");
                test.runServerCommand("tp @a " + (X - 3) + ".5 " + (Y + 1) + " " + Z + ".5");
                removeDummy();
                spawnDummy();
                advance();
            }
            case 10 -> {
                if (ticks == 20) onServer(() -> {
                    if (dummy != null) dummy.startUsingItem(InteractionHand.OFF_HAND);
                });
                if (ticks < 50) return false;
                if (!dummyBlocking()) test.log("feature: the stand-in's shield is not up");
                healthBefore = dummyHealth();
                hitsBefore = CombatStats.hits();
                test.runServerCommand("tp @a " + X + ".8 " + (Y + 16) + " " + Z + ".5");
                advance();
            }
            case 11 -> {
                if (ticks < 80) return false;
                float damage = healthBefore - dummyHealth();
                int hits = CombatStats.hits() - hitsBefore;
                if (shieldRound == 0) result("smash on a raised shield without shield break is blocked: " + hits + " hit, " + damage + " damage", hits == 1 && damage < 3);
                else result("shield break gets the smash through: " + hits + " hits, " + damage + " damage, shield " + (dummyBlocking() ? "still up" : "down"), hits == 2 && damage > 20);
                if (++shieldRound < 2) {
                    step = 9;
                    ticks = 0;
                    return false;
                }
                module(MaceAssist.class).disable();
                removeDummy();
                test.runServerCommand("tp @a " + X + ".5 " + (Y + 1) + " " + Z + ".5 0 15");
                advance();
            }
            // The delay with low latency off, balanced and lowest, standing still, twice over to see how steady it is
            case 12 -> {
                LowLatency latency = module(LowLatency.class);
                int mode = latencyRound % 3;
                if (ticks == 1) {
                    // Without this the game drops to 30 FPS after a minute with no input, which is what a test is
                    if (inactivityLimit == null) {
                        inactivityLimit = mc.options.inactivityFpsLimit().get();
                        mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
                    }
                    if (mode == 0) latency.disable();
                    else {
                        latency.settings.get("mode").parse(mode == 1 ? "Balanced" : "Lowest");
                        latency.enable();
                    }
                }
                if (ticks == 40) {
                    probe = new LatencyProbe();
                    FramePacer.setProbe(probe);
                }
                if (ticks < 240) return false;
                FramePacer.setProbe(null);
                test.log("feature: low latency " + new String[]{"off", "balanced", "lowest"}[mode] + ": " + probe.report()
                    + ", window focused=" + mc.getWindow().isFocused());
                if (mode > 0) latency.disable();
                if (++latencyRound < 6) {
                    ticks = 0;
                    return false;
                }
                mc.options.inactivityFpsLimit().set(inactivityLimit);
                return finish();
            }
            default -> {
                return true;
            }
        }
        return false;
    }

    private void onServer(Runnable action) {
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(action);
    }

    /** A player that exists only on the server, standing east of the drop and looking west, shield in the off hand. */
    private void spawnDummy() {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            GameProfile profile = new GameProfile(UUID.randomUUID(), "VitruxDummy");
            ServerLevel level = server.overworld();

            // The client shows a player only if it has been told about one first; this one is never added to the world
            // Survival whatever the world's own mode: the mace leaves players in creative alone
            ServerPlayer listed = new ServerPlayer(server, level, profile, ClientInformation.createDefault()) {
                @Override
                public GameType gameMode() {
                    return GameType.SURVIVAL;
                }
            };
            new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), listed, CommonListenerCookie.createInitial(profile, false));
            server.getPlayerList().broadcastAll(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(listed)));

            Player player = new Player(level, profile) {
                @Override
                public GameType gameMode() {
                    return GameType.SURVIVAL;
                }

                @Override
                public boolean isClientAuthoritative() {
                    return false;
                }
            };
            player.snapTo(X + 2.0, Y + 1, Z + 0.5, 90, 0);
            player.setYHeadRot(90);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(PIG_HEALTH);
            player.setHealth(PIG_HEALTH);
            player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            level.addFreshEntity(player);
            dummy = player;
        });
    }

    private void removeDummy() {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            if (dummy == null) return;
            dummy.discard();
            server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(List.of(dummy.getUUID())));
            dummy = null;
        });
    }

    private Player clientDummy() {
        for (Player player : mc.level.players()) {
            if (player != mc.player && player.getGameProfile().name().equals("VitruxDummy")) return player;
        }
        return null;
    }

    private float dummyHealth() {
        Player player = clientDummy();
        if (player == null) test.log("feature: the stand-in player is not visible");
        return player == null ? Float.NaN : player.getHealth();
    }

    private boolean dummyBlocking() {
        Player player = clientDummy();
        return player != null && player.isBlocking();
    }

    private boolean finish() {
        module(MaceAssist.class).disable();
        Rewards.get().clear();
        result("reward gone, Ember falls back again", VitruxStyle.current() != VitruxStyle.Ember);
        Config.get().style.set(VitruxStyle.Sakura);
        test.runServerCommand("kill @e[tag=vitruxtest]");
        test.runServerCommand("fill " + (X - 4) + " " + Y + " " + (Z - 4) + " " + (X + 4) + " " + Y + " " + (Z + 4) + " minecraft:air");
        test.runServerCommand("effect clear @a");
        step = Integer.MAX_VALUE;
        return true;
    }

    private void advance() {
        step++;
        ticks = 0;
    }

    private void result(String what, boolean ok) {
        test.log("feature: " + (ok ? "OK   " : "FAIL ") + what);
    }

    private float pigHealth() {
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.getType() == EntityTypes.PIG && entity instanceof LivingEntity pig && Math.abs(entity.getY() - (Y + 1)) < 2) return pig.getHealth();
        }
        test.log("feature: no pig found");
        return Float.NaN;
    }

    private <T extends Module> T module(Class<T> klass) {
        return Modules.get().get(klass);
    }

    private void dispatch(String command) {
        try {
            Commands.dispatch(command);
        } catch (Exception e) {
            test.log("feature: command ." + command + " threw " + e);
        }
    }

    private String read(String name) {
        File file = new File(VitruxClient.FOLDER, name);
        if (!file.exists()) return null;
        try {
            String text = Files.readString(file.toPath()).trim();
            Files.delete(file.toPath());
            return text;
        } catch (IOException e) {
            test.log("feature: could not read " + name + ": " + e);
            return null;
        }
    }
}
