package com.oliver.erydon.command;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** Optional Daedalon assembly support, without a required companion dependency. */
final class ErydonSwapBlockEntitySupport {
    private static final String FOUNTAIN_CLASS = "com.oliver.daedalon.block.FountainBasinBlock";
    private static final ClassValue<Optional<Method>> REFRESH = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            if (!FOUNTAIN_CLASS.equals(type.getName())) {
                return Optional.empty();
            }
            try {
                return Optional.of(type.getMethod("refreshAssembly", Level.class, BlockPos.class, BlockState.class));
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException("Installed Daedalon is missing fountain assembly refresh support", exception);
            }
        }
    };

    private ErydonSwapBlockEntitySupport() {
    }

    static CompoundTag swapComponents(CompoundTag original, UnaryOperator<Identifier> mapId) {
        if (original == null) {
            return null;
        }
        CompoundTag result = original.copy();
        switch (result.getStringOr("id", "")) {
            case "daedalon:fountain_basin" -> swapPart(result, "Plinth", mapId);
            case "erydon:cornice_assembly" -> {
                var cornices = result.getListOrEmpty("Cornices");
                for (int index = 0; index < cornices.size(); index++) {
                    Tag part = cornices.get(index);
                    Tag swapped = swapState(part, mapId);
                    if (part != swapped) cornices.set(index, swapped);
                }
                swapPart(result, "Cover", mapId);
            }
        }
        return result;
    }

    private static void swapPart(CompoundTag entity, String key, UnaryOperator<Identifier> mapId) {
        Tag part = entity.get(key);
        Tag swapped = swapState(part, mapId);
        if (part != swapped) entity.put(key, swapped);
    }

    // The current block state codec writes default states as bare IDs. Posed states
    // have an id and properties, while older worlds used Name and Properties.
    private static Tag swapState(Tag state, UnaryOperator<Identifier> mapId) {
        CompoundTag compound = state instanceof CompoundTag tag ? tag : null;
        String key = compound != null && compound.contains("id") ? "id" : "Name";
        Tag stored = compound == null ? state : compound.get(key);
        if (!(stored instanceof StringTag name)) return state;
        Identifier id = Identifier.tryParse(name.value());
        if (id == null) return state;
        Identifier target = mapId.apply(id);
        if (id.equals(target)) return state;
        if (compound == null) return StringTag.valueOf(target.toString());
        compound.putString(key, target.toString());
        return compound;
    }

    static void validateRefresh(BlockState state) {
        REFRESH.get(state.getBlock().getClass());
    }

    static void refreshAssembly(ServerLevel world, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof com.oliver.erydon.block.CorniceAssemblyBlock) {
            com.oliver.erydon.block.CoverBlock.refreshSharedCover(world, pos);
            com.oliver.erydon.block.CorniceAssembly.redraw(world, pos);
            return;
        }
        REFRESH.get(state.getBlock().getClass()).ifPresent(method -> {
            try {
                method.invoke(null, world, pos, state);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Could not refresh swapped Daedalon fountain assembly", exception);
            }
        });
    }
}
