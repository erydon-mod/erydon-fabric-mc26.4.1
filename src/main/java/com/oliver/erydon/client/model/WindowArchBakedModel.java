package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.migration.ErydonIdMigration;
import com.oliver.erydon.block.WindowArchBlock;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class WindowArchBakedModel implements ErydonModel {
    private static final String MODEL_PATH = "block/window/arch/";
    public static final Identifier MIRROR_MATERIAL_MODEL = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, MODEL_PATH + "mirror_material");
    private static final Object MATERIAL_LOCK = new Object();
    private static RenderMaterial solidMaterial;
    private static RenderMaterial translucentMaterial;

    public static final String[] MODEL_SUFFIXES = {
            "single_upper",
            "multi_upper",
            "mid_upper",
            "wall",
            "glass_lower",
            "void",
            "sill"
    };

    private final ErydonModel wrapped;
    private final boolean highPolish;
    private final boolean highPolishTwoWay;
    private final TextureAtlasSprite particle;
    // A wrapper belongs to one model reload, so its sprite cannot outlive the atlas.
    private volatile TextureAtlasSprite mirrorSprite;

    public WindowArchBakedModel(ErydonModel wrapped) {
        this(wrapped, false);
    }

    public WindowArchBakedModel(ErydonModel wrapped, boolean highPolish) {
        this(wrapped, highPolish, false);
    }

    public WindowArchBakedModel(ErydonModel wrapped, boolean highPolish, boolean highPolishTwoWay) {
        this.highPolishTwoWay = highPolishTwoWay;
        this.highPolish = highPolish;
        this.wrapped = wrapped;
        this.particle = wrapped.getParticleIcon();
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    @SuppressWarnings("removal")
    public void emitBlockQuads(BlockAndTintGetter view,
                               BlockState state,
                               BlockPos pos,
                               Supplier<RandomSource> randomSupplier,
                               RenderContext context) {
        if (!(state.getBlock() instanceof WindowArchBlock)
                || !state.hasProperty(WindowArchBlock.FACING)
                || !state.hasProperty(WindowArchBlock.PIECE)
                || !state.hasProperty(WindowArchBlock.OPEN)
                || !state.hasProperty(WindowArchBlock.SILL)) {
            context.fallbackConsumer().accept(wrapped);
            return;
        }

        boolean splitLayers = pushSplitLayerTransform(context, state);
        try {
            int rotation = rotationForFacing(state.getValue(WindowArchBlock.FACING));
            WindowArchBlock.Piece piece = state.getValue(WindowArchBlock.PIECE);

            switch (piece) {
                case UPPER_SINGLE -> emit(state, context, "single_upper", rotation);
                case UPPER_LEFT -> emit(state, context, "multi_upper", rotation);
                case UPPER_MID -> emit(state, context, "mid_upper", rotation);
                case UPPER_RIGHT -> emit(state, context, "multi_upper", rotation + 180);
                case LOWER_SINGLE -> emitLowerSingle(state, context, rotation);
                case LOWER_LEFT -> emitLowerLeft(state, context, rotation);
                case LOWER_RIGHT -> emitLowerRight(state, context, rotation);
                case LOWER_GLASS -> emit(state, context, state.getValue(WindowArchBlock.OPEN) ? "void" : "glass_lower", rotation);
            }

            if (state.getValue(WindowArchBlock.SILL) && state.getValue(WindowArchBlock.SILL_ENABLED)) {
                emit(state, context, "sill", rotation);
            }
        } finally {
            if (splitLayers) {
                context.popTransform();
            }
        }
    }

    @Override
    @SuppressWarnings("removal")
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        context.fallbackConsumer().accept(wrapped);
    }

    private static void emitLowerSingle(BlockState state, RenderContext context, int rotation) {
        emit(state, context, "wall", rotation);
        if (!state.getValue(WindowArchBlock.OPEN)) {
            emit(state, context, "glass_lower", rotation);
        }
        emit(state, context, "wall", rotation + 180);
    }

    private static void emitLowerLeft(BlockState state, RenderContext context, int rotation) {
        emit(state, context, "wall", rotation);
        if (!state.getValue(WindowArchBlock.OPEN)) {
            emit(state, context, "glass_lower", rotation);
        }
    }

    private static void emitLowerRight(BlockState state, RenderContext context, int rotation) {
        if (!state.getValue(WindowArchBlock.OPEN)) {
            emit(state, context, "glass_lower", rotation);
        }
        emit(state, context, "wall", rotation + 180);
    }

    private static void emit(BlockState state, RenderContext context, String suffix, int degrees) {
        ErydonModel model = getModel(state, suffix);
        if (model != null) {
            emitTransformed(context, model, degrees);
        }
    }

    private static ErydonModel getModel(BlockState state, String suffix) {
        Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockId == null || !Erydon.MOD_ID.equals(blockId.getNamespace())) {
            return null;
        }

        return ModelParts.get(modelId(blockId.getPath(), suffix));
    }

    public static Identifier modelId(String blockPath, String suffix) {
        String resourcePath = ErydonIdMigration.legacyResourcePath(blockPath);
        boolean aged = resourcePath.endsWith("_aged");
        String basePath = aged ? resourcePath.substring(0, resourcePath.length() - "_aged".length()) : resourcePath;
        return Identifier.fromNamespaceAndPath(Erydon.MOD_ID, MODEL_PATH + basePath + "_" + suffix + (aged ? "_aged" : ""));
    }

    private static int rotationForFacing(Direction facing) {
        return switch (facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
    }

    private static void emitTransformed(RenderContext context, ErydonModel model, int degrees) {
        WorldAlignedYRotation.emit(context, model, degrees, true);
    }

    private boolean pushSplitLayerTransform(RenderContext context, BlockState state) {
        if (!ensureMaterials()) {
            return false;
        }

        WindowArchBlock.Glass glass = state.getValue(WindowArchBlock.GLASS);
        Direction outside = state.getValue(WindowArchBlock.FACING);
        TextureAtlasSprite mirror = glass.isTwoWay() ? mirrorSprite() : null;
        RenderMaterial stone = solidMaterial;
        RenderMaterial mirrorMaterial = highPolishTwoWay
                && com.oliver.erydon.client.ErydonHighPolishStatus.supportedGlassShaderInUse()
                ? translucentMaterial : solidMaterial;
        context.pushTransform(quad -> {
            // The child rotation runs before this transform, including the 180-degree right upper.
            applyGlassFinish(quad, glass, outside, mirror, solidMaterial, translucentMaterial, stone, mirrorMaterial);
            return true;
        });
        return true;
    }

    static void applyGlassFinish(MutableQuadView quad, WindowArchBlock.Glass glass, Direction outside,
                                 TextureAtlasSprite mirror, RenderMaterial solid, RenderMaterial translucent) {
        applyGlassFinish(quad, glass, outside, mirror, solid, translucent, solid);
    }

    static void applyGlassFinish(MutableQuadView quad, WindowArchBlock.Glass glass, Direction outside,
                                 TextureAtlasSprite mirror, RenderMaterial solid, RenderMaterial translucent, RenderMaterial stone) {
        applyGlassFinish(quad, glass, outside, mirror, solid, translucent, stone, solid);
    }

    static void applyGlassFinish(MutableQuadView quad, WindowArchBlock.Glass glass, Direction outside,
                                 TextureAtlasSprite mirror, RenderMaterial solid, RenderMaterial translucent,
                                 RenderMaterial stone, RenderMaterial mirrorMaterial) {
        if (glass.mirrorsFace(outside, quad.lightFace(), quad.tintIndex())) {
            quad.materialBake(new net.minecraft.client.resources.model.sprite.Material.Baked(mirror, false), MutableQuadView.BAKE_LOCK_UV);
            quad.tintIndex(-1);
            mirrorMaterial.apply(quad);
        } else {
            (quad.tintIndex() == 0 ? translucent : quad.tintIndex() < 0 ? stone : solid).apply(quad);
        }
    }

    private TextureAtlasSprite mirrorSprite() {
        TextureAtlasSprite sprite = mirrorSprite;
        if (sprite == null) {
            sprite = ModelParts.get(MIRROR_MATERIAL_MODEL).getParticleIcon();
            mirrorSprite = sprite;
        }
        return sprite;
    }

    private static boolean ensureMaterials() {
        if (solidMaterial != null && translucentMaterial != null) {
            return true;
        }

        Renderer renderer = Renderer.get();
        if (renderer == null) {
            return false;
        }

        synchronized (MATERIAL_LOCK) {
            if (solidMaterial == null || translucentMaterial == null) {
                MaterialFinder finder = new MaterialFinder();
                solidMaterial = finder.clear().blendMode(net.minecraft.client.renderer.chunk.ChunkSectionLayer.SOLID).find();
                translucentMaterial = finder.clear().blendMode(net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT).find();
            }
        }

        return true;
    }

    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
        if (!(state != null
                && state.getBlock() instanceof WindowArchBlock
                && state.hasProperty(WindowArchBlock.FACING)
                && state.hasProperty(WindowArchBlock.PIECE)
                && state.hasProperty(WindowArchBlock.OPEN)
                && state.hasProperty(WindowArchBlock.SILL))) {
            return wrapped.getQuads(state, face, getRandom);
        }

        int rotation = rotationForFacing(state.getValue(WindowArchBlock.FACING));
        WindowArchBlock.Piece piece = state.getValue(WindowArchBlock.PIECE);
        List<GeometryQuad> quads = new ArrayList<>();

        switch (piece) {
            case UPPER_SINGLE -> addQuads(quads, state, "single_upper", rotation, face, getRandom);
            case UPPER_LEFT -> addQuads(quads, state, "multi_upper", rotation, face, getRandom);
            case UPPER_MID -> addQuads(quads, state, "mid_upper", rotation, face, getRandom);
            case UPPER_RIGHT -> addQuads(quads, state, "multi_upper", rotation + 180, face, getRandom);
            case LOWER_SINGLE -> addLowerSingleQuads(quads, state, rotation, face, getRandom);
            case LOWER_LEFT -> addLowerLeftQuads(quads, state, rotation, face, getRandom);
            case LOWER_RIGHT -> addLowerRightQuads(quads, state, rotation, face, getRandom);
            case LOWER_GLASS -> addQuads(quads, state, state.getValue(WindowArchBlock.OPEN) ? "void" : "glass_lower", rotation, face, getRandom);
        }

        if (state.getValue(WindowArchBlock.SILL) && state.getValue(WindowArchBlock.SILL_ENABLED)) {
            addQuads(quads, state, "sill", rotation, face, getRandom);
        }
        WindowArchBlock.Glass glass = state.getValue(WindowArchBlock.GLASS);
        if (glass.isTwoWay()) {
            TextureAtlasSprite mirror = mirrorSprite();
            Direction outside = state.getValue(WindowArchBlock.FACING);
            for (int i = 0; i < quads.size(); i++) {
                GeometryQuad quad = quads.get(i);
                if (glass.mirrorsFace(outside, quad.direction(), quad.getTintIndex())) {
                    quads.set(i, mirrorQuad(quad, mirror));
                }
            }
        }
        return quads;
    }

    static GeometryQuad mirrorQuad(GeometryQuad quad, TextureAtlasSprite mirror) {
        int[] data = quad.getVertices().clone();
        TextureAtlasSprite original = quad.getSprite();
        for (int vertex = 0; vertex < 4; vertex++) {
            int relative = vertex * 8;
            float u = Float.intBitsToFloat(data[relative + 4]);
            float v = Float.intBitsToFloat(data[relative + 5]);
            data[relative + 4] = Float.floatToRawIntBits(mirror.getU(
                    (u - original.getU0()) / (original.getU1() - original.getU0())));
            data[relative + 5] = Float.floatToRawIntBits(mirror.getV(
                    (v - original.getV0()) / (original.getV1() - original.getV0())));
        }
        return new GeometryQuad(data, -1, quad.direction(), mirror, quad.isShade());
    }

    private static void addLowerSingleQuads(List<GeometryQuad> quads,
                                            BlockState state,
                                            int rotation,
                                            Direction face,
                                            RandomSource getRandom) {
        addQuads(quads, state, "wall", rotation, face, getRandom);
        if (!state.getValue(WindowArchBlock.OPEN)) {
            addQuads(quads, state, "glass_lower", rotation, face, getRandom);
        }
        addQuads(quads, state, "wall", rotation + 180, face, getRandom);
    }

    private static void addLowerLeftQuads(List<GeometryQuad> quads,
                                          BlockState state,
                                          int rotation,
                                          Direction face,
                                          RandomSource getRandom) {
        addQuads(quads, state, "wall", rotation, face, getRandom);
        if (!state.getValue(WindowArchBlock.OPEN)) {
            addQuads(quads, state, "glass_lower", rotation, face, getRandom);
        }
    }

    private static void addLowerRightQuads(List<GeometryQuad> quads,
                                           BlockState state,
                                           int rotation,
                                           Direction face,
                                           RandomSource getRandom) {
        if (!state.getValue(WindowArchBlock.OPEN)) {
            addQuads(quads, state, "glass_lower", rotation, face, getRandom);
        }
        addQuads(quads, state, "wall", rotation + 180, face, getRandom);
    }

    private static void addQuads(List<GeometryQuad> quads,
                                 BlockState state,
                                 String suffix,
                                 int degrees,
                                 Direction face,
                                 RandomSource getRandom) {
        AxiomFallbackQuads.addWithState(quads, getModel(state, suffix), state, degrees, face, getRandom, true);
    }

    @Override
    public boolean useAmbientOcclusion() {
        return wrapped.useAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return wrapped.isGui3d();
    }

    @Override
    public boolean usesBlockLight() {
        return wrapped.usesBlockLight();
    }

    @Override
    public boolean isCustomRenderer() {
        return wrapped.isCustomRenderer();
    }

    @Override
    public TextureAtlasSprite getParticleIcon() {
        return particle;
    }

    @Override
    public ItemTransforms getTransform() {
        return wrapped.getTransform();
    }

    @Override
    public ItemOverrides getOverrides() {
        return wrapped.getOverrides();
    }
}
