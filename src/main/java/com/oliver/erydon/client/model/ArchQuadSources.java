package com.oliver.erydon.client.model;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

/** Distinguishes assembled arch lists from ordinary, disjoint vanilla face buckets. */
final class ArchQuadSources {
    /** For supported arch states, getQuads(state, null, random) contains every source face once. */
    interface Complete {}

    /** Optional authored bucket provenance for the same complete, ordered stream. */
    interface CullMetadata extends Complete {
        Sources sourceQuads(BlockState state, RandomSource getRandom);
    }

    /** Used only while building a cached arch template; ordinary collectors stay unchanged. */
    static final class Sources extends ArrayList<GeometryQuad> {
        private final List<Direction> cullFaces = new ArrayList<>();

        void add(GeometryQuad quad, Direction cullFace) {
            super.add(quad);
            cullFaces.add(cullFace);
        }

        @Override public boolean add(GeometryQuad quad) {
            add(quad, null);
            return true;
        }

        Direction cullFace(int index) { return cullFaces.get(index); }

        void reflectCullFace(int index, ArchHorizontalReflection reflection) {
            cullFaces.set(index, reflection.face(cullFaces.get(index)));
        }
    }

    // Resolve the Minecraft method by signature, so both named development and
    // intermediary production names work without reflective name remapping.
    private static final String QUADS_METHOD = Arrays.stream(ErydonModel.class.getMethods())
            .filter(method -> method.getReturnType() == List.class
                    && Arrays.equals(method.getParameterTypes(), new Class<?>[]{
                    BlockState.class, Direction.class, RandomSource.class}))
            .map(Method::getName).findFirst().orElseThrow();
    private static final ClassValue<Boolean> TRANSPARENT = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod(QUADS_METHOD, BlockState.class, Direction.class, RandomSource.class)
                        .getDeclaringClass() == ForwardingModel.class
                        && type.getMethod("getWrappedModel").getDeclaringClass() == ForwardingModel.class;
            } catch (ReflectiveOperationException | SecurityException unsupported) {
                return false;
            }
        }
    };

    private ArchQuadSources() {}

    /** Called once when the renderer is constructed, never for each emitted block. */
    static boolean hasCompleteNullBucket(ErydonModel model) {
        for (int depth = 0; depth < 32 && model != null; depth++) {
            if (model instanceof Complete) return true;
            if (!(model instanceof ForwardingModel forwarding)
                    || !TRANSPARENT.get(model.getClass())) return false;
            model = forwarding.getWrappedModel();
        }
        return false;
    }

    static CullMetadata cullMetadata(ErydonModel model) {
        for (int depth = 0; depth < 32 && model != null; depth++) {
            if (model instanceof CullMetadata metadata) return metadata;
            if (!(model instanceof ForwardingModel forwarding)
                    || !TRANSPARENT.get(model.getClass())) return null;
            model = forwarding.getWrappedModel();
        }
        return null;
    }

    /** No intermediate or external transform may move the proven boundary. */
    static boolean canCullThroughSynapheia(ErydonModel wrapped, boolean externalTransform) {
        return !externalTransform && wrapped instanceof ArchRepeatCtmRenderer;
    }
}
