package com.oliver.erydon.client.model;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.server.packs.resources.ResourceMetadata;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Real pendant source models baked by vanilla, without a window or a world. */
public final class PendantUvLaunchChecks {
    private static final String PREFIX = "block/light/pendant/";
    private static final float EPSILON = 0.000001F;
    private static final String[] MATERIALS = {"borealis", "gelastrum", "mielonyx", "selenephos"};
    private static final String[] FRAMES = {"bronze", "silver"};

    private PendantUvLaunchChecks() { }

    public static void run() {
        SourceModels sources = new SourceModels();
        int checkedQuads = 0;
        int sodiumQuads = 0;
        int wrappers = 0;
        for (String size : new String[]{"small", "large"}) {
            Identifier masterId = id("light_pendant_" + size);
            var master = TestModelBaker.resolve(masterId, sources::resolve);
            checkSourceCounts(master, size);
            for (String material : MATERIALS) for (String frame : FRAMES) {
                Identifier wrapperId = id(material + "_diaphanes_light_pendant_" + size + "_" + frame);
                var wrapper = TestModelBaker.resolve(wrapperId, sources::resolve);
                require(wrapper.getElements().equals(master.getElements()),
                        wrapperId + " no longer inherits the shared pendant geometry");
                Map<String, Identifier> textures = Map.of(
                        "stone", Identifier.fromNamespaceAndPath("erydon", "block/" + material + "_diaphanes_block"),
                        "metal", Identifier.fromNamespaceAndPath("erydon", "block/cover_" + frame + "_gloss"),
                        "bulb", Identifier.fromNamespaceAndPath("erydon", "block/glazing_silver"));
                for (var element : wrapper.getElements()) for (var face : element.faces().values()) {
                    require(face.texture().startsWith("#"), wrapperId + " lost a material reference");
                    Identifier expected = textures.get(face.texture().substring(1));
                    require(expected != null && expected.equals(wrapper.resolveSprite(face.texture()).sprite()),
                            wrapperId + " resolves the wrong material for " + face.texture());
                }
                require(textures.get("stone").equals(wrapper.resolveSprite("particle").sprite()),
                        wrapperId + " resolves the wrong particle material");
                wrappers++;
            }
            for (int resolution : new int[]{16, 32, 64}) {
                try (var contents = new SpriteContents(Identifier.fromNamespaceAndPath("erydon", "pendant_uv_" + resolution),
                        new FrameSize(resolution, resolution), new NativeImage(resolution, resolution, false))) {
                    TextureAtlasSprite sprite = new AtlasSprite(contents, resolution);
                    require(ModelParts.shrink(sprite) == 4.0F / (resolution * 8),
                            "Pendant proof must use the natural atlas scale");
                    if (FabricLoader.getInstance().isModLoaded("sodium")) {
                        sodiumQuads += checkBakedFaces(masterId, master, sprite, resolution);
                    }
                    checkedQuads += checkBakedFaces(masterId, master, sprite, resolution);
                }
            }
        }
        require(wrappers == 16, "Expected all material/frame wrappers for both pendant sizes");
        require(checkedQuads == (1159 + 4529) * 12, "Pendant baked face count changed");
        require(sodiumQuads == 0 || sodiumQuads == checkedQuads, "Incomplete Sodium pendant proof");
        System.out.println("ERYDON_PENDANT_UVS_OK: " + checkedQuads + " vanilla quads, " + sodiumQuads
                + " Sodium quads; 16 inherited material/frame wrappers; 16/32/64px; four Y rotations; negative controls detected");
    }

    private static int checkBakedFaces(Identifier masterId, ArchitecturalModel master, TextureAtlasSprite sprite, int resolution) {
        int checkedQuads = 0;
        require(sprite.getU0() > 0 && sprite.getU1() < 1
                        && sprite.getV0() > 0 && sprite.getV1() < 1,
                "Pendant test sprite must occupy an interior atlas region");
        for (int yaw : new int[]{0, 90, 180, 270}) {
            BlockModelRotation rotation = BlockModelRotation.get(com.mojang.math.Quadrant.fromXYAngles(com.mojang.math.Quadrant.R0, com.mojang.math.Quadrant.parseJson(yaw)));
            var factory = master;
            int elementIndex = 0;
            for (var element : master.getElements()) {
                for (var entry : element.faces().entrySet()) {
                    GeometryQuad quad = factory.bake(element.from(), element.to(), entry.getValue(), sprite,
                            entry.getKey(), rotation, element.rotation(), element.shadeDirectionOverride());
                    require(insideSprite(quad, sprite), masterId + " element " + elementIndex
                            + " face " + entry.getKey() + " escapes its " + resolution
                            + "px atlas sprite after Y=" + yaw);
                    checkedQuads++;
                }
                elementIndex++;
            }
            checkNegativeControls(factory, sprite, rotation, resolution, yaw);
        }
        return checkedQuads;
    }

    private static void checkSourceCounts(ArchitecturalModel model, String size) {
        boolean large = size.equals("large");
        require(model.getElements().size() == (large ? 848 : 218), size + " pendant geometry count changed");
        Map<String, Integer> materials = new HashMap<>();
        Map<String, Integer> cullFaces = new HashMap<>();
        for (var element : model.getElements()) for (var face : element.faces().values()) {
            materials.merge(face.texture(), 1, Integer::sum);
            cullFaces.merge(face.cullForDirection() == null ? "none" : face.cullForDirection().getSerializedName(), 1, Integer::sum);
        }
        require(materials.equals(large ? Map.of("#metal", 2833, "#stone", 1536, "#bulb", 160)
                        : Map.of("#metal", 735, "#stone", 384, "#bulb", 40)),
                size + " pendant material/face counts changed");
        require(cullFaces.equals(large ? Map.of("none", 131, "up", 8, "down", 88, "east", 1080,
                        "north", 1061, "west", 1429, "south", 732)
                        : Map.of("none", 1119, "up", 8, "down", 32)),
                size + " pendant cullface counts changed");
    }

    private static void checkNegativeControls(ArchitecturalModel factory, TextureAtlasSprite sprite,
                                               BlockModelRotation rotation, int resolution, int yaw) {
        // These are the two original failure classes: a chart crossing V=0 and one above V=16.
        var negative = TestModelBaker.read("""
                {"elements":[{"from":[0,0,0],"to":[16,16,16],"faces":{
                  "south":{"texture":"#stone","uv":[0,-1,16,3]},
                  "north":{"texture":"#bulb","uv":[2,18,2,19]}
                }}]}
                """);
        for (var element : negative.getElements()) for (var entry : element.faces().entrySet()) {
            try {
                GeometryQuad quad = factory.bake(element.from(), element.to(), entry.getValue(), sprite, entry.getKey(),
                        rotation, element.rotation(), element.shadeDirectionOverride());
                require(!insideSprite(quad, sprite), "Pendant UV negative control was missed for " + entry.getKey()
                        + ", " + resolution + "px, Y=" + yaw);
            } catch (IllegalArgumentException failure) {
                // Vanilla now rejects off-sprite charts when it computes face transparency.
                if (!String.valueOf(failure.getMessage()).startsWith("Cannot compute translucency out of bounds:")) throw failure;
            }
        }
    }

    private static boolean insideSprite(GeometryQuad quad, TextureAtlasSprite sprite) {
        int[] vertices = quad.getVertices();
        int stride = vertices.length / 4;
        for (int vertex = 0; vertex < 4; vertex++) {
            float u = Float.intBitsToFloat(vertices[vertex * stride + 4]);
            float v = Float.intBitsToFloat(vertices[vertex * stride + 5]);
            if (!Float.isFinite(u) || !Float.isFinite(v)
                    || u < sprite.getU0() - EPSILON || u > sprite.getU1() + EPSILON
                    || v < sprite.getV0() - EPSILON || v > sprite.getV1() + EPSILON) return false;
        }
        return true;
    }

    private static Identifier id(String name) { return Identifier.fromNamespaceAndPath("erydon", PREFIX + name); }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class SourceModels {
        private final Map<Identifier, CuboidModel> models = new HashMap<>();

        CuboidModel resolve(Identifier id) {
            require(id.getNamespace().equals("erydon"), "Unexpected pendant parent namespace " + id);
            return models.computeIfAbsent(id, key -> {
                String resource = "assets/" + key.getNamespace() + "/models/" + key.getPath() + ".json";
                var stream = PendantUvLaunchChecks.class.getClassLoader().getResourceAsStream(resource);
                require(stream != null, "Missing pendant source " + key);
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    CuboidModel model = CuboidModel.fromStream(reader);
                    return model;
                } catch (IOException exception) {
                    throw new UncheckedIOException("Could not read pendant source " + key, exception);
                }
            });
        }
    }

    private static class AtlasSprite extends TextureAtlasSprite {
        AtlasSprite(SpriteContents contents, int resolution) {
            super(Identifier.fromNamespaceAndPath("erydon", "pendant_uv_atlas"), contents,
                    resolution * 8, resolution * 8, resolution * 2, resolution * 3, 0);
        }
    }
}
