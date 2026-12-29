package com.oliver.erydon.client;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.ErydonConfig;
import com.oliver.erydon.HighPolishSettings;
import com.oliver.erydon.block.AlcoveBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

/** Restart-bound preference: no settings polling, world scanning or extra render passes. */
public final class ErydonHighPolish {
    private static final HighPolishSettings ACTIVE = ErydonConfig.clientSettings().highPolish();

    private ErydonHighPolish() { }

    public static boolean usesHighPolish(String namespace, String path) {
        return PolishedStoneMaterials.enabled(ACTIVE, namespace, path);
    }

    public static HighPolishSettings activeSettings() { return ACTIVE; }

    public static boolean twoWayEnabled() { return ACTIVE.twoWayEnabled(); }


}
