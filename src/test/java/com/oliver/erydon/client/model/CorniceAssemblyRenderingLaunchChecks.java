package com.oliver.erydon.client.model;

import com.oliver.erydon.block.CorniceAssembly;
import com.oliver.erydon.block.CorniceBlock;
import com.oliver.erydon.block.CoverBlock;
import com.oliver.erydon.client.pom.CornicePartMaterialTransport;
import com.oliver.erydon.client.pom.InlaySubstrateTransport;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.parameters.AlphaCutoffParameter;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.blockgetter.v2.FabricBlockGetter;
import net.fabricmc.fabric.api.util.TriState;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.vertices.sodium.terrain.BlockContextHolder;
import net.irisshaders.iris.vertices.sodium.terrain.XHFPTerrainVertex;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.lwjgl.system.MemoryUtil;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Fabric child identity and the native Iris fallback are checked independently. */
public final class CorniceAssemblyRenderingLaunchChecks {
    private CorniceAssemblyRenderingLaunchChecks() { }

    public static void run() {
        try (var contents = MissingTextureAtlasSprite.create()) {
            run(new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 16, 16, 0, 0, 0) {});
        }
    }

    private static void run(TextureAtlasSprite sprite) {
        try {
            Renderer.get();
        } catch (UnsupportedOperationException missingRenderer) {
            Renderer.register(IndigoRenderer.INSTANCE);
        }
        BlockState carrier = block("cornice_assembly").getBlock().getStateDefinition().getPossibleStates().stream()
                .filter(state -> state.getLightEmission() == 15).findFirst().orElseThrow();
        BlockState first = block("glacium_cornice_modern");
        BlockState second = block("glacium_cornice_georgian").setValue(CorniceBlock.FACING, Direction.EAST);
        BlockState cover = block("glacium_cover").getBlock().getStateDefinition().getPossibleStates().stream()
                .filter(state -> state.getLightEmission() == 15 && state.getValue(CoverBlock.FINISH) == CoverBlock.CoverFinish.GLOSS)
                .findFirst().orElseThrow();
        require(cover.getLightEmission() == 15, "Lit cover fixture must exercise carrier-versus-part AO");
        var contents = new CorniceAssembly.Contents(List.of(first, second), cover);
        BlockAndTintGetter view = (BlockAndTintGetter) Proxy.newProxyInstance(BlockAndTintGetter.class.getClassLoader(),
                new Class<?>[]{BlockAndTintGetter.class, FabricBlockGetter.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockState" -> BlockPos.ZERO.equals(args[0]) ? carrier : Blocks.AIR.defaultBlockState();
                    case "getBlockEntityRenderData" -> BlockPos.ZERO.equals(args[0]) ? contents : null;
                    case "getBlockEntity" -> null;
                    default -> throw new AssertionError("Unexpected assembly view query " + method.getName());
                });
        int[] originalModels = {0}, fallbackSelections = {0};
        Map<BlockState, ErydonModel> models = Map.of(
                first, direct(first, contents, 0x101, false, originalModels),
                second, direct(second, contents, 0x202, true, originalModels),
                cover, new CoverBakedModel(vanillaCover(cover, fallbackSelections, sprite)));
        var model = new CorniceAssemblyBakedModel(vanillaCover(cover, fallbackSelections, sprite), models::get, () -> true);
        var builder = Renderer.get().mutableMesh();
        var emitter = builder.emitter();
        List<RenderContext.QuadTransform> transforms = new ArrayList<>();
        QuadEmitter captureEmitter = (QuadEmitter) Proxy.newProxyInstance(QuadEmitter.class.getClassLoader(),
                new Class<?>[]{QuadEmitter.class}, (proxy, method, args) -> {
                    if (method.getName().equals("emit")) {
                        for (int index = transforms.size() - 1; index >= 0; index--)
                            require(transforms.get(index).transform((MutableQuadView) emitter), "Unexpected filtered fixture quad");
                    }
                    Object value = method.invoke(emitter, args);
                    return value == emitter ? proxy : value;
                });
        RenderContext context = (RenderContext) Proxy.newProxyInstance(RenderContext.class.getClassLoader(),
                new Class<?>[]{RenderContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEmitter" -> captureEmitter;
                    case "hasTransform" -> !transforms.isEmpty();
                    case "pushTransform" -> { transforms.add((RenderContext.QuadTransform) args[0]); yield null; }
                    case "popTransform" -> { transforms.remove(transforms.size() - 1); yield null; }
                    case "bakedModelConsumer", "fallbackConsumer" -> consumer(captureEmitter, carrier);
                    default -> throw new AssertionError("Unexpected assembly context query " + method.getName());
                });
        model.emitBlockQuads(view, carrier, BlockPos.ZERO, () -> RandomSource.create(0), context);
        int[] count = {0};
        TestModelBaker.drain(builder).forEach(quad -> {
            count[0]++;
            if (quad.tag() == 0x101) require(quad.ambientOcclusion() == TriState.TRUE,
                    "Lit carrier disabled AO on its unlit cornice");
            else if (quad.tag() == 0x202) require(quad.ambientOcclusion() == TriState.FALSE,
                    "Explicit authored AO was overwritten");
            else require(quad.ambientOcclusion() == TriState.FALSE, "Lit cover lost its native AO policy");
        });
        require(count[0] == 3 && originalModels[0] == 2 && fallbackSelections[0] == 1,
                "Shared cell duplicated or omitted an original cornice/Cover model");
        require(transforms.isEmpty() && CornicePartMaterialTransport.current() == null,
                "Assembly emission leaked a transform or source identity");
        require(model.getQuads(carrier, null, RandomSource.create(0)).isEmpty(),
                "NBT-free preview invented part material or missing-model geometry");
        new CorniceAssemblyBakedModel(vanillaCover(cover, fallbackSelections, sprite), models::get, () -> false)
                .emitBlockQuads(view, carrier, BlockPos.ZERO, () -> RandomSource.create(0), context);
        int[] flat = {0};
        TestModelBaker.drain(builder).forEach(quad -> {
            flat[0]++;
            require(quad.ambientOcclusion() == TriState.FALSE, "Global AO OFF was overridden by a shared-cell part");
        });
        require(flat[0] == 3 && transforms.isEmpty(), "AO OFF draw duplicated parts or leaked transforms");
        verifyIrisIdentity(first, cover);
        System.out.println("ERYDON_CORNICE_ASSEMBLY_RENDER_OK: original child models, explicit Cover fallback state, immutable sibling attachments, tags and per-part AO retained; three source parts emit once; state-only preview requires entity contents");
    }

    private static ErydonModel direct(BlockState expected, CorniceAssembly.Contents contents,
                                     int tag, boolean explicitAo, int[] calls) {
        return new ForwardingModel() {
            @Override public boolean isVanillaAdapter() { return false; }
            @Override public boolean useAmbientOcclusion() { return true; }
            @Override public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                                 Supplier<RandomSource> getRandom, RenderContext context) {
                require(state == expected && view.getBlockState(pos) == expected, "Child CTM/model received carrier identity");
                require(CorniceAssembly.contents(view, pos).equals(contents), "Part view hid its co-cell peer attachments");
                require(CornicePartMaterialTransport.unwrap(context) != context, "Source context lost its original renderer");
                calls[0]++;
                context.getEmitter().square(Direction.UP, 0, 0, 1, 1, .25F)
                        .ambientOcclusion(explicitAo ? TriState.FALSE : TriState.DEFAULT)
                        .color(-1, -1, -1, -1).tag(tag).emit();
            }
        };
    }

    private static ErydonModel vanillaCover(BlockState expected, int[] calls, TextureAtlasSprite sprite) {
        return new ForwardingModel() {
            @Override public boolean useAmbientOcclusion() { return true; }
            @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() { return sprite; }
            @Override public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
                require(state == expected, "Vanilla Cover multipart queried with the assembly carrier state");
                calls[0]++;
                int[] data = new int[32];
                float[][] points = {{0,.5F,0},{0,.5F,1},{1,.5F,1},{1,.5F,0}};
                for (int vertex = 0; vertex < 4; vertex++) {
                    for (int axis = 0; axis < 3; axis++) data[vertex * 8 + axis] = Float.floatToRawIntBits(points[vertex][axis]);
                    data[vertex * 8 + 3] = -1;
                }
                return List.of(new GeometryQuad(data, -1, Direction.UP, sprite, true));
            }
        };
    }

    @SuppressWarnings("removal")
    private static RenderContext.BakedModelConsumer consumer(QuadEmitter emitter, BlockState carrier) {
        return new RenderContext.BakedModelConsumer() {
            @Override public void accept(ErydonModel model) { accept(model, carrier); }
            @Override public void accept(ErydonModel model, BlockState state) {
                for (GeometryQuad quad : model.getQuads(state, null, RandomSource.create(0))) {
                    emitter.fromBakedQuad(quad.baked()).cullFace(null).emit();
                }
            }
        };
    }

    private static void verifyIrisIdentity(BlockState cornice, BlockState cover) {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return;
        require(!InlaySubstrateTransport.rendererSupported(), "Incompatible encoder must retain native carrier identity");
        var ids = new Object2IntOpenHashMap<BlockState>();
        ids.put(cornice, 321); ids.put(cover, 12061);
        var holder = new BlockContextHolder();
        var properties = net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings.INSTANCE;
        var oldIds = properties.getBlockStateIds();
        properties.setBlockStateIds(ids);
        holder.setBlockData(17, (byte) 0, (byte) 8, 0, 0, 0);
        var writer = new XHFPTerrainVertex(20, 24, 28, 32, 36);
        var vertices = ChunkVertexEncoder.Vertex.uninitializedQuad();
        for (int index = 0; index < 4; index++) {
            ((net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension)(Object) vertices[index])
                    .iris$setData((byte) 8, (byte) 0, 17, 0, 0, 0);
            vertices[index].x = index >= 2 ? 1 : 0; vertices[index].y = .75F;
            vertices[index].z = index == 1 || index == 2 ? 1 : 0;
            vertices[index].u = index >= 2 ? .5F : .25F; vertices[index].v = index == 1 || index == 2 ? .5F : .25F;
            vertices[index].color = -1; vertices[index].light = 0x00f000f0;
        }
        var material = new Material(null, AlphaCutoffParameter.HALF, true);
        long memory = MemoryUtil.nmemAlloc(144);
        try {
            writer.write(memory, material.bits(), vertices, 0);
            byte[] baseline = new byte[144];
            for (int index = 0; index < 144; index++) baseline[index] = MemoryUtil.memGetByte(memory + index);
            for (BlockState part : List.of(cornice, cover)) {
                BlockState previous = CornicePartMaterialTransport.push(part);
                try { writer.write(memory, material.bits(), vertices, 0); }
                finally { CornicePartMaterialTransport.restore(previous); }
                for (int vertex = 0; vertex < 4; vertex++) {
                    require((MemoryUtil.memGetInt(memory + vertex * 36L + 20) >>> 1) - 1 == 17, "Native Iris carrier material changed");
                    require(MemoryUtil.memGetByte(memory + vertex * 36L + 35) == 8, "Native Iris carrier luminance changed");
                }
                for (int index = 0; index < 144; index++) if (index % 36 != 20 && index % 36 != 21 && index % 36 != 35)
                    require(MemoryUtil.memGetByte(memory + index) == baseline[index], "Part identity modified unrelated vertex byte " + index);
            }
            require(holder.getBlockId() == 17 && holder.getBlockEmission() == 8 && holder.getRenderType() == 0,
                    "Part transport mutated or leaked the carrier's Iris context");
            BlockState previous = CornicePartMaterialTransport.push(cornice);
            require(CornicePartMaterialTransport.push(cover) == cornice, "Nested part identity lost its parent");
            CornicePartMaterialTransport.restore(cornice);
            require(CompletableFuture.supplyAsync(CornicePartMaterialTransport::current).join() == null,
                    "Part identity escaped its render worker");
            CornicePartMaterialTransport.restore(previous);
        } finally { properties.setBlockStateIds(oldIds); MemoryUtil.nmemFree(memory); }
        System.out.println("ERYDON_CORNICE_ASSEMBLY_IRIS_IDENTITY_OK: Iris 1.12 encoder retains native carrier ID, luminance and worker isolation");
    }

    private static BlockState block(String path) {
        Identifier id = Identifier.fromNamespaceAndPath("erydon", path);
        require(BuiltInRegistries.BLOCK.containsKey(id), "Missing assembly render fixture " + id);
        return BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
