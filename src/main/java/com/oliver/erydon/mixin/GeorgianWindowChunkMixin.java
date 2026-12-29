package com.oliver.erydon.mixin;

import com.oliver.erydon.state.GeorgianWindowMigration;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SerializableChunkData.class)
abstract class GeorgianWindowChunkMixin {
    @org.spongepowered.asm.mixin.Unique private CompoundTag erydon$legacyPalette;

    // Parsing and chunk construction are separate operations. Retain only sections
    // carrying the old window properties, and release them immediately after reading.
    @Inject(method = "parse", at = @At("RETURN"))
    private static void erydon$capturePalette(net.minecraft.world.level.LevelHeightAccessor height,
            net.minecraft.world.level.chunk.PalettedContainerFactory factory, CompoundTag nbt,
            CallbackInfoReturnable<SerializableChunkData> result) {
        if (result.getReturnValue() == null || !(nbt.get("sections") instanceof ListTag sections)) return;
        for (int i = 0; i < sections.size(); i++) {
            if (!(sections.get(i) instanceof CompoundTag section)
                    || !(section.get("block_states") instanceof CompoundTag states)
                    || !(states.get("palette") instanceof ListTag palette)) continue;
            for (int j = 0; j < palette.size(); j++) {
                // Bare identifiers in compact palettes cannot have authored properties.
                if (!(palette.get(j) instanceof CompoundTag state)) continue;
                var values = state.get("properties");
                if (!(values instanceof CompoundTag)) values = state.get("Properties");
                if (values instanceof CompoundTag properties && properties.contains("piece") && properties.contains("sill")) {
                    ((GeorgianWindowChunkMixin) (Object) result.getReturnValue()).erydon$legacyPalette = nbt;
                    return;
                }
            }
        }
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void erydon$restoreLockedWindows(ServerLevel world, PoiManager poi,
            net.minecraft.world.level.chunk.storage.RegionStorageInfo storage, ChunkPos pos,
            CallbackInfoReturnable<ProtoChunk> result) {
        CompoundTag legacy = erydon$legacyPalette;
        erydon$legacyPalette = null;
        if (legacy != null) GeorgianWindowMigration.capture(world, pos, legacy, result.getReturnValue());
    }
}
