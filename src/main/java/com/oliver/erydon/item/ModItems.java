package com.oliver.erydon.item;

import com.oliver.erydon.Erydon;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

public final class ModItems {

    public static final Item EMBLEM = Registry.register(
            BuiltInRegistries.ITEM,
            Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "emblem"),
            new Item(new Item.Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "emblem"))))
    );

    private ModItems() {}

    public static void register() {
        // forces class load (and therefore registration)
    }
}
