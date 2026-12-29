package com.oliver.erydon.block.entity;

import com.oliver.erydon.block.CorniceAssembly;
import com.oliver.erydon.block.CorniceBlock;
import com.oliver.erydon.block.CoverBlock;
import com.oliver.erydon.state.StoredBlockState;
import net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.BlockPos;


/** No ticker or per-frame renderer: chunks consume the immutable contents attachment. */
public final class CorniceAssemblyBlockEntity extends BlockEntity implements RenderDataBlockEntity {
    private static final com.mojang.serialization.Codec<java.util.List<BlockState>> PARTS = StoredBlockState.CODEC.listOf();
    private volatile CorniceAssembly.Contents contents = CorniceAssembly.EMPTY;
    private volatile Snapshot snapshot;
    private record Snapshot(CorniceAssembly.Contents local, BlockState basis, CorniceAssembly.Contents world) { }

    public CorniceAssemblyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.corniceAssembly(), pos, state);
    }

    public CorniceAssembly.Contents contents() { return contents; }

    public CorniceAssembly.Contents worldContents(BlockState state) {
        CorniceAssembly.Contents local = contents;
        Snapshot cached = snapshot;
        if (cached != null && cached.local == local && cached.basis == state) return cached.world;
        CorniceAssembly.Contents result = CorniceAssembly.toWorld(local, state);
        snapshot = new Snapshot(local, state, result);
        return result;
    }

    public void setContents(CorniceAssembly.Contents worldBasis) {
        CorniceAssembly.Contents replacement = CorniceAssembly.toLocal(worldBasis, getBlockState());
        if (replacement.equals(contents)) return;
        contents = replacement;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public Object getRenderData() { return worldContents(getBlockState()); }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("Version", 1);
        output.store("Cornices", PARTS, contents.cornices());
        if (contents.cover() != null) output.store("Cover", StoredBlockState.CODEC, contents.cover());
    }

    @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);
        var parts = input.read("Cornices", PARTS).orElseGet(java.util.List::of).stream()
                .limit(CorniceAssembly.MAX_CORNICES)
                .filter(state -> state.getBlock() instanceof CorniceBlock).toList();
        BlockState cover = input.read("Cover", StoredBlockState.CODEC)
                .filter(state -> state.getBlock() instanceof CoverBlock).orElse(null);
        contents = new CorniceAssembly.Contents(parts, cover);
        if (level != null && level.isClientSide()) CorniceAssembly.redraw(level, worldPosition);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) { return saveWithoutMetadata(registries); }
}
