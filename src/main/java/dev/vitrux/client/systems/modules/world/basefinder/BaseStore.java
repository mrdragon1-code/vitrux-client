/*
 * This file is part of the Vitrux Client distribution, a fork of Meteor Client (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development and Vitrux Client contributors. Licensed under GPL-3.0.
 */

package dev.vitrux.client.systems.modules.world.basefinder;

import com.google.gson.Gson;
import dev.vitrux.client.VitruxClient;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Place;
import dev.vitrux.client.systems.modules.world.basefinder.BaseAreas.Terrain;
import dev.vitrux.client.systems.modules.world.basefinder.BaseScanner.ChunkHits;
import dev.vitrux.client.systems.modules.world.basefinder.BaseScanner.Kind;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * What Base Finder remembers about one dimension of one world or server: the relevant blocks of every chunk that has any,
 * what the world said about the places found, the spots the user does not want to hear about and the places already
 * announced.
 */
final class BaseStore {
    private static final Gson GSON = new Gson();

    final Long2ObjectOpenHashMap<ChunkHits> chunks = new Long2ObjectOpenHashMap<>();
    /** Packed position of a place's spot to what was last seen there. */
    final Long2ObjectOpenHashMap<Place> places = new Long2ObjectOpenHashMap<>();
    final LongArrayList ignored = new LongArrayList();
    final LongArrayList alerted = new LongArrayList();
    /** False when the file is there but could not be read: nothing may be written over it. */
    boolean writable = true;

    private record SavedChunk(long chunk, long[] blocks, byte[] kinds) {
    }

    private record SavedPlace(long spot, Terrain terrain, boolean igloos, boolean deepDark) {
    }

    /** A copy of everything, which another thread can write while the game goes on. */
    record Saved(List<SavedChunk> chunks, List<SavedPlace> places, long[] ignored, long[] alerted) {
    }

    /** @return what the file holds; empty when there is none. A damaged file is set aside, an unreadable one left alone. */
    static BaseStore load(Path file) {
        if (!Files.exists(file)) return new BaseStore();

        String text;
        try {
            text = Files.readString(file);
        } catch (CharacterCodingException e) {
            return setAside(file, e);
        } catch (IOException e) {
            VitruxClient.LOG.error("[VITRUX-BASES] could not read {}, left as it is", file, e);
            return untouchable();
        }

        try {
            Saved saved = GSON.fromJson(text, Saved.class);
            BaseStore store = new BaseStore();

            for (SavedChunk chunk : saved.chunks()) {
                ChunkHits hits = new ChunkHits();
                for (int i = 0; i < chunk.blocks().length; i++) {
                    byte kind = chunk.kinds()[i];
                    // A newer build may have written kinds this one does not know
                    if (kind >= 0 && kind < Kind.values().length) hits.blocks.put(chunk.blocks()[i], kind);
                }
                store.chunks.put(chunk.chunk(), hits);
            }
            for (SavedPlace place : saved.places()) {
                Terrain terrain = place.terrain() == null ? Terrain.UNKNOWN : place.terrain();
                store.places.put(place.spot(), new Place(terrain, place.igloos(), place.deepDark()));
            }
            store.ignored.addElements(0, saved.ignored());
            store.alerted.addElements(0, saved.alerted());
            return store;
        } catch (RuntimeException e) {
            return setAside(file, e);
        }
    }

    private static BaseStore setAside(Path file, Exception cause) {
        Path aside = file.resolveSibling(file.getFileName() + "." + System.currentTimeMillis() + ".bad");
        VitruxClient.LOG.error("[VITRUX-BASES] {} is damaged, kept as {}", file, aside.getFileName(), cause);
        try {
            Files.move(file, aside);
            return new BaseStore();
        } catch (IOException e) {
            VitruxClient.LOG.error("[VITRUX-BASES] could not set {} aside, left as it is", file, e);
            return untouchable();
        }
    }

    private static BaseStore untouchable() {
        BaseStore store = new BaseStore();
        store.writable = false;
        return store;
    }

    Saved snapshot() {
        List<SavedChunk> savedChunks = new ArrayList<>(chunks.size());
        for (Long2ObjectMap.Entry<ChunkHits> entry : chunks.long2ObjectEntrySet()) {
            ChunkHits hits = entry.getValue();
            long[] blocks = new long[hits.blocks.size()];
            byte[] kinds = new byte[hits.blocks.size()];
            int i = 0;
            for (Long2ByteMap.Entry block : hits.blocks.long2ByteEntrySet()) {
                blocks[i] = block.getLongKey();
                kinds[i++] = block.getByteValue();
            }
            savedChunks.add(new SavedChunk(entry.getLongKey(), blocks, kinds));
        }

        List<SavedPlace> savedPlaces = new ArrayList<>(places.size());
        for (Long2ObjectMap.Entry<Place> entry : places.long2ObjectEntrySet()) {
            Place place = entry.getValue();
            savedPlaces.add(new SavedPlace(entry.getLongKey(), place.terrain(), place.igloos(), place.deepDark()));
        }

        return new Saved(savedChunks, savedPlaces, ignored.toLongArray(), alerted.toLongArray());
    }

    /**
     * Writes next to the file first, so that a game that dies while writing leaves the old one whole.
     *
     * @return whether the file now holds the snapshot
     */
    static boolean write(Path file, Saved saved) {
        try {
            Files.createDirectories(file.getParent());
            Path written = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(written)) {
                GSON.toJson(saved, writer);
            }
            try {
                Files.move(written, file, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException _) {
                Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException | RuntimeException e) {
            VitruxClient.LOG.error("[VITRUX-BASES] could not write {}", file, e);
            return false;
        }
    }
}
