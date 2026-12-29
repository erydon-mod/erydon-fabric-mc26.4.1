package com.oliver.erydon.client.model;

import com.google.gson.JsonParser;
import com.oliver.erydon.client.pom.ColumnMeshNormalTransport;
import net.fabricmc.fabric.api.util.TriState;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Verify shared-cell light sampling against the authored large-column mesh set. */
public final class ColumnMeshLightingLaunchChecks {
    private ColumnMeshLightingLaunchChecks() { }

    public static void run() throws Exception {
        var world = (BlockAndTintGetter) Proxy.newProxyInstance(BlockAndTintGetter.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> Blocks.AIR.defaultBlockState();
                    case "getBrightness" -> {
                        var p = (BlockPos) args[1];
                        yield args[0] == LightLayer.SKY ? 8 + p.getX() + p.getY() - p.getZ() : 5 + p.getX() - p.getY();
                    }
                    default -> throw new AssertionError("Unexpected mesh light query " + method);
                });
        int[] counts = new int[2];
        for (String suffix : DoubleColumnMeshBaker.SUFFIXES) {
            DoubleColumnMeshGeometry.Template template;
            try (var reader = new InputStreamReader(ColumnMeshLightingLaunchChecks.class.getResourceAsStream(
                    "/assets/erydon/meshes/large_columns/" + suffix + ".json"), StandardCharsets.UTF_8)) {
                template = DoubleColumnMeshGeometry.parse(JsonParser.parseReader(reader).getAsJsonObject());
            }
            boolean shaft = suffix.equals("pillar");
            Map<String, Integer> sharedLight = new HashMap<>();
            for (int y = 0; y < (shaft ? 3 : 2); y++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
                var owner = new BlockPos(x, y, z);
                var cell = template.cell(IndigoRenderer.INSTANCE, shaft, shaft ? 0 : y, x, z);
                int depth = ColumnMeshLighting.push(world, owner);
                try {
                    cell.mesh().forEach(quad -> {
                        require(quad.ambientOcclusion() == TriState.FALSE, "Column unexpectedly forces smooth AO");
                        require(ColumnMeshNormalTransport.isColumn(quad.tag()), "Lost column material tag");
                        ColumnMeshLighting.beginQuad(quad, true);
                        try {
                            for (int corner = 0; corner < 4; corner++) {
                                double wx = owner.getX() + (double) quad.x(corner);
                                double wy = owner.getY() + (double) quad.y(corner);
                                double wz = owner.getZ() + (double) quad.z(corner);
                                int light = ColumnMeshLighting.next();
                                require(Math.abs((light & 255) - Math.round(16 * (5 + wx - wy))) <= 1,
                                        "Block light departed from the affine fixture");
                                require(Math.abs((light >>> 16) - Math.round(16 * (7.5 + wx + wy - wz))) <= 1,
                                        "Sky light departed from the affine fixture");
                                String key = Math.round(wx * 100000) + ":" + Math.round(wy * 100000)
                                        + ":" + Math.round(wz * 100000);
                                Integer previous = sharedLight.putIfAbsent(key, light);
                                if (previous != null) {
                                    require(Math.abs((previous & 255) - (light & 255)) <= 1
                                                    && Math.abs((previous >>> 16) - (light >>> 16)) <= 1,
                                            "Shared column vertex has inconsistent lighting");
                                    counts[1]++;
                                }
                                counts[0]++;
                            }
                        } finally { ColumnMeshLighting.endQuad(quad); }
                    });
                    require(ColumnMeshLighting.sampleCount() <= 27, "Lighting sampled outside its 3x3x3 neighbourhood");
                } finally { ColumnMeshLighting.restore(depth); }
            }
        }
        require(!ColumnMeshLighting.hasScope(), "Column lighting scope leaked");
        require(counts[0] > 10_000 && counts[1] > 100, "Insufficient column mesh coverage");
        System.out.println("ERYDON_COLUMN_LIGHTING_OK cpuSampler=true vertices=" + counts[0] + " shared=" + counts[1]);
    }

    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
