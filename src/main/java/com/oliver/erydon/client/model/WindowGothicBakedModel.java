package com.oliver.erydon.client.model;

import com.oliver.erydon.Erydon;
import com.oliver.erydon.block.WindowArchBlock.Glass;
import com.oliver.erydon.block.WindowFrenchGeorgianBlock.SillSide;
import com.oliver.erydon.block.WindowGothicBlock;
import com.oliver.erydon.client.ErydonHighPolishStatus;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import static com.oliver.erydon.block.WindowGothicBlock.*;

/** One wrapper per finish and model reload. No world or block positions are retained. */
public final class WindowGothicBakedModel extends ForwardingModel {
    static final String MODEL_PATH = "block/window/gothic/";
    public static final String[] MODEL_SUFFIXES = {
            "head", "lower", "single_lh", "single_rh", "multi_lh", "multi_rh",
            "top_rail_lh", "top_rail_rh", "post", "sill", "sill_lh", "sill_rh", "rail"
    };
    private static final int STRAIGHT = 0, LEFT = 1, RIGHT = 2;
    private final Parts parts;
    private final boolean highPolishTwoWay;
    private final RenderMaterial solid, translucent;
    private volatile TextureAtlasSprite mirror;

    WindowGothicBakedModel(ErydonModel model, Parts parts, boolean highPolishTwoWay) {
        wrapped = model;
        this.parts = parts;
        this.highPolishTwoWay = highPolishTwoWay;
        var renderer = Renderer.get();
        solid = renderer == null ? null : new MaterialFinder().clear().blendMode(net.minecraft.client.renderer.chunk.ChunkSectionLayer.SOLID).find();
        translucent = renderer == null ? null : new MaterialFinder().clear().blendMode(net.minecraft.client.renderer.chunk.ChunkSectionLayer.TRANSLUCENT).find();
    }

    public static Identifier modelId(String blockPath, String suffix) {
        return Identifier.fromNamespaceAndPath(Erydon.MOD_ID, MODEL_PATH + blockPath + "_" + suffix);
    }

    static void prepare(Map<String, Parts> windows, Identifier id, ErydonModel child) {
        String leaf = id.getPath().substring(MODEL_PATH.length());
        int split = leaf.indexOf("_window_gothic_");
        if (split < 0) return;
        split += "_window_gothic".length();
        String path = leaf.substring(0, split);
        windows.computeIfAbsent(path, Parts::new).prepare(leaf.substring(split + 1), child);
    }

    /** Children are independently baked. Keep the original model manager's final wrappers
     * for straight parts and prepare the extra cuts once, regardless of bake order. */
    static final class Parts {
        private final Map<String, Part> children = new HashMap<>();
        private final Function<Identifier, ErydonModel> lookup;

        Parts(String path) {
            this(path, id -> ModelParts.get(id));
        }

        Parts(String path, Function<Identifier, ErydonModel> lookup) {
            this.lookup = lookup;
            for (String suffix : MODEL_SUFFIXES) children.put(suffix, new Part(modelId(path, suffix)));
        }

        // FerriteCore replaces all six entries during BasicBakedModel construction.
        // Only the empty quad lists can be shared between window pieces.
        static Map<Direction, List<GeometryQuad>> emptySides() {
            var sides = new EnumMap<Direction, List<GeometryQuad>>(Direction.class);
            for (Direction direction : Direction.values()) sides.put(direction, List.of());
            return sides;
        }

        private static ErydonModel piece(ErydonModel model, List<GeometryQuad> quads) {
            return new SimpleBakedModel(quads, emptySides(), model.useAmbientOcclusion(), model.isGui3d(),
                    model.usesBlockLight(), model.getParticleIcon(), model.getTransform(), model.getOverrides());
        }

        private static final class Part {
            final Identifier id;
            volatile ErydonModel straight;
            ErydonModel left, right, base, baseLeft, baseRight;

            Part(Identifier id) { this.id = id; }
        }

        void prepare(String suffix, ErydonModel model) {
            Part part = children.get(suffix);
            if (part == null) return;
            boolean sill = suffix.equals("sill");
            boolean lower = suffix.equals("lower");
            boolean opening = suffix.startsWith("single_") || suffix.startsWith("multi_");
            if (!opening && !sill && !lower && !suffix.equals("head") && !suffix.equals("rail")) return;
            // The Gothic templates keep all faces in the unculled bucket.
            List<GeometryQuad> quads = model.getQuads(null, null, RandomSource.create(0));
            if (!opening) {
                part.left = piece(model, WindowBottomRail.gothicMitre(quads, false, sill, false));
                part.right = piece(model, WindowBottomRail.gothicMitre(quads, true, sill, false));
            }
            if (lower || opening) {
                quads = WindowBottomRail.gothicBase(quads, suffix);
                part.base = piece(model, quads);
            }
            if (lower || sill) {
                part.baseLeft = piece(model, WindowBottomRail.gothicMitre(quads, false, sill, sill));
                part.baseRight = piece(model, WindowBottomRail.gothicMitre(quads, true, sill, sill));
            }
        }

        ErydonModel get(String suffix, int end, boolean base) {
            Part part = children.get(suffix);
            ErydonModel selected = switch (end) {
                case LEFT -> base ? part.baseLeft : part.left;
                case RIGHT -> base ? part.baseRight : part.right;
                default -> base ? part.base : part.straight;
            };
            if (selected == null) {
                selected = part.straight;
                if (selected == null) part.straight = selected = lookup.apply(part.id);
            }
            return selected;
        }
    }

    @Override public boolean isVanillaAdapter() { return false; }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> getRandom, RenderContext context) {
        if (!(state.getBlock() instanceof WindowGothicBlock)) {
            wrapped.emitBlockQuads(view, state, pos, getRandom, context);
            return;
        }
        draw(state, layout(state, view, pos), context, null, null);
    }

    /** Context-free previews use an isolated fixed head. The inventory has its own authored icon. */
    @Override
    public List<GeometryQuad> getQuads(BlockState state, Direction face, RandomSource getRandom) {
        if (state == null || !(state.getBlock() instanceof WindowGothicBlock))
            return wrapped.getQuads(state, face, getRandom);
        if (face != null) return List.of();
        List<GeometryQuad> quads = new ArrayList<>();
        draw(state, layout(state, null, null), null, quads, getRandom);
        return quads;
    }

    private void draw(BlockState state, Layout row, RenderContext context, List<GeometryQuad> output, RandomSource getRandom) {
        Direction facing = state.getValue(FACING);
        Direction second = secondaryFacing(state);
        int end = second == null ? STRAIGHT : second == facing.getClockWise() ? RIGHT : LEFT;
        face(state, row, facing, end, context, output, getRandom);
        if (second != null) {
            face(state, row, second, end == LEFT ? RIGHT : LEFT, context, output, getRandom);
        }
    }

    private void face(BlockState state, Layout row, Direction facing, int end, RenderContext context,
                      List<GeometryQuad> output, RandomSource getRandom) {
        boolean inward = state.getValue(SILL_SIDE) == SillSide.INWARD;
        boolean sill = state.getValue(SILL_SIDE) != SillSide.NONE;
        boolean open = state.getValue(OPEN);
        Glass glass = state.getValue(GLASS);
        Direction outside = outside(facing, row.wing(), inward);
        TextureAtlasSprite coating = glass.isTwoWay() ? mirrorSprite() : null;
        boolean split = context != null && solid != null;
        if (split) {
            RenderMaterial reflective = coating != null && highPolishTwoWay && ErydonHighPolishStatus.supportedGlassShaderInUse()
                    ? translucent : solid;
            context.pushTransform(quad -> {
                WindowArchBakedModel.applyGlassFinish(quad, glass, outside, coating,
                        solid, translucent, solid, reflective);
                return true;
            });
        }
        int start = output == null ? 0 : output.size();
        try {
            if (row.top()) {
                emit(parts.get("head", end, false), facing, false, context, output, getRandom);
                if (row.topRail() != Wing.NONE)
                    emit(parts.get(row.topRail() == Wing.LH ? "top_rail_lh" : "top_rail_rh", STRAIGHT, false),
                            facing, false, context, output, getRandom);
            } else if (!open) {
                boolean rail = row.bottom() && !sill;
                emit(parts.get("lower", end, rail), facing, false, context, output, getRandom);
                if (rail) emit(parts.get("rail", end, false), facing, false, context, output, getRandom);
            } else if (row.wing() != Wing.NONE) {
                boolean left = row.wing() == Wing.LH;
                String leaf = row.single() ? left ? "single_lh" : "single_rh" : left ? "multi_lh" : "multi_rh";
                emit(parts.get(leaf, STRAIGHT, row.bottom()), facing, false, context, output, getRandom);
                if (row.bottom()) emit(parts.get(left ? "sill_lh" : "sill_rh", STRAIGHT, false),
                        facing, false, context, output, getRandom);
            } else if (end == LEFT) {
                // Only the arm whose local left edge meets the turn owns the shared post.
                emit(parts.get("post", STRAIGHT, false), facing, false, context, output, getRandom);
            }
            if (row.bottom() && sill) {
                // Reversing an inward sill exchanges its two ends.
                int cut = !inward || end == STRAIGHT ? end : end == LEFT ? RIGHT : LEFT;
                emit(parts.get("sill", cut, inward), facing, inward, context, output, getRandom);
            }
        } finally {
            if (split) context.popTransform();
        }
        if (output != null && coating != null) {
            for (int i = start; i < output.size(); i++) {
                GeometryQuad quad = output.get(i);
                if (glass.mirrorsFace(outside, quad.direction(), quad.getTintIndex()))
                    output.set(i, WindowArchBakedModel.mirrorQuad(quad, coating));
            }
        }
    }

    static Direction outside(Direction facing, Wing wing, boolean inward) {
        Direction outer = switch (wing) {
            case LH -> facing.getCounterClockWise();
            case RH -> facing.getClockWise();
            case NONE -> facing;
        };
        return inward ? outer.getOpposite() : outer;
    }

    private TextureAtlasSprite mirrorSprite() {
        TextureAtlasSprite sprite = mirror;
        if (sprite == null) mirror = sprite = parts.lookup.apply(WindowArchBakedModel.MIRROR_MATERIAL_MODEL).getParticleIcon();
        return sprite;
    }

    private static void emit(ErydonModel model, Direction facing, boolean inward, RenderContext context,
                             List<GeometryQuad> output, RandomSource getRandom) {
        int rotation = switch (inward ? facing.getOpposite() : facing) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
        if (context != null) {
            if (inward) context.pushTransform(new WindowSillTransform(facing));
            try {
                WorldAlignedYRotation.emitUsingBakedFace(context, model, rotation);
            } finally {
                if (inward) context.popTransform();
            }
        } else {
            int start = output.size();
            AxiomFallbackQuads.add(output, model, rotation, null, getRandom, true);
            if (inward) for (int i = start; i < output.size(); i++)
                output.set(i, WindowSillTransform.translate(output.get(i), facing));
        }
    }
}
