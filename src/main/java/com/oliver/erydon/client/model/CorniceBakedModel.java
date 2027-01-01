package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.block.CorniceBlock;
import com.oliver.erydon.block.CorniceConnections;
import com.oliver.erydon.migration.ErydonIdMigration;
import com.oliver.erydon.util.ErydonIdNaming;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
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

public final class CorniceBakedModel implements ErydonModel {
    private static final String MODEL_ROOT = "block/cornice/";

    private final ErydonModel wrapped;
    private final TextureAtlasSprite particle;
    private final CorniceFittedCache fittedQuads;
    private final List<GeometryQuad> profileVolumes;
    private volatile List<GeometryQuad> straightQuads;

    public CorniceBakedModel(ErydonModel wrapped) {
        this(wrapped, new CorniceFittedCache());
    }

    CorniceBakedModel(ErydonModel wrapped, CorniceFittedCache fittedQuads) {
        this(wrapped, fittedQuads, null);
    }

    CorniceBakedModel(ErydonModel wrapped, CorniceFittedCache fittedQuads, List<GeometryQuad> profileVolumes) {
        this.wrapped = wrapped;
        this.particle = wrapped.getParticleIcon();
        this.fittedQuads = fittedQuads;
        this.profileVolumes = profileVolumes == null ? null : List.copyOf(profileVolumes);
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
        if (!(state.getBlock() instanceof CorniceBlock)
                || !state.hasProperty(CorniceBlock.FACING)
                || !state.hasProperty(CorniceBlock.SHAPE)) {
            context.fallbackConsumer().accept(wrapped);
            return;
        }

        Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockId == null || !Erydon.MOD_ID.equals(blockId.getNamespace())) {
            context.fallbackConsumer().accept(wrapped);
            return;
        }

        Style style = styleForBlockPath(blockId.getPath());
        if (style == null) {
            context.fallbackConsumer().accept(wrapped);
            return;
        }

        if (style != Style.ROMANESQUE && state.getValue(CorniceBlock.SHAPE) == CorniceBlock.CorniceShape.OUTER_CORNER) {
            var material = new MaterialFinder().find();
            for (GeometryQuad quad : outer(blockId.getPath(), state.getValue(CorniceBlock.FACING)))
                material.apply(context.getEmitter().fromBakedQuad(quad.baked()).cullFace(null))
                        .tag(CopingTexturePlane.corniceTag(quad.direction())).emit();
            return;
        }
        var components = CorniceConnections.components(view, state, pos);
        if (state.getValue(CorniceBlock.SHAPE).isAngled()
                || components.stream().anyMatch(component -> component.joinedStart() || component.joinedEnd())) {
            var material = new MaterialFinder().find();
            for (GeometryQuad quad : fitted(blockId.getPath(), components)) {
                material.apply(context.getEmitter().fromBakedQuad(quad.baked()).cullFace(null))
                        .tag(CopingTexturePlane.corniceTag(quad.direction())).emit();
            }
            return;
        }

        int rotation = rotationForFacing(state.getValue(CorniceBlock.FACING));
        switch (state.getValue(CorniceBlock.SHAPE)) {
            case STRAIGHT -> emit(context, blockId.getPath(), "straight", rotation);
            case INNER_CORNER -> emitInnerCorner(context, blockId.getPath(), style, rotation);
            case OUTER_CORNER -> emit(context, blockId.getPath(), style.outerSuffix, style.outerRotation(rotation));
        }
    }

    private List<GeometryQuad> fitted(String blockPath, List<CorniceConnections.Segment> segments) {
        List<GeometryQuad> cached = fittedQuads.get(blockPath, segments);
        if (cached != null) return cached;
        List<GeometryQuad> source = straight(blockPath);
        List<GeometryQuad> result = new ArrayList<>();
        for (var segment : segments) result.addAll(CorniceAngledGeometry.fit(source,
                profileVolumes == null ? source : profileVolumes, segment));
        cached = List.copyOf(result);
        fittedQuads.put(blockPath, segments, cached);
        return cached;
    }

    private List<GeometryQuad> straight(String blockPath) {
        if (straightQuads == null) {
            ErydonModel model = ModelParts.get(modelId(blockPath, "straight"));
            straightQuads = List.copyOf(AxiomFallbackQuads.collect(model, null, RandomSource.create(0)));
        }
        return straightQuads;
    }

    private List<GeometryQuad> outer(String blockPath, Direction facing) {
        List<GeometryQuad> result = fittedQuads.getOuter(blockPath, facing);
        if (result == null) {
            result = List.copyOf(CorniceOuterCornerGeometry.outer(straight(blockPath), facing));
            fittedQuads.putOuter(blockPath, facing, result);
        }
        return result;
    }

    @Override
    @SuppressWarnings("removal")
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        if (!CarvedStoneModels.emitIcon(stack, context, "_cornice_romanesque")) {
            context.fallbackConsumer().accept(wrapped);
        }
    }

    private static void emitInnerCorner(RenderContext context, String blockPath, Style style, int rotation) {
        if (style == Style.MODERN || style == Style.ROMANESQUE) {
            emit(context, blockPath, "inner", rotation);
            return;
        }

        emit(context, blockPath, "straight", rotation);
        emit(context, blockPath, "straight", rotation - 90);
    }

    private static void emit(RenderContext context, String blockPath, String suffix, int degrees) {
        ErydonModel model = ModelParts.get(modelId(blockPath, suffix));
        if (model != null) {
            emitTransformed(context, model, degrees);
        }
    }

    public static String[] modelSuffixes(String blockPath) {
        Style style = styleForBlockPath(ErydonIdMigration.legacyResourcePath(blockPath));
        if (style == null) {
            return new String[0];
        }
        return style.suffixes;
    }

    public static Identifier modelId(String blockPath, String suffix) {
        String resourcePath = ErydonIdMigration.legacyResourcePath(blockPath);
        boolean aged = ErydonIdNaming.isAged(resourcePath);
        String basePath = ErydonIdNaming.withoutAged(resourcePath);
        Style style = styleForBlockPath(basePath);
        if (style == null) {
            return Identifier.fromNamespaceAndPath(Erydon.MOD_ID, MODEL_ROOT + basePath + "_" + suffix + (aged ? "_aged" : ""));
        }

        return Identifier.fromNamespaceAndPath(Erydon.MOD_ID,
                MODEL_ROOT + style.path + "/" + basePath + "_" + suffix + (aged ? "_aged" : ""));
    }

    private static Style styleForBlockPath(String blockPath) {
        blockPath = ErydonIdMigration.legacyResourcePath(blockPath);
        if (blockPath.contains("cornice_romanesque")) return Style.ROMANESQUE;
        if (blockPath.contains("cornice_gothic")) {
            return Style.GOTHIC;
        }
        if (blockPath.contains("cornice_georgian")) {
            return Style.GEORGIAN;
        }
        if (blockPath.contains("cornice_guilloche")) {
            return Style.GUILLOCHE;
        }
        if (blockPath.contains("cornice_modern")) {
            return Style.MODERN;
        }
        return null;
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
        WorldAlignedYRotation.emit(context, model, degrees);
    }

    private enum Style {
        ROMANESQUE("romanesque", "outer", 0, new String[]{"straight", "inner", "outer", "icon"}),
        GOTHIC("gothic", "outer_corner", -90, new String[]{"straight", "outer_corner"}),
        GEORGIAN("georgian", "outer_corner", -90, new String[]{"straight", "outer_corner"}),
        GUILLOCHE("guilloche", "outer_corner", -90, new String[]{"straight", "outer_corner"}),
        MODERN("modern", "outer", 0, new String[]{"straight", "inner", "outer"});

        private final String path;
        private final String outerSuffix;
        private final int outerRotationOffset;
        private final String[] suffixes;

        Style(String path, String outerSuffix, int outerRotationOffset, String[] suffixes) {
            this.path = path;
            this.outerSuffix = outerSuffix;
            this.outerRotationOffset = outerRotationOffset;
            this.suffixes = suffixes;
        }

        private int outerRotation(int baseRotation) {
            return baseRotation + outerRotationOffset;
        }
    }

    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
        if (!(state != null
                && state.getBlock() instanceof CorniceBlock
                && state.hasProperty(CorniceBlock.FACING)
                && state.hasProperty(CorniceBlock.SHAPE))) {
            return wrapped.getQuads(state, face, getRandom);
        }

        Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (blockId == null || !Erydon.MOD_ID.equals(blockId.getNamespace())) {
            return wrapped.getQuads(state, face, getRandom);
        }

        Style style = styleForBlockPath(blockId.getPath());
        if (style == null) {
            return wrapped.getQuads(state, face, getRandom);
        }

        if (style != Style.ROMANESQUE && state.getValue(CorniceBlock.SHAPE) == CorniceBlock.CorniceShape.OUTER_CORNER)
            return face == null ? outer(blockId.getPath(), state.getValue(CorniceBlock.FACING)) : List.of();
        if (state.getValue(CorniceBlock.SHAPE).isAngled()) {
            return face == null ? fitted(blockId.getPath(), CorniceConnections.nativeComponents(state)) : List.of();
        }

        int rotation = rotationForFacing(state.getValue(CorniceBlock.FACING));
        List<GeometryQuad> quads = new ArrayList<>();
        switch (state.getValue(CorniceBlock.SHAPE)) {
            case STRAIGHT -> addModelQuads(quads, blockId.getPath(), "straight", rotation, face, getRandom);
            case INNER_CORNER -> addInnerCornerQuads(quads, blockId.getPath(), style, rotation, face, getRandom);
            case OUTER_CORNER -> addModelQuads(quads, blockId.getPath(), style.outerSuffix, style.outerRotation(rotation), face, getRandom);
        }
        return quads;
    }

    private static void addInnerCornerQuads(List<GeometryQuad> quads,
                                            String blockPath,
                                            Style style,
                                            int rotation,
                                            Direction face,
                                            RandomSource random) {
        if (style == Style.MODERN || style == Style.ROMANESQUE) {
            addModelQuads(quads, blockPath, "inner", rotation, face, random);
            return;
        }

        addModelQuads(quads, blockPath, "straight", rotation, face, random);
        addModelQuads(quads, blockPath, "straight", rotation - 90, face, random);
    }

    private static void addModelQuads(List<GeometryQuad> quads,
                                      String blockPath,
                                      String suffix,
                                      int degrees,
                                      Direction face,
                                      RandomSource getRandom) {
        ErydonModel model = ModelParts.get(modelId(blockPath, suffix));
        AxiomFallbackQuads.add(quads, model, degrees, face, getRandom, true);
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
