package com.oliver.erydon.client.model;

import com.oliver.erydon.block.SlopeVerticalLayerBlock;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

final class SlopeVerticalLayerBakedModel extends ForwardingModel {
    private static final SlopeVerticalLayerGeometry ITEM_SHAPE = SlopeVerticalLayerGeometry.of(Direction.NORTH, 1, 0);
    private final TextureAtlasSprite particle;
    private final ItemTransforms transformation;
    private final Map<SlopeVerticalLayerGeometry, BakedFaces> fallback = new ConcurrentHashMap<>();

    SlopeVerticalLayerBakedModel(ErydonModel wrapped) {
        this.wrapped = wrapped;
        this.particle = wrapped.getParticleIcon();
        this.transformation = ErydonSlopeItemTransforms.forFamily(
                ErydonSlopeModelClassifier.Family.VERTICAL, wrapped.getTransform());
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public ItemTransforms getTransform() {
        return transformation;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> getRandom, RenderContext context) {
        if (!(state.getBlock() instanceof SlopeVerticalLayerBlock)) {
            wrapped.emitBlockQuads(view, state, pos, getRandom, context);
            return;
        }

        boolean occlusion = SlopeNeighbourOcclusion.push(view, state, pos, context);
        try {
            emit(SlopeVerticalLayerGeometry.of(state), ErydonCtmService.slopeSprites(state, pos, particle), context, true);
        } finally {
            if (occlusion) context.popTransform();
        }
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> getRandom, RenderContext context) {
        emit(ITEM_SHAPE, face -> particle, context, false);
    }

    private static void emit(SlopeVerticalLayerGeometry geometry, ErydonCtmService.FaceSprites sprites,
                             RenderContext context, boolean placed) {
        var emitter = context.getEmitter();
        for (var quad : geometry.quads) {
            emitter.cullFace(placed ? quad.cullFace() : null);
            emitter.nominalFace(quad.face());
            emitter.color(-1, -1, -1, -1);
            for (int index = 0; index < 4; index++) {
                var cell = quad.vertex(index);
                var point = cell.vertex();
                emitter.pos(index, point.x(), point.y(), point.z());
                emitter.uv(index, cell.localS() * 16, cell.localT() * 16);
            }
            emitter.materialBake(new net.minecraft.client.resources.model.sprite.Material.Baked(sprites.sprite(quad.face()), false), MutableQuadView.BAKE_ROTATE_NONE);
            emitter.emit();
        }
    }

    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
        if (state != null && !(state.getBlock() instanceof SlopeVerticalLayerBlock)) {
            return wrapped.getQuads(state, face, getRandom);
        }
        // Vanilla/Axiom fetches unculled faces and the six neighbour-culled buckets separately.
        var geometry = state == null ? ITEM_SHAPE : SlopeVerticalLayerGeometry.of(state);
        BakedFaces faces = fallback.computeIfAbsent(geometry, this::bakeFaces);
        return face == null ? faces.unculled : faces.culled.getOrDefault(face, List.of());
    }

    private BakedFaces bakeFaces(SlopeVerticalLayerGeometry geometry) {
        List<GeometryQuad> unculled = new ArrayList<>();
        Map<Direction, List<GeometryQuad>> culled = new EnumMap<>(Direction.class);
        for (var quad : geometry.quads) {
            int[] data = new int[32];
            for (int index = 0; index < 4; index++) {
                var cell = quad.vertex(index);
                var point = cell.vertex();
                int relative = index * 8;
                data[relative] = Float.floatToRawIntBits(point.x());
                data[relative + 1] = Float.floatToRawIntBits(point.y());
                data[relative + 2] = Float.floatToRawIntBits(point.z());
                data[relative + 3] = -1;
                data[relative + 4] = Float.floatToRawIntBits(particle.getU(cell.localS()));
                data[relative + 5] = Float.floatToRawIntBits(particle.getV(cell.localT()));
            }
            GeometryQuad baked = new GeometryQuad(data, -1, quad.face(), particle, true);
            if (quad.cullFace() == null) unculled.add(baked);
            else culled.computeIfAbsent(quad.cullFace(), face -> new ArrayList<>()).add(baked);
        }
        culled.replaceAll((face, quads) -> List.copyOf(quads));
        return new BakedFaces(List.copyOf(unculled), Map.copyOf(culled));
    }

    private record BakedFaces(List<GeometryQuad> unculled, Map<Direction, List<GeometryQuad>> culled) {
    }
}
