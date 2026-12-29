package com.oliver.erydon.client.model;

import com.google.gson.JsonParser;
import com.oliver.erydon.block.CollisionShapeChecks;
import com.oliver.erydon.block.CorniceBlock;
import com.oliver.erydon.block.CorniceConnections;
import com.oliver.erydon.migration.ErydonIdMigration;
import com.oliver.erydon.util.ErydonIdNaming;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import java.lang.reflect.Proxy;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Production vanilla baking, reworked profiles, Fabric replay and physical selection bounds. */
public final class CorniceMeshLaunchChecks {
    private static int vertices, productionReplays;
    private CorniceMeshLaunchChecks() { }

    public static void verify(BlockGetter world, BlockState state, BlockPos owner) throws Exception {
        Identifier block = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String legacy = ErydonIdNaming.withoutAged(ErydonIdMigration.legacyResourcePath(block.getPath()));
        String style = legacy.substring(legacy.indexOf("_cornice_") + 9);
        String path = "block/cornice/" + style + "/cornice_" + style + "_straight";
        var stream = CorniceMeshLaunchChecks.class.getClassLoader().getResourceAsStream("assets/erydon/models/" + path + ".json");
        require(stream != null, "Missing cornice parent " + path);
        ArchitecturalModel model;
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var json=JsonParser.parseReader(reader).getAsJsonObject();
            var textures=new com.google.gson.JsonObject();textures.addProperty("stone","erydon:cornice_probe");json.add("textures",textures);
            model=TestModelBaker.read(json.toString());
        }
        try (var contents = new SpriteContents(Identifier.fromNamespaceAndPath("erydon", "cornice_probe"), new FrameSize(16, 16),
                new NativeImage(16, 16, false))) {
            TextureAtlasSprite sprite = new TestSprite(contents);
            List<GeometryQuad> source = new ArrayList<>();

            for (var element : model.getElements()) for (var face : element.faces().entrySet()) {
                source.add(model.bake(element.from(), element.to(), face.getValue(), sprite, face.getKey(), BlockModelRotation.IDENTITY,
                        element.rotation(), element.shadeDirectionOverride()));
            }
            List<GeometryQuad> volumes = CorniceProfileVolumes.bake(model, ignored -> sprite, Identifier.fromNamespaceAndPath("erydon", path));
            var shape = state.getShape(world, owner);
            var outlineBoxes = shape.toAabbs();
            CollisionShapeChecks.check(shape, state.getCollisionShape(world, owner));
            var builder = IndigoRenderer.INSTANCE.mutableMesh();
            var emitter = builder.emitter();
            var components = CorniceConnections.components(world, state, owner);
            for (var segment : components) {
                for (GeometryQuad quad : CorniceAngledGeometry.fit(source, volumes, segment)) {
                    for (int vertex = 0; vertex < 4; vertex++) {
                        int relative = vertex * 8;
                        int[] data = quad.getVertices();
                        double x = Float.intBitsToFloat(data[relative]), y = Float.intBitsToFloat(data[relative + 1]), z = Float.intBitsToFloat(data[relative + 2]);
                        require(Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z), "Nonfinite reworked cornice vertex");
                        require(outlineBoxes.stream().anyMatch(box -> x >= box.minX - .00005 && x <= box.maxX + .00005
                                && y >= box.minY - .00005 && y <= box.maxY + .00005 && z >= box.minZ - .00005 && z <= box.maxZ + .00005),
                                "Baked " + style + " cornice vertex is outside its physical outline: " + x + "," + y + "," + z + " " + state);
                        require((data[relative + 7] & 0xFFFFFF) != 0, "Reworked face lost its normal");
                        vertices++;
                    }
                    emitter.fromBakedQuad(quad.baked()).cullFace(null)
                            .tag(CopingTexturePlane.corniceTag(quad.direction())).emit();
                }
            }
            TestModelBaker.drain(builder).forEach(quad -> {
                require(quad.cullFace() == null, "Overhanging cornice was neighbour-culled");
                require(SynapheiaRepeatBakedModel.repeatProjectionFace(block, quad.lightFace(), quad.nominalFace(), quad.tag())
                        == CopingTexturePlane.face(quad.tag()), "Fabric replay changed the cornice texture plane");
            });
            if (state.getValue(CorniceBlock.SHAPE).isAngled()
                    && components.stream().anyMatch(CorniceConnections.Segment::usesProfileCrop)) {
                replay(world, state, owner, source, volumes, sprite);
            }
        }
    }

    private static void replay(BlockGetter world, BlockState state, BlockPos owner, List<GeometryQuad> source, List<GeometryQuad> volumes, TextureAtlasSprite sprite) throws Exception {
        try {
            Renderer.get();
        } catch (UnsupportedOperationException missingRenderer) {
            Renderer.register(IndigoRenderer.INSTANCE);
        }
        ErydonModel placeholder = (ErydonModel) Proxy.newProxyInstance(ErydonModel.class.getClassLoader(),
                new Class<?>[]{ErydonModel.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getParticleIcon")) return sprite;
                    throw new AssertionError("Unexpected fitted source fallback " + method.getName());
                });
        CorniceBakedModel renderer = new CorniceBakedModel(placeholder, new CorniceFittedCache(), volumes);
        var sourceField = CorniceBakedModel.class.getDeclaredField("straightQuads"); sourceField.setAccessible(true);
        sourceField.set(renderer, List.copyOf(source));
        List<GeometryQuad> fallback = renderer.getQuads(state, null, RandomSource.create(0));
        var actualSegments = CorniceConnections.components(world, state, owner);
        List<GeometryQuad> expectedGeometry = fallback;
        if (!actualSegments.equals(CorniceConnections.nativeComponents(state))) {
            List<GeometryQuad> joined = new ArrayList<>();
            for (var segment : actualSegments) joined.addAll(CorniceAngledGeometry.fit(source, volumes, segment));
            expectedGeometry = List.copyOf(joined);
        }
        final List<GeometryQuad> emittedExpected = expectedGeometry;
        require(fallback == renderer.getQuads(state, null, RandomSource.create(0)), "Half-support Axiom rebuilt cached geometry");
        for (Direction face : Direction.values()) require(renderer.getQuads(state, face, RandomSource.create(0)).isEmpty(),
                "Fitted half-support faces entered a neighbour-cull bucket");
        var builder = IndigoRenderer.INSTANCE.mutableMesh();
        RenderContext context = (RenderContext) Proxy.newProxyInstance(RenderContext.class.getClassLoader(),
                new Class<?>[]{RenderContext.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getEmitter")) return builder.emitter();
                    throw new AssertionError("Half-support left the real fitted Fabric path: " + method.getName());
                });
        BlockAndTintGetter view = world instanceof BlockAndTintGetter client ? client
                : (BlockAndTintGetter) Proxy.newProxyInstance(BlockAndTintGetter.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    if (method.getDeclaringClass().isInstance(world)) return method.invoke(world, args);
                    throw new AssertionError("Unexpected render-only query on the block fixture: " + method);
                });
        renderer.emitBlockQuads(view, state, owner, () -> RandomSource.create(0), context);
        int[] index = {0};
        TestModelBaker.drain(builder).forEach(quad -> {
            require(index[0] < emittedExpected.size(), "Fabric emitted additional fitted half-support geometry");
            GeometryQuad expected = emittedExpected.get(index[0]++);
            for (int vertex = 0; vertex < 4; vertex++) {
                int relative = vertex * 8; int[] data = expected.getVertices();
                require(Math.abs(quad.x(vertex) - Float.intBitsToFloat(data[relative])) < .000002
                                && Math.abs(quad.y(vertex) - Float.intBitsToFloat(data[relative + 1])) < .000002
                                && Math.abs(quad.z(vertex) - Float.intBitsToFloat(data[relative + 2])) < .000002
                                && Math.abs(quad.u(vertex) - Float.intBitsToFloat(data[relative + 4])) < .000002
                                && Math.abs(quad.v(vertex) - Float.intBitsToFloat(data[relative + 5])) < .000002,
                        "Actual CorniceBakedModel Fabric/Axiom half-support positions or UVs differ");
            }
            require(CopingTexturePlane.isCornice(quad.tag())
                            && SynapheiaRepeatBakedModel.repeatProjectionFace(BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                            quad.lightFace(), quad.nominalFace(), quad.tag()) == CopingTexturePlane.face(quad.tag()),
                    "Half-support replay lost its actual world-connected texture plane");
        });
        require(index[0] == emittedExpected.size(), "Fabric omitted fitted half-support geometry");
        productionReplays++;
    }

    public static void report() {
        System.out.println("ERYDON_CORNICE_MESH_OK: " + vertices + " production-baked transformed vertices fit placed selection/collision bounds; Fabric replay retains normals and CTM planes; actual half-support Fabric/Axiom replays=" + productionReplays);
    }

    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static final class TestSprite extends TextureAtlasSprite {
        TestSprite(SpriteContents contents) { super(Identifier.fromNamespaceAndPath("erydon", "cornice_probe_atlas"), contents, 64, 64, 16, 32, 0); }
    }
}
