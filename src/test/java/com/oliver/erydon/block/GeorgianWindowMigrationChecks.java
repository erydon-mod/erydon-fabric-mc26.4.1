package com.oliver.erydon.block;

import com.oliver.erydon.block.WindowFrenchGeorgianBlock.Piece;
import com.oliver.erydon.state.ClusterManualLockState;
import com.oliver.erydon.state.GeorgianWindowMigration;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.core.IdMapper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.ArrayList;
import java.util.List;

import static com.oliver.erydon.state.ClusterManualLockState.WINDOW_FRENCH_GEORGIAN_SCOPE;

/** Exercise legacy layouts in current block-state sections, including padded local and global palettes. */
public final class GeorgianWindowMigrationChecks {
    private static final Identifier CANONICAL = Identifier.fromNamespaceAndPath("erydon", "glacium_aged_window_french_georgian");
    private static final Identifier LEGACY = Identifier.fromNamespaceAndPath("erydon", "glacium_window_french_georgian_aged");
    private static final ChunkPos CHUNK = new ChunkPos(-2, 3);

    private GeorgianWindowMigrationChecks() {}

    public static void run() throws Exception {
        // Resolve the real mixin target before running the palette fixtures.
        net.minecraft.world.level.chunk.storage.SerializableChunkData.class.getDeclaredMethods();
        if (!BuiltInRegistries.BLOCK.containsKey(CANONICAL)) {
            Registry.register(BuiltInRegistries.BLOCK, CANONICAL,
                    new WindowFrenchGeorgianBlock(BlockBehaviour.Properties.of().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, CANONICAL)).noOcclusion().dynamicShape()));
        }
        if (!BuiltInRegistries.BLOCK.containsKey(LEGACY)) ((net.fabricmc.fabric.api.event.registry.FabricRegistry) BuiltInRegistries.BLOCK).addAlias(LEGACY, CANONICAL);
        var states = BuiltInRegistries.BLOCK.getValue(CANONICAL).getStateDefinition().getPossibleStates();
        require(states.size() == 432, "French window compact state count changed");
        for (int count : new int[]{1, 2, 17, 257}) checkSection(states, count);
        System.out.println("ERYDON_GEORGIAN_LOCK_MIGRATION_OK palettes=1,2,17,257 layouts=16 agedAlias=true legacyAndCurrentKeys=true");
    }

    private static void checkSection(List<BlockState> states, int count) {
        var ids = new IdMapper<BlockState>();
        var air = Blocks.AIR.defaultBlockState();
        ids.add(air);
        states.forEach(ids::add);
        var provider = net.minecraft.world.level.chunk.Strategy.createForBlockStates(ids);
        var codec = PalettedContainer.codecRW(BlockState.CODEC, provider, air);
        var section = new PalettedContainer<>(count == 1 ? states.get(0) : air, provider);
        var locks = new ArrayList<BlockPos>();
        for (int i = 0; i < Math.max(1, count - 1); i++) {
            // Visit non-consecutive cells on both sides of long boundaries, below Y=0.
            int cell = (i * 793 + 35) & 4095;
            int x = cell & 15, y = cell >> 8, z = (cell >> 4) & 15;
            section.set(x, y, z, states.get(i));
            locks.add(new BlockPos(-32 + x, -48 + y, 48 + z));
        }
        CompoundTag encoded = (CompoundTag) codec.encodeStart(NbtOps.INSTANCE, section)
                .getOrThrow(AssertionError::new);
        var palette = encoded.getList("palette").orElseThrow();
        require(palette.size() == count, "Unexpected palette size " + palette.size());
        // Old saves also carry piece and sill, independent of the six remaining controls.
        for (int i = 0; i < palette.size(); i++) {
            // The section codec can use an identifier alone for air and default states.
            var state = BlockState.CODEC.parse(NbtOps.INSTANCE, palette.get(i)).getOrThrow(AssertionError::new);
            if (state == air) continue;
            int index = states.indexOf(state);
            require(index >= 0, "Unknown saved window");
            var entry = NbtUtils.writeBlockState(state);
            palette.set(i, entry);
            if ((index & 1) == 0) entry.putString("id", LEGACY.toString());
            // Sixteen different old rows can decode to one compact BlockState.
            // Their packed cell indices must still recover sixteen distinct locks.
            if (count == 17) entry.put("properties", NbtUtils.writeBlockState(states.get(0)).getCompound("properties").orElseThrow());
            var properties = entry.getCompound("properties").orElseThrow();
            properties.putString("piece", Piece.values()[(index % 16) / 2].getSerializedName());
            properties.putString("sill", Boolean.toString((index & 1) != 0));
        }
        var loaded = codec.parse(NbtOps.INSTANCE, encoded)
                .getOrThrow(AssertionError::new);
        checkCapture(states, locks, encoded, loaded);

        // The same decoded section may also have a pre-upgrade source palette.
        var legacyPalette = new ListTag();
        for (var tag : palette) {
            var legacy = new CompoundTag();
            if (tag instanceof CompoundTag entry) {
                legacy.putString("Name", entry.getString("id").orElseThrow());
                legacy.put("Properties", entry.getCompound("properties").orElseThrow());
            } else {
                legacy.putString("Name", tag.asString().orElseThrow());
            }
            legacyPalette.add(legacy);
        }
        encoded.put("palette", legacyPalette);
        checkCapture(states, locks, encoded, loaded);
    }

    private static void checkCapture(List<BlockState> states, List<BlockPos> locks, CompoundTag encoded,
                                     PalettedContainer<BlockState> loaded) {
        int count = encoded.getList("palette").orElseThrow().size();
        var air = Blocks.AIR.defaultBlockState();
        CompoundTag sectionNbt = new CompoundTag();
        sectionNbt.putByte("Y", (byte) -3);
        sectionNbt.put("block_states", encoded);
        ListTag sections = new ListTag();
        sections.add(sectionNbt);
        CompoundTag chunk = new CompoundTag();
        chunk.put("sections", sections);

        BlockPos outside = locks.get(0).east(16);
        var saved = new CompoundTag();
        var scopes = new CompoundTag();
        saved.put("locks", scopes);
        var savedPositions = new ArrayList<>(locks);
        savedPositions.add(outside);
        scopes.putLongArray(WINDOW_FRENCH_GEORGIAN_SCOPE, savedPositions.stream().mapToLong(BlockPos::asLong).toArray());
        var storage = ClusterManualLockState.parse(saved);
        require(storage.georgianLayout(locks.get(0)) == 17, "An old lock needs a layout");
        GeorgianWindowMigration.capture(storage, CHUNK, chunk, pos -> air);
        require(!storage.isDirty(), "A stale lock must not migrate a different block");
        if (count > 1) {
            var words = encoded.getLongArray("data").orElseThrow();
            encoded.putLongArray("data", new long[0]);
            GeorgianWindowMigration.capture(storage, CHUNK, chunk, pos -> states.get(0));
            require(!storage.isDirty(), "Truncated section data was treated as a valid row");
            encoded.putLongArray("data", words);
        }
        GeorgianWindowMigration.capture(storage, CHUNK, chunk, pos ->
                loaded.get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15));
        require(storage.isDirty(), "Newly preserved layouts must be saved");
        var reload = ClusterManualLockState.parse(storage.save(new CompoundTag()));
        for (int i = 0; i < locks.size(); i++) {
            BlockPos at = locks.get(i);
            require(loaded.get(at.getX() & 15, at.getY() & 15, at.getZ() & 15) == states.get(count == 17 ? 0 : i),
                    "Compact codec changed hinge, corner, facing, open, glass or sill side");
            require(reload.georgianLayout(at) == 1 + i % 16, "Lost manual layout at " + at);
        }
        require(reload.georgianLayout(outside) == 17, "Loading one chunk changed another chunk's lock");
        require(reload.georgianLayout(new BlockPos(-32, -48, 48)) == 0, "Automatic window gained a lock");
        GeorgianWindowMigration.capture(reload, CHUNK, chunk, pos -> {
            throw new AssertionError("A saved override must not be recomputed");
        });
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
