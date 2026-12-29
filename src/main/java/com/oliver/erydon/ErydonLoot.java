package com.oliver.erydon;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public final class ErydonLoot {

    private static boolean registered;

    public static synchronized void init() {
        if (registered) return;
        LootTableEvents.REPLACE.register((key, original, source, registries) -> {
            Identifier id = key.identifier();
            // Only touch our own tables
            // Assumes you have public static final String MOD_ID = "erydon" in Erydon.java
            if (!id.getNamespace().equals(Erydon.MOD_ID)) {
                return null;
            }

            // Only block loot tables: erydon:blocks/<block_name>
            if (!id.getPath().startsWith("blocks/")) {
                return null;
            }

            // If a real loot table exists (JSON or datapack), leave it alone
            if (original != LootTable.EMPTY) {
                return null;
            }

            // erydon:blocks/aganite_block -> erydon:aganite_block
            String blockPath = id.getPath().substring("blocks/".length());
            Identifier blockId = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, blockPath);
            Block block = BuiltInRegistries.BLOCK.getValue(blockId);

            // Unknown id? Don't crash, just skip.
            if (block == Blocks.AIR) {
                return null;
            }

            LootPool.Builder pool = LootPool.lootPool()
                    .add(LootItem.lootTableItem(block))
                    .when(ExplosionCondition.survivesExplosion());

            return LootTable.lootTable()
                    .setParamSet(LootContextParamSets.BLOCK)
                    .withPool(pool)
                    .build();
        });
        registered = true;
    }

    private ErydonLoot() {
        // no instantiation
    }
}
