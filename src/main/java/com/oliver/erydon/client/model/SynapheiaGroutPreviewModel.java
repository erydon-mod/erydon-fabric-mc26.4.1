package com.oliver.erydon.client.model;

import com.oliver.erydon.client.model.SpiralStairCtmGeometry.Vertex;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Gives item icons and tools the same joint without requiring a precomposited sprite. */
final class SynapheiaGroutPreviewModel extends ForwardingModel {
    private final SynapheiaManifest.Rule rule;
    private volatile Mesh itemMesh;

    SynapheiaGroutPreviewModel(ErydonModel wrapped, SynapheiaManifest.Rule rule) {
        this.wrapped = wrapped;
        this.rule = rule;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
        return withGrout(wrapped.getQuads(state, face, getRandom), rule);
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        Mesh mesh = itemMesh;
        if (mesh == null) {
            var renderer = Renderer.get();
            if (renderer == null) {
                wrapped.emitItemQuads(stack, randomSupplier, context);
                return;
            }
            var builder = renderer.mutableMesh();
            var emitter = builder.emitter();
            TextureAtlasSprite stock = wrapped.getParticleIcon();
            TextureAtlasSprite grout = rule.grout().sprite(stock.contents().width());
            context.pushTransform(quad -> {
                Direction face = quad.nominalFace() == null ? quad.lightFace() : quad.nominalFace();
                if (!forEachPiece(vertices(quad, stock), face, stock, grout,
                        (vertices, sprite) -> emit(emitter, quad, vertices, sprite))) {
                    emitter.copyFrom(quad);
                    emitter.emit();
                }
                return false;
            });
            try {
                wrapped.emitItemQuads(stack, randomSupplier, context);
            } finally {
                context.popTransform();
            }
            mesh = builder.immutableCopy();
            itemMesh = mesh;
        }
        mesh.outputTo(context.getEmitter());
    }

    static List<GeometryQuad> withGrout(List<GeometryQuad> source, SynapheiaManifest.Rule rule) {
        if (source.isEmpty() || rule == null) {
            return source;
        }
        List<GeometryQuad> result = new ArrayList<>(source.size() * 3);
        for (GeometryQuad quad : source) {
            appendGrout(quad, rule.grout().sprite(quad.getSprite().contents().width()), result);
        }
        return List.copyOf(result);
    }

    static void appendGrout(GeometryQuad quad, TextureAtlasSprite grout, List<GeometryQuad> output) {
        if (!forEachPiece(vertices(quad), quad.direction(), quad.getSprite(), grout,
                (vertices, sprite) -> output.add(bake(quad, vertices, sprite)))) {
            output.add(quad);
        }
    }

    private static boolean forEachPiece(List<Vertex> vertices, Direction face, TextureAtlasSprite stock, TextureAtlasSprite grout,
                                        BiConsumer<List<Vertex>, TextureAtlasSprite> output) {
        var pieces = previewPieces(vertices, face, stock.contents().width());
        for (var piece : pieces) {
            TextureAtlasSprite sprite = piece.grout() ? grout : stock;
            var corners = piece.vertices();
            if (corners.size() == 4) {
                output.accept(corners, sprite);
            } else {
                for (int index = 1; index + 1 < corners.size(); index++) {
                    output.accept(SynapheiaRepeatBakedModel.padTriangle(
                            corners.get(0), corners.get(index), corners.get(index + 1)), sprite);
                }
            }
        }
        return !pieces.isEmpty();
    }

    private static List<SynapheiaGrout.Piece> previewPieces(List<Vertex> vertices, Direction face, int width) {
        // Lower shallow stairs extend below their block. Match the placed model's
        // UV and grout grid when the preview also enters a neighbouring texture cell.
        for (Vertex vertex : vertices) {
            float s = SpiralStairCtmGeometry.textureS(face, vertex.x(), vertex.y(), vertex.z());
            float t = SpiralStairCtmGeometry.textureT(face, vertex.x(), vertex.y(), vertex.z());
            if (outsideCell(s) || outsideCell(t)) {
                var fragments = SpiralStairCtmGeometry.splitPreservingThinSurfaces(face, vertices);
                if (fragments.isEmpty()) break;
                var pieces = new ArrayList<SynapheiaGrout.Piece>(fragments.size() * 3);
                for (var fragment : fragments) {
                    pieces.addAll(SynapheiaGrout.split(fragment.spriteVertices(face), width, face));
                }
                return pieces;
            }
        }
        return SynapheiaGrout.split(vertices, width, face);
    }

    private static boolean outsideCell(float coordinate) {
        return coordinate < -SpiralStairCtmGeometry.CELL_SNAP_EPSILON
                || coordinate > 1.0F + SpiralStairCtmGeometry.CELL_SNAP_EPSILON;
    }

    private static List<Vertex> vertices(MutableQuadView quad, TextureAtlasSprite sprite) {
        List<Vertex> vertices = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            boolean normal = quad.hasNormal(i);
            vertices.add(new Vertex(quad.x(i), quad.y(i), quad.z(i), quad.color(i), quad.lightmap(i), normal,
                    normal ? quad.normalX(i) : 0, normal ? quad.normalY(i) : 0, normal ? quad.normalZ(i) : 0,
                    normalized(quad.u(i), sprite.getU0(), sprite.getU1()),
                    normalized(quad.v(i), sprite.getV0(), sprite.getV1())));
        }
        return vertices;
    }

    private static List<Vertex> vertices(GeometryQuad quad) {
        TextureAtlasSprite sprite = quad.getSprite();
        int[] data = quad.getVertices();
        List<Vertex> vertices = new ArrayList<>(4);
        for (int i = 0; i < 4; i++) {
            int move = i * 8;
            int normal = data[move + 7];
            vertices.add(new Vertex(
                    value(data, move), value(data, move + 1), value(data, move + 2),
                    data[move + 3], data[move + 6], normal != 0,
                    (byte) normal / 127.0F, (byte) (normal >> 8) / 127.0F, (byte) (normal >> 16) / 127.0F,
                    normalized(value(data, move + 4), sprite.getU0(), sprite.getU1()),
                    normalized(value(data, move + 5), sprite.getV0(), sprite.getV1())));
        }
        return vertices;
    }

    private static float value(int[] data, int index) {
        return Float.intBitsToFloat(data[index]);
    }

    private static float normalized(float uv, float min, float max) {
        return SpiralStairCtmGeometry.clamp01((uv - min) / (max - min));
    }

    private static void emit(QuadEmitter out, MutableQuadView source, List<Vertex> vertices, TextureAtlasSprite sprite) {
        RenderMaterial.read(source).apply(out);
        out.tintIndex(source.tintIndex());
        out.tag(source.tag());
        out.cullFace(source.cullFace());
        out.nominalFace(source.nominalFace());
        for (int i = 0; i < 4; i++) {
            Vertex vertex = vertices.get(i);
            out.pos(i, vertex.x(), vertex.y(), vertex.z());
            out.color(i, vertex.color());
            out.lightmap(i, vertex.lightmap());
            out.uv(i, vertex.sourceU(), vertex.sourceV());
            if (vertex.hasNormal()) {
                out.normal(i, vertex.normalX(), vertex.normalY(), vertex.normalZ());
            }
        }
        out.materialBake(new net.minecraft.client.resources.model.sprite.Material.Baked(sprite, false), MutableQuadView.BAKE_NORMALIZED);
        out.emit();
    }

    private static GeometryQuad bake(GeometryQuad source, List<Vertex> vertices, TextureAtlasSprite sprite) {
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            int move = i * 8;
            Vertex vertex = vertices.get(i);
            data[move] = Float.floatToRawIntBits(vertex.x());
            data[move + 1] = Float.floatToRawIntBits(vertex.y());
            data[move + 2] = Float.floatToRawIntBits(vertex.z());
            data[move + 3] = vertex.color();
            data[move + 4] = Float.floatToRawIntBits(sprite.getU((vertex.sourceU() * 16.0F) / 16.0F));
            data[move + 5] = Float.floatToRawIntBits(sprite.getV((vertex.sourceV() * 16.0F) / 16.0F));
            data[move + 6] = vertex.lightmap();
            if (vertex.hasNormal()) {
                data[move + 7] = normalByte(vertex.normalX())
                        | (normalByte(vertex.normalY()) << 8) | (normalByte(vertex.normalZ()) << 16);
            }
        }
        return new GeometryQuad(data, source.getTintIndex(), source.direction(), sprite, source.isShade());
    }

    private static int normalByte(float normal) {
        return Math.round(normal * 127.0F) & 0xFF;
    }
}
