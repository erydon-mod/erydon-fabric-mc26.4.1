package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.client.model.SynapheiaSlopeConnections.Point;
import com.oliver.erydon.client.model.SynapheiaSlopeConnections.Surface;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Bake the exterior once, before Synapheia wraps the placed model. No per-block geometry work. */
final class ShallowStairModelBaker {
    private static final String DIRECTORY = "block/stairs/shallow/";
    private static final String MASTER = DIRECTORY + "shallow_stairs_";

    // A resource reload owns the sprites and all quads referring to them. Equivalent left/right
    // rotations, water states, saved halves and the straight inventory model reuse these lists.
    private final Map<TextureAtlasSprite, Map<List<Surface>, Faces>> materials = new IdentityHashMap<>();

    void register(ModelLoadingPlugin.Context context) {
        context.modifyModelOnLoad().register((model, load) -> {
            var id = load.id();
            if (!Erydon.MOD_ID.equals(id.getNamespace()) || !(model instanceof CuboidModel child)
                    || child.geometry() != null || child.parent() == null
                    || !Erydon.MOD_ID.equals(child.parent().getNamespace())
                    || !id.getPath().startsWith(DIRECTORY)) return model;
            var profile = profile(child.parent().getPath());
            if (profile == null) return model;
            UnbakedGeometry geometry = (slots, baker, state, debugName) -> {
                var parent = baker.getModel(child.parent());
                var matrix = state.transformation().getMatrix();
                var stone = slots.getMaterial("all");
                var underside = slots.getMaterial("underside");
                if (Direction.rotate(matrix, Direction.UP) != Direction.UP || stone == null
                        || (underside != null && !stone.equals(underside))) {
                    return parent.bakeTopGeometry(slots, baker, state);
                }
                var sprite = baker.materials().get(stone, debugName).sprite();
                Direction facing = Direction.rotate(matrix, profile.facing);
                var mesh = faces(sprite, ShallowStairGeometry.surfaces(profile.upper, facing, profile.shape));
                var result = new QuadCollection.Builder();
                for (var face : mesh.general) result.addUnculledFace(face.baked());
                mesh.sides.forEach((side, faces) -> {
                    for (var face : faces) result.addCulledFace(side, face.baked());
                });
                return result.build();
            };
            return new CuboidModel(geometry, child.guiLight(), child.ambientOcclusion(),
                    child.transforms(), child.textureSlots(), child.parent());
        });
    }

    // The authored templates are not all south-facing. Follow their actual rotation so that
    // world models, held items and tools all go through the same path.
    record Profile(boolean upper, Direction facing, StairsShape shape) { }

    static Profile profile(String path) {
        if (!path.startsWith(MASTER)) return null;
        boolean upper = path.endsWith("_top");
        if (!upper && !path.endsWith("_bottom")) return null;
        String corner = path.substring(MASTER.length(), path.length() - (upper ? 3 : 6));
        Direction right = upper ? Direction.EAST : Direction.SOUTH;
        return switch (corner) {
            case "" -> new Profile(upper, Direction.SOUTH, StairsShape.STRAIGHT);
            case "inner_" -> new Profile(upper, Direction.WEST, StairsShape.INNER_LEFT);
            case "outer_" -> new Profile(upper, Direction.WEST, StairsShape.OUTER_LEFT);
            case "inner_right_" -> new Profile(upper, right, StairsShape.INNER_RIGHT);
            case "outer_right_" -> new Profile(upper, right, StairsShape.OUTER_RIGHT);
            default -> null;
        };
    }

    record Faces(List<GeometryQuad> general, Map<Direction, List<GeometryQuad>> sides) {
        // FerriteCore replaces entries in the constructor. Give each model its own
        // writable map while sharing the immutable quad lists across equivalent bakes.
        Map<Direction, List<GeometryQuad>> modelSides() {
            return new EnumMap<>(sides);
        }
    }

    synchronized Faces faces(TextureAtlasSprite sprite, List<Surface> surfaces) {
        return materials.computeIfAbsent(sprite, unused -> new IdentityHashMap<>())
                .computeIfAbsent(surfaces, geometry -> bakeFaces(sprite, geometry));
    }

    private static Faces bakeFaces(TextureAtlasSprite sprite, List<Surface> surfaces) {
        var general = new ArrayList<GeometryQuad>();
        Map<Direction, List<GeometryQuad>> sides = new EnumMap<>(Direction.class);
        for (Direction face : Direction.values()) sides.put(face, new ArrayList<>());
        for (Surface surface : surfaces) {
            Direction face = surface.face;
            boolean below = false;
            for (Point p : surface.points) below |= p.y() < 0;
            // The lip is in the cell below the owner. Its neighbour cannot be inferred
            // from the owner's cull bucket. Neither the pitched face nor a riser is a cap.
            boolean cull = !below && surface.onBoundary(face);
            int cellT = below && face.getAxis().isHorizontal() ? -1 : 0;
            var data = new int[32];
            Point normal = surface.normal(null);
            float scale = 127F / (float) Math.sqrt(normal.dot(normal));
            int packed = (Math.round(normal.x() * scale) & 255)
                    | ((Math.round(normal.y() * scale) & 255) << 8)
                    | ((Math.round(normal.z() * scale) & 255) << 16);
            for (int i = 0; i < 4; i++) {
                // Match Synapheia's A-B-C-A padding. Indium can start at B when it
                // changes the AO diagonal. Iris needs three distinct tangent vertices.
                Point p = surface.points[i % surface.points.length];
                float s = SpiralStairCtmGeometry.textureS(face, p.x(), p.y(), p.z());
                float t = SpiralStairCtmGeometry.textureT(face, p.x(), p.y(), p.z()) - cellT;
                int move = i * 8;
                data[move] = Float.floatToRawIntBits(p.x());
                data[move + 1] = Float.floatToRawIntBits(p.y());
                data[move + 2] = Float.floatToRawIntBits(p.z());
                data[move + 3] = -1;
                data[move + 4] = Float.floatToRawIntBits(sprite.getU(SpiralStairCtmGeometry.u(face, s)));
                data[move + 5] = Float.floatToRawIntBits(sprite.getV(SpiralStairCtmGeometry.v(face, t)));
                data[move + 7] = packed;
            }
            (cull ? sides.get(face) : general).add(new GeometryQuad(data, -1, face, sprite, true));
        }
        sides.replaceAll((face, quads) -> List.copyOf(quads));
        return new Faces(List.copyOf(general), Map.copyOf(sides));
    }
}
