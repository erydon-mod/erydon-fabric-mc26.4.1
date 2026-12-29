package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public record BlockModelId(Identifier id, String variant) {
    // Every placed state of a block shares the same empty variant in 26.4.
    private static final ConcurrentMap<Identifier, BlockModelId> PLACED = new ConcurrentHashMap<>();

    public static boolean owned(BlockState state) {
        return Erydon.MOD_ID.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace());
    }

    public static BlockModelId of(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return PLACED.computeIfAbsent(id, key -> new BlockModelId(key, ""));
    }
}
