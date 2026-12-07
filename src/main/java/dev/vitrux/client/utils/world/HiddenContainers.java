/*
 * This file is part of the Vitrux Client distribution.
 */

package dev.vitrux.client.utils.world;

import dev.vitrux.client.settings.StorageBlockListSetting;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Containers that a server-side anti-xray hid from the block data of a chunk packet but still lists in the packet's
 * block entity list. The vanilla client drops such an entry because the block it was sent has no block entity, so the
 * position is recorded here, together with the block that was sent, while the packet is handled.
 * <p>
 * Everything runs on the main thread. The registry belongs to one {@link ClientLevel}; a new level (join, reconnect or
 * dimension change) starts it empty.
 */
public final class HiddenContainers {
    private static final Set<BlockEntityType<?>> TYPES = Set.of(StorageBlockListSetting.STORAGE_BLOCKS);

    private static final Long2ObjectMap<List<Hidden>> CHUNKS = new Long2ObjectOpenHashMap<>();
    private static WeakReference<ClientLevel> owner = new WeakReference<>(null);

    private HiddenContainers() {
    }

    private record Hidden(BlockPos pos, BlockState sent) {
    }

    private static void bind(ClientLevel level) {
        if (owner.get() == level) return;

        CHUNKS.clear();
        owner = new WeakReference<>(level);
    }

    /** Reads the block entity list of a chunk packet that has just been applied to {@code chunk}. */
    public static void onChunk(ClientLevel level, ClientboundLevelChunkWithLightPacket packet, LevelChunk chunk) {
        bind(level);

        List<Hidden> found = new ArrayList<>();

        packet.chunkData().forEachBlockEntityTag(packet.x(), packet.z(), (pos, type, tag) -> {
            // getBlockEntities() only reads; getBlockEntity(pos) would create a missing block entity
            if (!TYPES.contains(type) || chunk.getBlockEntities().containsKey(pos)) return;

            // The position object is reused by the packet for every entry
            found.add(new Hidden(pos.immutable(), chunk.getBlockState(pos)));
        });

        long key = ChunkPos.pack(packet.x(), packet.z());

        if (found.isEmpty()) CHUNKS.remove(key);
        else CHUNKS.put(key, found);
    }

    /** Forgets the containers of a chunk the server unloaded. */
    public static void unload(int chunkX, int chunkZ) {
        CHUNKS.remove(ChunkPos.pack(chunkX, chunkZ));
    }

    /**
     * Calls {@code action} for every hidden container still in a loaded chunk. An entry is dropped once its block no
     * longer is the one the server sent: the container was mined or revealed, and a revealed one has a block entity of
     * its own that the storage ESP can see.
     */
    public static void forEach(ClientLevel level, Consumer<BlockPos> action) {
        bind(level);

        Iterator<Long2ObjectMap.Entry<List<Hidden>>> chunks = CHUNKS.long2ObjectEntrySet().iterator();

        while (chunks.hasNext()) {
            Long2ObjectMap.Entry<List<Hidden>> entry = chunks.next();
            long key = entry.getLongKey();

            if (!level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key))) {
                chunks.remove();
                continue;
            }

            List<Hidden> hidden = entry.getValue();
            hidden.removeIf(h -> level.getBlockState(h.pos()) != h.sent());

            if (hidden.isEmpty()) {
                chunks.remove();
                continue;
            }

            for (Hidden h : hidden) action.accept(h.pos());
        }
    }
}
