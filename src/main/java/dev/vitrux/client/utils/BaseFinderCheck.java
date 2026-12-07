/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.utils;

import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.gui.GuiThemes;
import dev.vitrux.client.gui.tabs.Tabs;
import dev.vitrux.client.gui.tabs.builtin.BaseFinderTab;
import dev.vitrux.client.settings.Setting;
import dev.vitrux.client.systems.modules.Modules;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Area;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Terrain;
import dev.vitrux.client.systems.modules.world.basefinder.BaseFinder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static dev.vitrux.client.VitruxClient.mc;

/**
 * The part of the self test about Base Finder: builds a base in the sky, one under the ground and a village next to the
 * player, checks what is reported, and takes the blocks away again.
 */
final class BaseFinderCheck {
    private static final int TIMEOUT_TICKS = 600;

    private final VitruxSelfTest test;
    private final BaseFinder finder = Modules.get().get(BaseFinder.class);
    private final Map<BlockPos, BlockState> replaced = new LinkedHashMap<>();

    private final boolean wasActive = finder.isActive();
    private final int radius = finder.radius.get();
    private final BaseFinder.Requirement requirement = finder.requirement.get();
    /** The switches the check needs on, as the user had them. */
    private final Map<Setting<Boolean>, Boolean> switches = new LinkedHashMap<>();
    private final Path file = BaseFinder.storeFile();
    private final byte @Nullable [] remembered;

    private BlockPos sky = BlockPos.ZERO;
    private BlockPos underground = BlockPos.ZERO;
    private BlockPos village = BlockPos.ZERO;
    private int step;
    private int ticks;

    private boolean taken;

    BaseFinderCheck(VitruxSelfTest test) {
        this.test = test;
        for (Setting<Boolean> setting : List.of(finder.hideVillages, finder.hideStructures, finder.alertOnScreen)) switches.put(setting, setting.get());
        for (Setting<Boolean> setting : finder.counted().values()) switches.put(setting, setting.get());
        // Switching it off writes what it holds, so that the copy is complete
        finder.disable();
        remembered = read(file);
    }

    /** @return whether the check is over */
    boolean tick() {
        ticks++;
        switch (step) {
            case 0 -> {
                finder.radius.set(10);
                finder.requirement.set(BaseFinder.Requirement.TwoOfThree);
                switches.keySet().forEach(setting -> setting.set(true));
                finder.enable();
                advance();
            }
            case 1 -> {
                if (ticks < 5) return false;
                finder.clearResults();
                advance();
            }
            case 2 -> {
                if (!isRead(40)) return false;
                test.log("base finder: chunks around read, possible bases before building=" + finder.bases().size()
                    + ", left out: villages=" + finder.hiddenVillages() + ", structures=" + finder.hiddenStructures()
                    + ", render distance=" + mc.options.renderDistance().get());
                if (!build()) return true;
                advance();
            }
            case 3 -> {
                if (ticks < 60 || finder.banner() == null && ticks < 300) return false;
                test.shoot("base-finder-banner");
                if (!test.shotReady()) return false;
                test.take();
                report("built");
                Area banner = finder.banner();
                test.log("base finder: banner=" + (banner == null ? "NONE" : "shown for " + BaseFinder.coordinates(banner.point())));
                finder.requirement.set(BaseFinder.Requirement.AllThree);
                advance();
            }
            case 4 -> {
                if (ticks < 5) return false;
                test.log("base finder, all 3 asked: sky " + found(sky) + " (has all 3), underground " + found(underground) + " (has no bed)");
                finder.requirement.set(BaseFinder.Requirement.TwoOfThree);
                advance();
            }
            case 5 -> {
                if (ticks < 5) return false;
                Area area = near(underground);
                if (area != null) finder.ignore(area.point());
                advance();
            }
            case 6 -> {
                if (ticks < 5) return false;
                test.log("base finder, underground ignored: underground " + found(underground) + ", sky " + found(sky) + ", ignored places=" + finder.ignoredPlaces());
                finder.resetIgnored();
                advance();
            }
            case 7 -> {
                if (ticks < 5) return false;
                test.log("base finder, ignored reset: underground " + found(underground));
                finder.radius.set(2);
                finder.clearResults();
                advance();
            }
            case 8 -> {
                if (!isRead(40)) return false;
                test.log("base finder, radius 2 (the builds are 3 chunks away): sky " + found(sky) + ", underground " + found(underground));
                finder.radius.set(10);
                advance();
            }
            case 9 -> {
                if (!isRead(60)) return false;
                report("radius back to 10");
                finder.disable();
                finder.radius.set(1);
                finder.enable();
                advance();
            }
            case 10 -> {
                if (ticks < 10) return false;
                test.log("base finder, switched off and on with radius 1 (from the file): sky " + found(sky) + ", underground " + found(underground));
                finder.radius.set(10);
                Tabs.get(BaseFinderTab.class).openScreen(GuiThemes.get());
                advance();
            }
            case 11 -> {
                if (ticks < 40) return false;
                test.shoot("base-finder-tab");
                if (!test.shotReady()) return false;
                test.take();
                mc.gui.setScreen(null);
                test.runServerCommand("execute in minecraft:overworld run tp @a " + (sky.getX() - 14) + " " + (sky.getY() + 8) + " " + (sky.getZ() - 14)
                    + " facing " + sky.getX() + " " + sky.getY() + " " + sky.getZ());
                advance();
            }
            case 12 -> {
                if (ticks < 120) return false;
                test.shoot("base-finder-world");
                if (!test.shotReady()) return false;
                test.take();
                test.log("base finder: longest time a tick spent reading chunks=" + "%.2f ms".formatted(finder.worstScanMillis()));
                return true;
            }
            default -> {
                return true;
            }
        }
        return false;
    }

    /** Takes the builds away and puts the module, its settings and what it remembered back as they were. */
    void restore() {
        removeBuilds();
        finder.disable();
        try {
            if (remembered == null) Files.deleteIfExists(file);
            else Files.write(file, remembered);
        } catch (IOException e) {
            VitruxClient.LOG.error("[VITRUX-TEST] could not put {} back", file, e);
        }
        finder.radius.set(radius);
        finder.requirement.set(requirement);
        switches.forEach(Setting::set);
        if (wasActive) finder.enable();
    }

    private void advance() {
        step++;
        ticks = 0;
    }

    private boolean isRead(int atLeast) {
        return ticks >= atLeast && finder.pendingChunks() == 0 || ticks >= TIMEOUT_TICKS;
    }

    private @Nullable Area near(BlockPos spot) {
        return finder.bases().stream().filter(area -> area.point().distSqr(spot) <= 36).findFirst().orElse(null);
    }

    private String found(BlockPos spot) {
        return near(spot) == null ? "not reported" : "reported";
    }

    private void report(String when) {
        for (Map.Entry<String, BlockPos> build : List.of(Map.entry("sky", sky), Map.entry("underground", underground))) {
            Area area = near(build.getValue());
            Terrain expected = build.getKey().equals("sky") ? Terrain.SKY : Terrain.UNDERGROUND;
            test.log("base finder (" + when + "), " + build.getKey() + " base around " + BaseFinder.coordinates(build.getValue()) + ": "
                + (area == null ? "NOT REPORTED" : "reported at " + BaseFinder.coordinates(area.point()) + ", "
                + "%.1f blocks off".formatted(Math.sqrt(area.point().distSqr(build.getValue())))
                + ", " + area.terrain() + (area.terrain() == expected ? "" : " (WRONG)") + ", " + finder.contents(area) + ", score " + area.score()));
        }
        test.log("base finder (" + when + "): village around " + BaseFinder.coordinates(village) + " " + (near(village) == null ? "left out" : "REPORTED")
            + ", places left out as villages=" + finder.hiddenVillages());
    }

    /** A base on a platform high up (all three groups), one in a room deep down (no bed), and a village with its bell. */
    private boolean build() {
        BlockPos player = mc.player.blockPosition();
        MinecraftServer server = mc.getSingleplayerServer();
        boolean built = server != null && onServer(server, () -> {
            ServerLevel level = server.overworld();

            int x = player.getX() + 48;
            int z = player.getZ();
            int height = Math.max(150, surface(level, x, z) + 40);
            for (int dx = -2; dx <= 4; dx++) {
                for (int dz = -2; dz <= 3; dz++) place(level, new BlockPos(x + dx, height - 1, z + dz), Blocks.STONE.defaultBlockState());
            }
            sky = new BlockPos(x + 1, height, z);
            place(level, new BlockPos(x, height, z), Blocks.CHEST.defaultBlockState());
            place(level, new BlockPos(x + 1, height, z), Blocks.BARREL.defaultBlockState());
            place(level, new BlockPos(x + 2, height, z), Blocks.FURNACE.defaultBlockState());
            place(level, new BlockPos(x + 3, height, z), Blocks.ENCHANTING_TABLE.defaultBlockState());
            placeBed(level, new BlockPos(x, height, z + 2));

            int deepX = player.getX() - 48;
            for (int dx = -1; dx <= 4; dx++) {
                for (int dy = -1; dy <= 3; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        boolean wall = dx == -1 || dx == 4 || dy == -1 || dy == 3 || Math.abs(dz) == 2;
                        place(level, new BlockPos(deepX + dx, -40 + dy, z + dz), (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState());
                    }
                }
            }
            underground = new BlockPos(deepX + 1, -40, z);
            place(level, new BlockPos(deepX, -40, z), Blocks.CHEST.defaultBlockState());
            place(level, new BlockPos(deepX + 1, -40, z), Blocks.SHULKER_BOX.defaultBlockState());
            place(level, new BlockPos(deepX + 2, -40, z), Blocks.FURNACE.defaultBlockState());
            place(level, new BlockPos(deepX + 3, -40, z), Blocks.BARREL.defaultBlockState());

            int villageZ = z + 112;
            int ground = surface(level, player.getX(), villageZ);
            village = new BlockPos(player.getX() + 1, ground, villageZ);
            place(level, new BlockPos(player.getX(), ground, villageZ), Blocks.BELL.defaultBlockState());
            place(level, new BlockPos(player.getX() + 1, ground, villageZ), Blocks.CHEST.defaultBlockState());
            place(level, new BlockPos(player.getX() + 2, ground, villageZ), Blocks.FURNACE.defaultBlockState());
            placeBed(level, new BlockPos(player.getX() + 3, ground, villageZ + 1));
        });
        if (taken) test.log("base finder: a spot of the test builds holds a chest, spawner or the like: nothing there was touched, check not run");
        return built && !taken;
    }

    private static int surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4); // heights are only known for chunks that are there
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    private void placeBed(ServerLevel level, BlockPos foot) {
        BlockState bed = Blocks.BED.red().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
        place(level, foot, bed.setValue(AbstractBedBlock.PART, BedPart.FOOT));
        place(level, foot.north(), bed.setValue(AbstractBedBlock.PART, BedPart.HEAD));
    }

    /** Changes a block without letting its neighbours react, and keeps what was there. */
    private void place(ServerLevel level, BlockPos pos, BlockState state) {
        // Only the block could be put back, not what a block entity holds: such a block is left alone
        if (!replaced.containsKey(pos) && level.getBlockEntity(pos) != null) {
            taken = true;
            return;
        }
        replaced.putIfAbsent(pos, level.getBlockState(pos));
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private void removeBuilds() {
        MinecraftServer server = mc.getSingleplayerServer();
        if (replaced.isEmpty()) return;

        boolean removed = server != null && onServer(server, () -> {
            List<Map.Entry<BlockPos, BlockState>> changes = new ArrayList<>(replaced.entrySet());
            for (Map.Entry<BlockPos, BlockState> change : changes.reversed()) {
                server.overworld().setBlock(change.getKey(), change.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
        test.log("base finder: test builds taken away: " + removed + (removed ? "" : " (they are still in the world)"));
        if (removed) replaced.clear();
    }

    /** Runs something on the server thread and waits for it, but not for ever. */
    private boolean onServer(MinecraftServer server, Runnable task) {
        if (!server.isRunning()) return false;

        try {
            server.submit(task).get(5, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | TimeoutException e) {
            VitruxClient.LOG.error("[VITRUX-TEST] the server did not do its part", e);
            test.log("base finder: the server task failed: " + e);
            return false;
        }
    }

    private static byte @Nullable [] read(Path file) {
        try {
            return Files.exists(file) ? Files.readAllBytes(file) : null;
        } catch (IOException e) {
            throw new IllegalStateException("could not keep " + file, e);
        }
    }
}
