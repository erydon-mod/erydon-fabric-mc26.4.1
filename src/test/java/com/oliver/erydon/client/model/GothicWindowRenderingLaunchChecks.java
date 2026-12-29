package com.oliver.erydon.client.model;

import com.oliver.erydon.block.WindowArchBlock.Glass;
import com.oliver.erydon.block.WindowFrenchGeorgianBlock.SillSide;
import com.oliver.erydon.block.WindowGothicBlock;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.fabricmc.fabric.api.client.renderer.v1.sprite.SpriteFinder;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.EncodingFormat;
import net.fabricmc.fabric.impl.client.indigo.renderer.mesh.MutableQuadViewImpl;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.oliver.erydon.block.WindowGothicBlock.*;

/** Exercise the real JSON pieces with Indigo and the world-free editor path. */
public final class GothicWindowRenderingLaunchChecks {
    private static final String PATH = "aganite_window_gothic";

    private GothicWindowRenderingLaunchChecks() {}

    public static void run(WindowGothicBlock block) throws Exception {
        try {
            Renderer.get();
        } catch (UnsupportedOperationException missingRenderer) {
            Renderer.register(IndigoRenderer.INSTANCE);
        }
        try (SpriteContents contents = new SpriteContents(Identifier.fromNamespaceAndPath("erydon", "block/aganite_block"),
                new FrameSize(16, 16), new NativeImage(16, 16, false))) {
            TextureAtlasSprite sprite = new TextureAtlasSprite(Identifier.fromNamespaceAndPath("erydon", "window_atlas"), contents, 128, 128, 32, 48, 0) {};
            Map<Identifier, ErydonModel> models = new HashMap<>();
            var parts = new WindowGothicBakedModel.Parts(PATH, models::get);
            var families = new HashMap<>(Map.of(PATH, parts));
            for (String suffix : WindowGothicBakedModel.MODEL_SUFFIXES) {
                Identifier id = WindowGothicBakedModel.modelId(PATH, suffix);
                ErydonModel child = suffix.equals("head") ? WindowMeshLaunchChecks.run(sprite) : component(id, suffix, sprite);
                models.put(id, child);
                WindowGothicBakedModel.prepare(families, id, child);
            }
            ErydonModel head = models.get(WindowGothicBakedModel.modelId(PATH, "head"));
            require(head != null, "Missing Gothic head");
            var uncut = head.getQuads(null, null, RandomSource.create(0));
            require(uncut.size() == 108, "Expected compact Gothic stone and unchanged glass and leading");
            require(uncut.stream().anyMatch(quad -> quad.getTintIndex() == -1), "Missing Gothic head frame");
            require(uncut.stream().filter(quad -> quad.getTintIndex() == 0).count() == 2,
                    "Expected both glass faces in the Gothic head");
            models.put(WindowArchBakedModel.MIRROR_MATERIAL_MODEL, head);
            var renderer = new WindowGothicBakedModel(head, parts, false);
            render(block, renderer, sprite, uncut.size());
        }
    }

    private static ErydonModel component(Identifier id, String suffix, TextureAtlasSprite sprite) throws Exception {
        String path = "/assets/erydon/models/block/window/gothic/window_gothic_" + suffix + ".json";
        var quads = new ArrayList<GeometryQuad>();

        try (var stream = GothicWindowRenderingLaunchChecks.class.getResourceAsStream(path)) {
            require(stream != null, "Missing " + path);
            var source = TestModelBaker.read(new InputStreamReader(stream, StandardCharsets.UTF_8));
            for (var element : source.getElements()) for (var entry : element.faces().entrySet()) {
                require(entry.getValue().cullForDirection() == null, "Unexpected culled face in " + path);
                quads.add(source.bake(element.from(), element.to(), entry.getValue(), sprite, entry.getKey(),
                        BlockModelRotation.IDENTITY, element.rotation(), element.shadeDirectionOverride()));
            }
        }
        var sides = new EnumMap<Direction, List<GeometryQuad>>(Direction.class);
        for (Direction face : Direction.values()) sides.put(face, List.of());
        return new SimpleBakedModel(quads, sides, true, true, true, sprite, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY);
    }

    private static void render(WindowGothicBlock block, WindowGothicBakedModel renderer, TextureAtlasSprite sprite, int headQuads) {
        var neighbours = new HashMap<BlockPos, BlockState>();
        var view = (BlockAndTintGetter) Proxy.newProxyInstance(BlockAndTintGetter.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState"))
                        return neighbours.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    throw new AssertionError(method.getName());
                });
        var transforms = new ArrayDeque<RenderContext.QuadTransform>();
        var mesh = IndigoRenderer.INSTANCE.mutableMesh();
        var delegate = mesh.emitter();
        var emitter = new MutableQuadViewImpl() {
            { data = new int[EncodingFormat.TOTAL_STRIDE]; clear(); }
            @Override public void emitDirectly() {
                for (var transform : transforms) if (!transform.transform(this)) return;
                delegate.copyFrom(this).emit();
            }
        };

        var getRandom = RandomSource.create(0);
        var finder = (SpriteFinder) Proxy.newProxyInstance(SpriteFinder.class.getClassLoader(),
                new Class<?>[]{SpriteFinder.class}, (proxy, method, args) -> sprite);
        Consumer<ErydonModel> consume = model -> {
            for (var quad : model.getQuads(null, null, getRandom)) emitter.fromBakedQuad(quad.baked()).cullFace(null).emit();
        };
        var context = (RenderContext) Proxy.newProxyInstance(RenderContext.class.getClassLoader(),
                new Class<?>[]{RenderContext.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "pushTransform" -> {
                            var t = (RenderContext.QuadTransform) args[0];
                            if (t instanceof WorldAlignedYRotation || t instanceof WindowSillTransform) {
                                var field = t.getClass().getDeclaredField("spriteFinder");
                                field.setAccessible(true);
                                field.set(t, finder);
                            }
                            transforms.push(t);
                        }
                        case "popTransform" -> transforms.pop();
                        case "fallbackConsumer" -> { return TestModelBaker.consumer(consume); }
                        default -> throw new AssertionError(method.getName());
                    }
                    return null;
                });

        int cases = 0;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            boolean corner = secondaryFacing(state) != null;
            Direction facing = state.getValue(FACING);
            for (int row = 0; row < 4; row++) {
                neighbours.clear();
                boolean top = (row & 1) == 0, bottom = (row & 2) == 0;
                if (!top) neighbours.put(BlockPos.ZERO.above(), state);
                if (!bottom) neighbours.put(BlockPos.ZERO.below(), state);
                renderer.emitBlockQuads(view, state, BlockPos.ZERO, () -> getRandom, context);
                require(transforms.isEmpty(), "Leaked Gothic transform");
                var fallback = row == 0 ? renderer.getQuads(state, null, getRandom) : null;
                int[] count = {0, 0};
                TestModelBaker.drain(mesh).forEach(quad -> {
                    if (quad.tintIndex() == 0) {
                        count[1]++;
                        require(quad.chunkLayer() == ChunkSectionLayer.TRANSLUCENT, "Opaque Gothic glass");
                    } else require(quad.chunkLayer() == ChunkSectionLayer.SOLID, "Translucent stone or lead");
                    if (fallback != null) {
                        GeometryQuad editor = fallback.get(count[0]);
                        require(editor.getTintIndex() == quad.tintIndex(), "Mismatched mirror side");
                        for (int i = 0; i < 4; i++) {
                            int[] data = editor.getVertices();
                            require(close(quad.x(i), data[i*8]) && close(quad.y(i), data[i*8+1])
                                    && close(quad.z(i), data[i*8+2]), "Mismatched preview position");
                            if (state.getValue(GLASS) == Glass.NORMAL) {
                                require(close(quad.u(i), data[i*8+4]) && close(quad.v(i), data[i*8+5]),
                                        "Mismatched texture phase");
                            }
                        }
                    }
                    count[0]++;
                });
                int panes = !top && corner && state.getValue(OPEN) ? 0 : corner ? 2 : 1;
                require(count[1] == panes * (state.getValue(GLASS) == Glass.NORMAL ? 2 : 1), "Incorrect glass count " + state);
                if (fallback != null) require(fallback.size() == count[0], "Mismatched preview count");
                if (!corner && top) {
                    int expected = headQuads + (bottom && state.getValue(SILL_SIDE) != SillSide.NONE ? 17 : 0)
                            + (!bottom && state.getValue(OPEN) ? 5 : 0);
                    require(count[0] == expected, "Missing or repeated top rail");
                }
                if (corner && !top && !bottom && state.getValue(OPEN)) require(count[0] == 6, "Incorrect corner post");
                cases++;
            }
            if (!corner && state.getValue(OPEN)) {
                neighbours.clear();
                neighbours.put(BlockPos.ZERO.above(), state);
                neighbours.put(BlockPos.ZERO.below(), state);
                neighbours.put(BlockPos.ZERO.relative(facing.getCounterClockWise()), state);
                neighbours.put(BlockPos.ZERO.relative(facing.getClockWise()), state);
                renderer.emitBlockQuads(view, state, BlockPos.ZERO, () -> getRandom, context);
                TestModelBaker.drain(mesh).forEach(q -> { throw new AssertionError("Geometry in the open centre"); });
            }
        }
        System.out.println("ERYDON_GOTHIC_RENDER_OK cases=" + cases + " editor=288 glass=normal+two_way+reversed");
    }

    private static boolean close(float actual, int expected) {
        return Math.abs(actual - Float.intBitsToFloat(expected)) < 0.000002F;
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
