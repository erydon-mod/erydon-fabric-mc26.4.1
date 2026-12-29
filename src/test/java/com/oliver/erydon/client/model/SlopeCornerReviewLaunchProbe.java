package com.oliver.erydon.client.model;

import com.oliver.erydon.block.PitchedSlopeCornerLaunchProbe;
import com.oliver.erydon.block.ShallowSlopeBlock;
import com.oliver.erydon.block.SlopeBlock;
import com.oliver.erydon.block.SlopeSteepBlock;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

/** Runs slope-only checks without loading a world or another task's fixtures. */
public final class SlopeCornerReviewLaunchProbe implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            PitchedSlopeCornerLaunchProbe.run();
            fixture("glacium_slope", properties -> new SlopeBlock(properties));
            fixture("glacium_slope_shallow_lower", properties -> new ShallowSlopeBlock(properties, ShallowSlopeBlock.Variant.LOWER));
            fixture("glacium_slope_shallow_upper", properties -> new ShallowSlopeBlock(properties, ShallowSlopeBlock.Variant.UPPER));
            fixture("glacium_slope_steep_lower", properties -> new SlopeSteepBlock(properties, SlopeSteepBlock.Variant.LOWER));
            fixture("glacium_slope_steep_upper", properties -> new SlopeSteepBlock(properties, SlopeSteepBlock.Variant.UPPER));
            SlopeShapeLaunchChecks.run();
            VerticalSlopeGeometryLaunchChecks.run();
            System.out.println("ERYDON_SLOPE_CORNER_REVIEW_OK");
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static void fixture(String path, Function<Block.Properties, Block> factory) {
        Identifier id = Identifier.fromNamespaceAndPath("erydon", path);
        Block block = factory.apply(Block.Properties.ofFullCopy(Blocks.STONE).setId(ResourceKey.create(Registries.BLOCK, id)));
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        block.getStateDefinition().getPossibleStates().forEach(BlockState::initCache);
    }
}
