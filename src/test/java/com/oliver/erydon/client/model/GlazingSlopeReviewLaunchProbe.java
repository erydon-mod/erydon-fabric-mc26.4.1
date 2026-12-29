package com.oliver.erydon.client.model;

import com.oliver.erydon.block.GlazingShallowSlopeBlock;
import com.oliver.erydon.block.GlazingSlopeBlock;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.resources.Identifier;

import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

/** Exercises only the current glazing families, without opening a game window or a saved world. */
public final class GlazingSlopeReviewLaunchProbe implements PreLaunchEntrypoint {
    @Override public void onPreLaunch() {
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            runChecks();
            System.out.println("ERYDON_GLAZING_SLOPE_REVIEW_OK");
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    /** Also runs inside the ordinary check task, after its existing vanilla bootstrap. */
    public static void runChecks() throws Exception {
        for (String finish : new String[]{"tinted", "silver", "crystal", "bronze"}) {
            fixture("glazing_framed_" + finish + "_slope", GlazingSlopeBlock.class, Half.BOTTOM,
                    GlazingSlopeBlock::new);
            for (var variant : GlazingShallowSlopeBlock.Variant.values()) {
                fixture("glazing_framed_" + finish + "_shallow_slope_" + variant.name().toLowerCase(java.util.Locale.ROOT),
                        GlazingShallowSlopeBlock.class, variant == GlazingShallowSlopeBlock.Variant.UPPER ? Half.TOP : Half.BOTTOM,
                        properties -> new GlazingShallowSlopeBlock(properties, variant));
            }
        }
        com.oliver.erydon.migration.GlazingVerticalDiagonalMigrationLaunchChecks.run();
        GlazingSlopeMeshLaunchChecks.run();
        com.oliver.erydon.block.GlazingVerticalDiagonalPlacementLaunchChecks.run();
    }

    private static void fixture(String path, Class<? extends Block> expectedType, Half expectedHalf,
                                Function<BlockBehaviour.Properties, Block> factory) {
        Identifier id = Identifier.fromNamespaceAndPath("erydon", path);
        Block block;
        if (BuiltInRegistries.BLOCK.containsKey(id)) {
            block = BuiltInRegistries.BLOCK.getValue(id);
            if (!expectedType.isInstance(block) || block.defaultBlockState().getValue(BlockStateProperties.HALF) != expectedHalf) {
                throw new AssertionError("Canonical glazing fixture has the wrong block type/registered section: " + id);
            }
        } else {
            block = factory.apply(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).setId(ResourceKey.create(Registries.BLOCK, id)));
            Registry.register(BuiltInRegistries.BLOCK, id, block);
        }
        if (BuiltInRegistries.ITEM.containsKey(id)) {
            if (!(BuiltInRegistries.ITEM.getValue(id) instanceof BlockItem item) || item.getBlock() != block) {
                throw new AssertionError("Canonical glazing fixture has an unrelated item: " + id);
            }
        } else {
            Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
        }
    }
}
