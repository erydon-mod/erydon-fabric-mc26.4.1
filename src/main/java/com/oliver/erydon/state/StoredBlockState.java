package com.oliver.erydon.state;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;

/** Read pre-upgrade states embedded in mod data. Vanilla's chunk fixer does not own these fields. */
public final class StoredBlockState {
    private StoredBlockState() {}

    public static final Codec<BlockState> CODEC = Codec.withAlternative(BlockState.CODEC,
            CompoundTag.CODEC.comapFlatMap(tag -> BlockState.CODEC.parse(NbtOps.INSTANCE, current(tag)),
                    NbtUtils::writeBlockState));

    static CompoundTag current(CompoundTag tag) {
        if (tag.contains("id") || !tag.contains("Name")) return tag;
        var copy = tag.copy();
        copy.put("id", copy.get("Name"));
        copy.remove("Name");
        if (copy.contains("Properties")) {
            copy.put("properties", copy.get("Properties"));
            copy.remove("Properties");
        }
        return copy;
    }
}
