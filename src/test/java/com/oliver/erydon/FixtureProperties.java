package com.oliver.erydon;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.concurrent.atomic.AtomicInteger;

/** Supply the required construction keys for anonymous blocks in isolated launch probes. */
public final class FixtureProperties {
    private static final AtomicInteger NEXT = new AtomicInteger();

    private FixtureProperties() {}

    /** Pre-launch runs before resource loading. Bind defaults after registering fixture items. */
    public static void bindComponents() {
        var lookup = VanillaRegistries.createWorldLookup();
        for (var pending : BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup)) {
            pending.apply();
        }
    }

    private static Identifier nextId() {
        return Identifier.fromNamespaceAndPath("erydon", "test/fixture_" + NEXT.getAndIncrement());
    }

    public static BlockBehaviour.Properties block() {
        return BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, nextId()));
    }

    public static BlockBehaviour.Properties copy(Block source) {
        return BlockBehaviour.Properties.ofFullCopy(source).setId(ResourceKey.create(Registries.BLOCK, nextId()));
    }

    public static Item.Properties item(Identifier id) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id));
    }

    public static Item.Properties item() {
        return item(nextId());
    }
}
