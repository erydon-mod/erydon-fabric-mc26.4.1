package com.oliver.erydon.state;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class ClusterMigrationState extends SavedData {

    private static final String DATA_KEY = "erydon_cluster_migration";
    private static final net.minecraft.world.level.saveddata.SavedDataType<ClusterMigrationState> TYPE =
            new net.minecraft.world.level.saveddata.SavedDataType<>(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("erydon", DATA_KEY),
                    ClusterMigrationState::new, CompoundTag.CODEC.xmap(
                            ClusterMigrationState::parse, state -> state.save(new CompoundTag())),
                    null);
    private static final String VERSION_TAG = "version";
    private static final String CHUNKS_TAG = "processed_chunks";

    private int version;
    private final Map<String, Set<Long>> processedChunksByDimension = new HashMap<>();

    public static ClusterMigrationState get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(TYPE);
    }

    public static ClusterMigrationState parse(CompoundTag nbt) {
        ClusterMigrationState state = new ClusterMigrationState();
        state.version = nbt.getIntOr(VERSION_TAG, 0);

        CompoundTag processedChunks = nbt.getCompoundOrEmpty(CHUNKS_TAG);
        for (String dimension : processedChunks.keySet()) {
            long[] encodedChunks = processedChunks.getLongArray(dimension).orElseGet(() -> new long[0]);
            if (encodedChunks.length == 0) {
                continue;
            }

            Set<Long> chunks = new HashSet<>(encodedChunks.length);
            for (long encodedChunk : encodedChunks) {
                chunks.add(encodedChunk);
            }
            state.processedChunksByDimension.put(dimension, chunks);
        }

        return state;
    }

    public boolean ensureVersion(int targetVersion) {
        if (version == targetVersion) {
            return false;
        }

        version = targetVersion;
        processedChunksByDimension.clear();
        setDirty();
        return true;
    }

    public boolean isChunkProcessed(ServerLevel world, ChunkPos chunkPos) {
        Set<Long> processedChunks = processedChunksByDimension.get(dimensionKey(world));
        return processedChunks != null && processedChunks.contains(chunkPos.pack());
    }

    public void markChunkProcessed(ServerLevel world, ChunkPos chunkPos) {
        Set<Long> processedChunks = processedChunksByDimension.computeIfAbsent(
                dimensionKey(world),
                ignored -> new HashSet<>()
        );

        if (processedChunks.add(chunkPos.pack())) {
            setDirty();
        }
    }

    public CompoundTag save(CompoundTag nbt) {
        nbt.putInt(VERSION_TAG, version);

        CompoundTag processedChunks = new CompoundTag();
        for (Map.Entry<String, Set<Long>> entry : new TreeMap<>(processedChunksByDimension).entrySet()) {
            if (entry.getValue().isEmpty()) {
                continue;
            }

            long[] encodedChunks = entry.getValue().stream()
                    .mapToLong(Long::longValue)
                    .sorted()
                    .toArray();
            processedChunks.putLongArray(entry.getKey(), encodedChunks);
        }

        nbt.put(CHUNKS_TAG, processedChunks);
        return nbt;
    }

    private static String dimensionKey(ServerLevel world) {
        return world.dimension().identifier().toString();
    }
}
