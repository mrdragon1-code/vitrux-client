/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.render.seedxray;

import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Material groups used for marking predicted ores. Every group knows its blocks and the base block the ore replaced at
 * generation time, which is what the simulator has to see instead of the ore when it replays world generation.
 */
public enum OreCategory {
    COAL("coal", "Coal", 0x4D4D4D, Blocks.STONE, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
    IRON("iron", "Iron", 0xD8AF93, Blocks.STONE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.RAW_IRON_BLOCK),
    COPPER("copper", "Copper", 0xE77C56, Blocks.STONE, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.RAW_COPPER_BLOCK),
    GOLD("gold", "Gold", 0xFFD700, Blocks.STONE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
    REDSTONE("redstone", "Redstone", 0xFF2A2A, Blocks.STONE, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
    LAPIS("lapis", "Lapis", 0x2E5BFF, Blocks.STONE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
    DIAMOND("diamond", "Diamond", 0x33E6FF, Blocks.STONE, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
    EMERALD("emerald", "Emerald", 0x17DD62, Blocks.STONE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
    NETHER_GOLD("nether-gold", "Nether Gold", 0xFF9F1C, Blocks.NETHERRACK, Blocks.NETHER_GOLD_ORE),
    NETHER_QUARTZ("nether-quartz", "Nether Quartz", 0xEFE6E0, Blocks.NETHERRACK, Blocks.NETHER_QUARTZ_ORE),
    ANCIENT_DEBRIS("ancient-debris", "Ancient Debris", 0xC77DFF, Blocks.NETHERRACK, Blocks.ANCIENT_DEBRIS);

    public final String settingName;
    public final String title;
    public final int rgb;
    private final Block baseBlock;
    private final Block[] blocks;

    private static final Map<Block, OreCategory> BY_BLOCK = new HashMap<>();
    private static final Map<Block, Block> BASE_OF_BLOCK = new HashMap<>();

    static {
        for (OreCategory category : values()) {
            for (Block block : category.blocks) {
                BY_BLOCK.put(block, category);
                // Deepslate variants were generated inside deepslate, everything else inside the category base block.
                BASE_OF_BLOCK.put(block, isDeepslateVariant(block) ? Blocks.DEEPSLATE : category.baseBlock);
            }
        }
    }

    /** The block texture of the plain ore, shown in the colour swatch of the settings. */
    public Identifier texture() {
        String path = BuiltInRegistries.BLOCK.getKey(blocks[0]).getPath();
        // Ancient debris has no single texture: its side is what you see when you mine it
        if (this == ANCIENT_DEBRIS) path += "_side";
        return Identifier.withDefaultNamespace("textures/block/" + path + ".png");
    }

    OreCategory(String settingName, String title, int rgb, Block baseBlock, Block... blocks) {
        this.settingName = settingName;
        this.title = title;
        this.rgb = rgb;
        this.baseBlock = baseBlock;
        this.blocks = blocks;
    }

    public static @Nullable OreCategory of(Block block) {
        return BY_BLOCK.get(block);
    }

    private static final Map<String, OreCategory> NAMES = new HashMap<>();

    static {
        for (OreCategory category : values()) {
            NAMES.put(category.settingName, category);
            NAMES.put(normalise(category.title), category);
        }

        // Common alternative and Italian names.
        String[][] aliases = {
            {"carbone", "COAL"}, {"carbon", "COAL"},
            {"ferro", "IRON"},
            {"rame", "COPPER"},
            {"oro", "GOLD"},
            {"polvere-di-redstone", "REDSTONE"}, {"polvere", "REDSTONE"},
            {"lapislazzuli", "LAPIS"}, {"lapis-lazuli", "LAPIS"},
            {"diamante", "DIAMOND"}, {"diamanti", "DIAMOND"},
            {"smeraldo", "EMERALD"}, {"smeraldi", "EMERALD"},
            {"oro-nether", "NETHER_GOLD"}, {"oro-del-nether", "NETHER_GOLD"}, {"nether-gold-ore", "NETHER_GOLD"},
            {"quarzo", "NETHER_QUARTZ"}, {"quarzo-nether", "NETHER_QUARTZ"}, {"quartz", "NETHER_QUARTZ"},
            {"debris", "ANCIENT_DEBRIS"}, {"ancient", "ANCIENT_DEBRIS"}, {"netherite", "ANCIENT_DEBRIS"}, {"detriti", "ANCIENT_DEBRIS"}, {"detriti-antichi", "ANCIENT_DEBRIS"}
        };
        for (String[] alias : aliases) NAMES.put(alias[0], valueOf(alias[1]));
    }

    private static String normalise(String text) {
        return text.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s_]+", "-");
    }

    /**
     * Finds a material from what a person typed: the setting name, the title, an alternative or Italian name, with spaces,
     * underscores or dashes, or the start of a name when it is unambiguous ("debris", "diam", "quar").
     *
     * @return the material, or {@code null} when nothing matches or the start of the name fits several materials
     */
    public static @Nullable OreCategory parse(String text) {
        String key = normalise(text);
        if (key.isEmpty()) return null;

        OreCategory exact = NAMES.get(key);
        if (exact != null) return exact;

        OreCategory match = null;
        for (Map.Entry<String, OreCategory> entry : NAMES.entrySet()) {
            if (!entry.getKey().startsWith(key)) continue;
            if (match != null && match != entry.getValue()) return null;
            match = entry.getValue();
        }
        return match;
    }

    public static @Nullable OreCategory of(BlockState state) {
        return BY_BLOCK.get(state.getBlock());
    }

    /**
     * The block world generation saw at this position before any tracked ore was placed there. Anything that is not a
     * tracked ore is returned unchanged.
     */
    public static BlockState generationBase(BlockState state) {
        Block base = BASE_OF_BLOCK.get(state.getBlock());
        if (base != null) return base.defaultBlockState();

        // Moss and dripstone blocks replace cave walls after the ores; the wall was stone.
        if (state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.DRIPSTONE_BLOCK)) return Blocks.STONE.defaultBlockState();
        // Trees, plants and snow are placed by later generation steps; when ores were placed that space was open air.
        if (isPlacedAfterOres(state)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    private static boolean isPlacedAfterOres(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.is(BlockTags.REPLACEABLE_BY_TREES)
            || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(Blocks.SNOW)
            || isCaveGrowth(state.getBlock());
    }

    /** Cave vegetation and dripstone are generated after the ores and fill space that was open cave air. */
    private static boolean isCaveGrowth(Block block) {
        return block == Blocks.POINTED_DRIPSTONE || block == Blocks.GLOW_LICHEN || block == Blocks.CAVE_VINES || block == Blocks.CAVE_VINES_PLANT
            || block == Blocks.SPORE_BLOSSOM || block == Blocks.HANGING_ROOTS || block == Blocks.MOSS_CARPET || block == Blocks.VINE
            || block == Blocks.BIG_DRIPLEAF || block == Blocks.BIG_DRIPLEAF_STEM || block == Blocks.SMALL_DRIPLEAF;
    }

    private static boolean isDeepslateVariant(Block block) {
        return block == Blocks.DEEPSLATE_COAL_ORE || block == Blocks.DEEPSLATE_IRON_ORE || block == Blocks.DEEPSLATE_COPPER_ORE
            || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE
            || block == Blocks.DEEPSLATE_DIAMOND_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE;
    }
}
