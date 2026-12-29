package com.oliver.erydon.client.model;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.world.flag.FeatureFlagSet;
import java.nio.file.Path;
import java.util.List;

final class AtlasFixtures {
    static PackResources open(Path path, PackLocationInfo info) {
        var metadata = new Pack.Metadata(Component.empty(), PackCompatibility.COMPATIBLE,
                FeatureFlagSet.of(), List.of());
        return new FilePackResources.FileResourcesSupplier(path).openResources(info, metadata).findFirst().orElseThrow();
    }
}
