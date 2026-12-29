package com.oliver.erydon.block;

import com.oliver.erydon.FixtureProperties;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;

import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static com.oliver.erydon.block.DoubleColumnRepairLaunchProbe.require;
import static com.oliver.erydon.block.WideArchLaunchProbe.verifiedShapeCache;

/** Property values may be shared across stones, but transitions must stay on the selected stone. */
final class SharedStateLaunchChecks {
    private SharedStateLaunchChecks() { }

    static void run() throws Exception {
        pair("wall_georgian", 5184, () -> new DiagonalWallBlock(FixtureProperties.block()), null);
        pair("ektabron", 1792, () -> new EktabronBlock(FixtureProperties.block()),
                state -> state.setValue(EktabronBlock.PART, 223).setValue(EktabronBlock.WATERLOGGED, true));
        pair("window_arch", 768, () -> new WindowArchBlock(FixtureProperties.block().noOcclusion()),
                state -> state.setValue(WindowArchBlock.OPEN, true).setValue(WindowArchBlock.SILL, true));
        pair("column_square", 128, () -> new ColumnBlock(FixtureProperties.block()),
                state -> state.setValue(ColumnBlock.PART, ColumnBlock.ColumnPart.CAPITAL));
        pair("column_circular", 128, () -> new ColumnBlock(FixtureProperties.block().noOcclusion()),
                state -> state.setValue(ColumnBlock.BASE_ORIENTATION, ColumnBlock.Orientation.DIAGONAL));
        pair("column_circular_pilaster", 512, () -> new CircularPilasterBlock(FixtureProperties.block().noOcclusion()),
                state -> state.setValue(CircularPilasterBlock.FACING, Direction.WEST));
    }

    private static void pair(String suffix, int count, Supplier<Block> create, UnaryOperator<BlockState> shape)
            throws Exception {
        Block first = Registry.register(BuiltInRegistries.BLOCK, Identifier.fromNamespaceAndPath("erydon", "borealis_" + suffix), create.get());
        Block second = Registry.register(BuiltInRegistries.BLOCK, Identifier.fromNamespaceAndPath("erydon", "brectite_" + suffix), create.get());
        verifyStates(first, second, count);
        if (shape != null) {
            require(verifiedShapeCache(shape.apply(first.defaultBlockState()))
                            == verifiedShapeCache(shape.apply(second.defaultBlockState())),
                    "Equivalent stones duplicated a shape cache for " + suffix);
        }
    }

    static void verifyStates(Block first, Block second, int count) throws Exception {
        var source = first.getStateDefinition().getPossibleStates();
        var target = second.getStateDefinition().getPossibleStates();
        var id = BuiltInRegistries.BLOCK.getKey(second);
        require(source.size() == count && target.size() == count, "State count changed for " + id);
        boolean ferrite = FabricLoader.getInstance().isModLoaded("ferritecore");
        boolean pooled = !ferrite && Boolean.parseBoolean(System.getProperty("erydon.arch.sharePropertyMaps", "true"));
        var values = StateHolder.class.getDeclaredField("propertyValues");
        values.setAccessible(true);
        var neighbors = StateHolder.class.getDeclaredField("neighbors");
        neighbors.setAccessible(true);
        require(neighbors.get(second.defaultBlockState()) instanceof Object[][], "Missing transitions for " + id);

        // Rebuild each matching state through with(), including high part indices and unusual wall connections.
        for (int i = 0; i < count; i++) {
            BlockState original = source.get(i), expected = target.get(i);
            if (pooled) require(values.get(original) == values.get(expected), "Duplicate property arrays for " + id);
            BlockState actual = second.defaultBlockState();
            for (Property<?> property : first.getStateDefinition().getProperties()) {
                actual = copyProperty(actual, original, property);
            }
            require(original.is(first) && actual.is(second) && actual == expected,
                    "Material transition changed owner or canonical state for " + id + " at state " + i);
            // FerriteCore's FastMapEntryMap uses object identity for equals().
            // Compare the complete property set and each value across materials.
            var properties = first.getStateDefinition().getProperties();
            require(original.getValues().count() == properties.size() && actual.getValues().count() == properties.size(),
                    "Property count changed for " + id + " at state " + i);
            for (Property<?> property : properties) {
                var value = original.getValue(property);
                require(value.equals(actual.getValue(property)),
                        "Material transition changed " + property.getName() + " for " + id + " at state " + i);
            }
        }
    }

    private static <T extends Comparable<T>> BlockState copyProperty(BlockState target, BlockState source, Property<T> key) {
        return target.setValue(key, source.getValue(key));
    }
}
