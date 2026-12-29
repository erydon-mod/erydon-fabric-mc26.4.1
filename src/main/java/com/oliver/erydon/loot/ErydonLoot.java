package com.oliver.erydon.loot;

/** Retain the original entry point for integrations using the loot subpackage. */
public final class ErydonLoot {
    public static void init() {
        com.oliver.erydon.ErydonLoot.init();
    }

    private ErydonLoot() {}
}
