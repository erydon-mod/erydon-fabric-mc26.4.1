package com.oliver.erydon.client.model;

import com.oliver.erydon.block.ShallowStairsBottomBlock;
import com.oliver.erydon.block.ShallowStairsTopBlock;
import com.oliver.erydon.client.pom.ErydonCuPomRuntimeState;
import com.oliver.erydon.client.pom.InlaySubstrateTransport;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static com.oliver.erydon.client.model.SpiralStairCtmGeometry.Vertex;
import static com.oliver.erydon.client.model.SynapheiaSlopeConnections.Point;
import static com.oliver.erydon.client.model.SynapheiaSlopeConnections.Surface;

/** Half-block risers retain inlay; narrower quarter-step risers retain only stock stone. */
final class SynapheiaInlayRiserLaunchChecks {
    private static final int LIGHT = 0x00F000F0;
    private static final int TAG = 733;
    private static int states, classified, captures, suppressed, preserved, pbrDraws, fallbackDraws, stockDraws;
    private static int regularRisers, shallowBareRisers;
    private static final EnumMap<Direction, Integer> PRESERVED_FACES = new EnumMap<>(Direction.class);

    private SynapheiaInlayRiserLaunchChecks() { }

    static void run() throws Exception {
        states = classified = captures = suppressed = preserved = pbrDraws = fallbackDraws = stockDraws = 0;
        regularRisers = shallowBareRisers = 0;
        PRESERVED_FACES.clear();
        SynapheiaLaunchFixtures.renderer();
        Field current = field(SynapheiaService.class, "current");
        Field runtime = field(ErydonCuPomRuntimeState.class, "state");
        Field supported = field(InlaySubstrateTransport.class, "sourceSupported");
        Field records = field(InlaySubstrateTransport.class, "records");
        Object previousSnapshot = current.get(null), previousRuntime = runtime.get(null);
        Object previousRecords = records.get(null);
        boolean previousSupported = supported.getBoolean(null);
        List<SpriteContents> contents = new ArrayList<>();
        try {
            // Exercise the real renderer gate. Unverified vertex layouts must keep
            // ordinary inlay geometry and suppress all transient shader payloads.
            runtime.set(null, ErydonCuPomRuntimeState.State.EXACT_BOUNDS);
            InlaySubstrateTransport.setSourceSupported(true);
            boolean transport = InlaySubstrateTransport.rendererSupported();
            require(InlaySubstrateTransport.enabled() == transport, "Inlay PBR ignored renderer capability");
            List<TextureAtlasSprite> stock = new ArrayList<>(), overlaySprites = new ArrayList<>();
            Map<Identifier, Integer> stockRecords = new LinkedHashMap<>();
            for (int i = 0; i < 36; i++) {
                Identifier id = Identifier.fromNamespaceAndPath("minecraft", "riser_probe_stock/" + i);
                SpriteContents content = content(id); contents.add(content);
                stock.add(new ProbeSprite(content, i)); stockRecords.put(id, i);
            }
            SpriteContents overlayContents = content(Identifier.fromNamespaceAndPath("erydon", "riser_probe_overlay"));
            contents.add(overlayContents);
            for (int i = 0; i < 47; i++) overlaySprites.add(new ProbeSprite(overlayContents, 64 + i));
            records.set(null, Map.copyOf(stockRecords));
            Reflection calls = new Reflection();
            for (String motif : List.of("trim", "guilloche", "quatrefoil", "rosette"))
                for (String metal : List.of("bronze", "silver")) for (String form : List.of(
                        "stairs", "stairs_shallow_bottom", "stairs_shallow_top")) {
                    Block block = fixture(motif, metal, form);
                    Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                    var repeat = repeat(id, stock);
                    var overlay = overlay(id, motif, metal);
                    var plan = SynapheiaBlockPlan.compile(id, List.of(repeat, overlay));
                    var handles = new ReloadSpriteHandles.Builder<SynapheiaManifest.Rule, List<TextureAtlasSprite>>()
                            .bind(repeat, repeat.tiles(), () -> stock)
                            .bind(overlay, overlay.tiles(), () -> overlaySprites).build();
                    var snapshot = new SynapheiaService.Snapshot(SynapheiaService.current().generation(),
                            Map.of(id, List.of(repeat, overlay)), Map.of(id, plan), 1, 1, "riser-fixture", handles);
                    current.set(null, snapshot);
                    ErydonModel wrapped = (ErydonModel) Proxy.newProxyInstance(ErydonModel.class.getClassLoader(),
                            new Class<?>[]{ErydonModel.class}, (proxy, method, arguments) -> {
                                if (method.getName().equals("getParticleIcon")) return stock.get(0);
                                throw new AssertionError("Unexpected wrapped model access: " + method);
                            });
                    var renderer = new SynapheiaRepeatBakedModel(wrapped, new BlockModelId(id, ""), plan, snapshot);
                    List<Half> halves = form.equals("stairs") ? List.of(Half.BOTTOM, Half.TOP)
                            : List.of(form.endsWith("bottom") ? Half.BOTTOM : Half.TOP);
                    for (Direction facing : Direction.Plane.HORIZONTAL) for (StairsShape shape : StairsShape.values())
                        for (Half half : halves) {
                            BlockState state = block.defaultBlockState().setValue(StairBlock.FACING, facing)
                                    .setValue(StairBlock.SHAPE, shape).setValue(StairBlock.HALF, half);
                            String context = id + "/" + facing + "/" + shape + "/" + half;
                            require(SynapheiaMultifaceConnections.supportsInlayStair(state), "Inlay stair not recognized: " + context);
                            require(SynapheiaMultifaceConnections.supportsTrimStair(state) == motif.equals("trim"),
                                    "Detailed motif entered the plain Trim ribbon whitelist: " + context);
                            List<Surface> originals = SynapheiaMultifaceConnections.surfaces(state);
                            for (Surface surface : SynapheiaMultifaceConnections.cellSurfaces(state)) {
                                require(containedByOriginal(surface, originals),
                                        "World-cell patch escaped its original physical rectangle: " + context
                                                + "/" + surface.face + "/points=" + Arrays.toString(surface.points));
                                List<Vertex> vertices = vertices(surface);
                                boolean internal = expectedBare(surface, originals);
                                if (internalPlane(surface)) {
                                    if (form.equals("stairs")) {
                                        require(!internal, "A native half-block riser was treated as a quarter step: " + context);
                                        regularRisers++;
                                    } else if (internal) shallowBareRisers++;
                                }
                                require(SynapheiaMultifaceConnections.isInternalInlayRiser(state, surface.face, vertices) == internal,
                                        "Internal-riser classification differs: " + context + "/" + surface.face);
                                classified++;
                                SynapheiaCellGeometry.Cell cell = cell(surface);
                                captureAndBase(calls, renderer, state, surface.face, vertices, cell, repeat, overlay,
                                        stock, internal, context);
                                emission(calls, renderer, state, surface.face, vertices, cell, overlay, internal, -1, context);
                                emission(calls, renderer, state, surface.face, vertices, cell, overlay, internal, 7, context);
                            }
                            states++;
                        }
                    classifierControls(block.defaultBlockState());
                }
            require(states == 640 && suppressed > 100 && captures == classified
                            && (transport ? pbrDraws > 100 && fallbackDraws == 0 : fallbackDraws > 100 && pbrDraws == 0)
                            && regularRisers > 100 && shallowBareRisers > 100,
                    "Inlay-riser matrix incomplete");
            for (Direction face : Direction.values()) require(PRESERVED_FACES.getOrDefault(face, 0) > 0,
                    "No decorated exterior was preserved on " + face);
            System.out.println("ERYDON_INLAY_RISERS_OK states=" + states + " classified_sources=" + classified
                    + " capture_and_stock_replays=" + captures + " suppressed_riser_emissions=" + suppressed
                    + " preserved_exterior_emissions=" + preserved + " enabled_pbr_draws=" + pbrDraws + " fallback_draws=" + fallbackDraws
                    + " decorated_half_block_risers=" + regularRisers + " bare_quarter_step_risers=" + shallowBareRisers
                    + " stock_draws=" + stockDraws + " exterior_faces=" + PRESERVED_FACES
                    + " (four motifs, both metals, all profiles/facings/corners/halves; half-block inlay and bare quarter steps)");
        } finally {
            current.set(null, previousSnapshot);
            records.set(null, previousRecords);
            supported.setBoolean(null, previousSupported);
            runtime.set(null, previousRuntime);
            for (SpriteContents content : contents) content.close();
        }
    }

    private static void captureAndBase(Reflection calls, SynapheiaRepeatBakedModel renderer, BlockState state,
                                       Direction face, List<Vertex> vertices, SynapheiaCellGeometry.Cell cell,
                                       SynapheiaManifest.Rule repeat, SynapheiaManifest.Rule overlay, List<TextureAtlasSprite> stock,
                                       boolean internal, String context) throws Exception {
        var builder = Renderer.get().mutableMesh();
        QuadEmitter quad = builder.emitter();
        quad.nominalFace(face); quad.cullFace(null); quad.tag(TAG); quad.tintIndex(-1);
        for (int i = 0; i < 4; i++) {
            Vertex p = vertices.get(i);
            quad.pos(i, p.x(), p.y(), p.z()); quad.lightmap(i, LIGHT); quad.color(i, -1);
            quad.uv(i, SynapheiaCellGeometry.u(face, p, cell), SynapheiaCellGeometry.v(face, p, cell));
        }
        quad.materialBake(new net.minecraft.client.resources.model.sprite.Material.Baked(stock.get(0), false), MutableQuadView.BAKE_NORMALIZED);
        float[] before = values(quad);
        require(SynapheiaMultifaceConnections.isInternalInlayRiser(state, face, quad) == internal,
                "Quad/list classifiers disagree: " + context + "/" + face);
        var renderCall = new SynapheiaRepeatBakedModel.RenderCallState(true, false);
        calls.observe.invoke(renderer, renderCall, state, quad, List.of(overlay), true, stock.get(0), repeat, BlockPos.ZERO);
        require(renderCall.overlayCount() == (internal ? 0 : 1), "Riser capture suppression/exterior capture failed: " + context + "/" + face);
        require(Arrays.equals(before, values(quad)), "Overlay capture modified stock positions/UV: " + context);
        require(SynapheiaRepeatBakedModel.repeatDisposition(repeat, cell).streamsOriginal(),
                "Bare riser lost its ordinary repeat-stone path: " + context);
        int phase = repeat.repeatSelection().tileIndex(cell.getX(face), cell.offsetY(face), cell.getZ(face), face);
        require(calls.repeat.invoke(renderer, quad, repeat, state, BlockPos.ZERO, cell, face) == stock.get(phase),
                "Repeat stone was not selected independently of inlay suppression: " + context);
        quad.emit();
        int[] emitted = {0};
        builder.forEach(q -> { emitted[0]++; require(q.tag() == TAG, "Stock repeat lost its tag"); });
        require(emitted[0] == 1, "Stock repeat surface was dropped: " + context);
        captures++; stockDraws++;
    }

    private static void emission(Reflection calls, SynapheiaRepeatBakedModel renderer, BlockState state,
                                 Direction face, List<Vertex> vertices, SynapheiaCellGeometry.Cell cell,
                                 SynapheiaManifest.Rule rule, boolean internal, int record, String context) throws Exception {
        Object captured = calls.capture.newInstance(face, face, null, null, -1, TAG, vertices, null);
        Object source = calls.source.newInstance(captured, cell, rule, record);
        var cache = new SynapheiaNeighbourCache(pos -> pos.equals(BlockPos.ZERO) ? state : Blocks.AIR.defaultBlockState(), BlockPos.ZERO);
        var builder = Renderer.get().mutableMesh();
        QuadEmitter delegate = builder.emitter();
        int[] emitted = {0};
        QuadEmitter emitter = (QuadEmitter) Proxy.newProxyInstance(QuadEmitter.class.getClassLoader(), new Class<?>[]{QuadEmitter.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("emit")) {
                        emitted[0]++;
                        boolean ribbon = InlaySubstrateTransport.currentRibbon();
                        int sent = InlaySubstrateTransport.currentRecord();
                        boolean transport = InlaySubstrateTransport.rendererSupported();
                        if (!transport) {
                            require(sent == -1 && !ribbon, "Unsupported renderer received a substrate payload: " + context);
                            if (record >= 0) fallbackDraws++;
                        }
                        short expected = transport && record >= 0 ? InlaySubstrateTransport.encodedRenderType(sent, ribbon) : 0;
                        require(InlaySubstrateTransport.currentEncodedRenderType() == expected,
                                "PBR record encoding mismatch: " + context);
                        // The shader advances one row at V >= 1 on a below-owner
                        // ribbon. Test the tile actually sampled after that advance.
                        int sampled = ribbon && sent >= 0 && cell.offsetY(face) == -1
                                ? sent / 36 * 36 + (sent + 6) % 36 : sent;
                        require(sampled == (transport ? record : -1), "The overlay/perimeter sampled a different tile: " + context);
                        if (transport && record >= 0) pbrDraws++;
                    }
                    try {
                        Object result = method.invoke(delegate, arguments);
                        return result == delegate ? proxy : result;
                    } catch (InvocationTargetException failure) { throw failure.getCause(); }
                });
        Map<Object, Object> selected = new LinkedHashMap<>();
        int returned = (int) calls.emit.invoke(renderer, emitter, cache, selected, state, BlockPos.ZERO, source);
        int[] meshes = {0};
        builder.forEach(q -> {
            meshes[0]++; require(q.tag() == TAG, "Exterior inlay lost its source tag");
            for (int i = 0; i < 4; i++) require(q.lightmap(i) == LIGHT, "Exterior inlay lost its source light");
        });
        if (internal) {
            require(returned == 0 && emitted[0] == 0 && meshes[0] == 0 && selected.isEmpty(),
                    "Bare riser emitted an overlay/PBR surface: " + context + "/" + face + "/record=" + record);
            suppressed++;
        } else {
            require(returned > 0 && emitted[0] > 0 && meshes[0] == emitted[0],
                    "Decorated exterior overlay disappeared: " + context + "/" + face
                            + "/record=" + record + "/cell=" + cell + "/returned=" + returned
                            + "/emitted=" + emitted[0] + "/meshes=" + meshes[0]
                            + "/vertices=" + vertices);
            preserved++; PRESERVED_FACES.merge(face, 1, Integer::sum);
        }
        require(InlaySubstrateTransport.currentEncodedRenderType() == 0, "PBR payload escaped the emitter's scope");
    }

    private static void classifierControls(BlockState inlay) {
        List<Surface> originals = SynapheiaMultifaceConnections.surfaces(inlay);
        for (Surface authored : originals)
            require(SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, authored.face, vertices(authored))
                            == expectedBare(authored, originals),
                    "Native merged face did not follow the inclusive half-block threshold");
        for (Direction face : Direction.values()) {
            Surface inset = rectangle(face, .5F);
            List<Vertex> vertices = vertices(inset);
            if (face.getAxis() == Direction.Axis.Y)
                require(!SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, face, vertices),
                        "Horizontal treads/undersides entered the bare-riser rule");
            require(!SynapheiaMultifaceConnections.isInternalInlayRiser(Blocks.STONE_STAIRS.defaultBlockState(), face, vertices),
                    "Vanilla stairs entered the inlay-only riser rule");
            if (face.getAxis() != Direction.Axis.Y) {
                var tilted = new ArrayList<>(vertices); Vertex p = tilted.get(2);
                tilted.set(2, new Vertex(p.x() + face.getStepX() * .1F, p.y(), p.z() + face.getStepZ() * .1F,
                        p.color(), p.lightmap(), p.hasNormal(), p.normalX(), p.normalY(), p.normalZ()));
                require(!SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, face, tilted),
                        "A non-planar/sloping face was mistaken for a stair riser");
            }
            require(!SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, face, vertices(rectangle(face, 0)))
                            && !SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, face, vertices(rectangle(face, 1))),
                    "A boundary back or side was mistaken for an internal riser");
            // The native shallow-top outer-right model has 0.001-pixel safety
            // planes. Their tiny inset belongs to the decorated exterior side.
            QuadEmitter quad = Renderer.get().mutableMesh().emitter();
            quad.nominalFace(face);
            for (float plane : new float[]{-.0000625F, .0000625F, 1 - .0000625F, 1 + .0000625F}) {
                List<Vertex> cap = vertices(rectangle(face, plane));
                require(!SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, face, cap),
                        "An authored exterior safety cap was mistaken for an internal riser: " + face + "/" + plane);
                for (int i = 0; i < 4; i++) {
                    Vertex p = cap.get(i); quad.pos(i, p.x(), p.y(), p.z());
                }
                require(!SynapheiaMultifaceConnections.isInternalInlayRiser(inlay, face, quad),
                        "An authored exterior safety quad was mistaken for an internal riser: " + face + "/" + plane);
            }
        }
    }

    private static Surface rectangle(Direction face, float plane) {
        Point[] points = new Point[4];
        for (int i = 0; i < 4; i++) {
            float s = i == 1 || i == 2 ? 1 : 0, t = i >= 2 ? 1 : 0;
            points[i] = switch (face.getAxis()) { case X -> new Point(plane, t, s); case Y -> new Point(s, plane, t); case Z -> new Point(s, t, plane); };
        }
        return new Surface(face, points);
    }
    private static List<Vertex> vertices(Surface surface) {
        List<Point> points = new ArrayList<>(List.of(surface.points));
        Point n = points.get(1).minus(points.get(0)).cross(points.get(2).minus(points.get(0)));
        if (n.x() * surface.face.getStepX() + n.y() * surface.face.getStepY() + n.z() * surface.face.getStepZ() < 0)
            Collections.reverse(points);
        if (points.size() == 3) points.add(points.get(0)); // Match the baked stair's A-B-C-A order.
        return points.stream().map(p -> new Vertex(p.x(), p.y(), p.z(), -1, LIGHT, false, 0, 0, 0)).toList();
    }
    private static SynapheiaCellGeometry.Cell cell(Surface surface) {
        float minS = Float.POSITIVE_INFINITY, maxS = Float.NEGATIVE_INFINITY, minT = minS, maxT = maxS;
        for (Point p : surface.points) {
            float s = surface.face.getAxis() == Direction.Axis.X ? p.z() : p.x();
            float t = surface.face.getAxis() == Direction.Axis.Y ? p.z() : p.y();
            minS = Math.min(minS, s); maxS = Math.max(maxS, s); minT = Math.min(minT, t); maxT = Math.max(maxT, t);
        }
        return new SynapheiaCellGeometry.Cell((int)Math.floor((minS + maxS) / 2), (int)Math.floor((minT + maxT) / 2));
    }
    private static boolean internalPlane(Surface surface) {
        if (surface.face.getAxis() == Direction.Axis.Y) return false;
        float coordinate = surface.face.getAxis() == Direction.Axis.X ? surface.points[0].x() : surface.points[0].z();
        return Math.abs(coordinate) > .0001F && Math.abs(coordinate - 1) > .0001F;
    }
    /** Use the native merged physical rectangle, never a signed-cell fragment's dimensions. */
    private static boolean expectedBare(Surface surface, List<Surface> originals) {
        if (!internalPlane(surface)) return false;
        for (Surface original : originals) {
            if (original.face != surface.face || !containedByOriginal(surface, List.of(original))) continue;
            float minS = Float.POSITIVE_INFINITY, minT = minS;
            float maxS = Float.NEGATIVE_INFINITY, maxT = maxS;
            for (Point p : original.points) {
                float s = original.face.getAxis() == Direction.Axis.X ? p.z() : p.x();
                float t = original.face.getAxis() == Direction.Axis.Y ? p.z() : p.y();
                minS = Math.min(minS, s); maxS = Math.max(maxS, s);
                minT = Math.min(minT, t); maxT = Math.max(maxT, t);
            }
            if (maxS - minS >= .5F - .0001F && maxT - minT >= .5F - .0001F) return false;
        }
        return true;
    }
    /** Direct XYZ bounds deliberately do not reuse the texture-cell axis projection. */
    private static boolean containedByOriginal(Surface cell, List<Surface> originals) {
        // A lower stair's below-zero triangle spans both tread side patches.
        // Each of its vertices must be on one of the actual coplanar polygons.
        if (cell.points.length == 3 && cell.face.getAxis().isHorizontal()) {
            for (Point p : cell.points) {
                boolean found = false;
                for (Surface original : originals) if (original.face == cell.face
                        && SynapheiaTrimHinges.inside(cell.face, original, new SynapheiaSlopeConnections.Edge(p, p)) != null)
                    found = true;
                if (!found) return false;
            }
            return true;
        }
        for (Surface original : originals) {
            if (original.face != cell.face) continue;
            float minX = Float.POSITIVE_INFINITY, minY = minX, minZ = minX;
            float maxX = Float.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
            for (Point p : original.points) {
                minX = Math.min(minX, p.x()); maxX = Math.max(maxX, p.x());
                minY = Math.min(minY, p.y()); maxY = Math.max(maxY, p.y());
                minZ = Math.min(minZ, p.z()); maxZ = Math.max(maxZ, p.z());
            }
            boolean contains = true;
            for (Point p : cell.points) contains &= p.x() >= minX - .000001F && p.x() <= maxX + .000001F
                    && p.y() >= minY - .000001F && p.y() <= maxY + .000001F
                    && p.z() >= minZ - .000001F && p.z() <= maxZ + .000001F;
            if (contains) return true;
        }
        return false;
    }
    private static float[] values(MutableQuadView quad) {
        float[] result = new float[20];
        for (int i = 0; i < 4; i++) { int relative = i * 5; result[relative] = quad.x(i); result[relative + 1] = quad.y(i);
            result[relative + 2] = quad.z(i); result[relative + 3] = quad.u(i); result[relative + 4] = quad.v(i); }
        return result;
    }
    private static Block fixture(String motif, String metal, String form) {
        Identifier id = Identifier.fromNamespaceAndPath("erydon", "glacium_" + motif + "_" + metal + "_" + form);
        Block block = BuiltInRegistries.BLOCK.getValue(id);
        if (block == Blocks.AIR) {
            var properties = SynapheiaLaunchFixtures.stone(id);
            Block created = form.endsWith("bottom") ? new ShallowStairsBottomBlock(Blocks.STONE.defaultBlockState(), properties)
                    : form.endsWith("top") ? new ShallowStairsTopBlock(Blocks.STONE.defaultBlockState(), properties)
                    : new StairBlock(Blocks.STONE.defaultBlockState(), properties);
            block = Registry.register(BuiltInRegistries.BLOCK, id, created);
            block.getStateDefinition().getPossibleStates().forEach(BlockState::initCache);
        }
        require(block instanceof StairBlock, "Wrong inlay stair fixture: " + id);
        require(form.endsWith("bottom") ? block instanceof ShallowStairsBottomBlock
                        : form.endsWith("top") ? block instanceof ShallowStairsTopBlock
                        : !(block instanceof ShallowStairsBottomBlock) && !(block instanceof ShallowStairsTopBlock),
                "Wrong stair-profile class on an existing fixture: " + id);
        return block;
    }
    private static SynapheiaManifest.Rule repeat(Identifier id, List<TextureAtlasSprite> stock) {
        return new SynapheiaManifest.Rule(Identifier.fromNamespaceAndPath("erydon", "riser_repeat_probe"), "fixture",
                SynapheiaManifest.Method.REPEAT, stock.stream().map(s -> s.contents().name()).toList(),
                Set.of(Direction.values()), Set.of(id), Set.of(), SynapheiaManifest.OverlayShape.UNIT_FACE,
                SynapheiaManifest.OverlayConnection.BLOCK, true, 10);
    }
    private static SynapheiaManifest.Rule overlay(Identifier id, String motif, String metal) {
        String family = motif.equals("rosette") ? "rose" : motif;
        return new SynapheiaManifest.Rule(Identifier.fromNamespaceAndPath("erydon", "riser_overlay_probe"), "fixture",
                SynapheiaManifest.Method.OVERLAY_CTM, IntStream.range(0, 47).mapToObj(i -> Identifier.fromNamespaceAndPath("minecraft",
                "optifine/ctm/overlay/" + family + "/" + metal + "/" + i)).toList(), Set.of(Direction.values()),
                Set.of(id), Set.of(), SynapheiaManifest.OverlayShape.SOURCE, SynapheiaManifest.OverlayConnection.RULE, true, 20);
    }
    private static SpriteContents content(Identifier id) {
        return new SpriteContents(id, new FrameSize(16, 16), new NativeImage(16, 16, false));
    }
    private static final class ProbeSprite extends TextureAtlasSprite {
        private ProbeSprite(SpriteContents contents, int slot) { super(Identifier.fromNamespaceAndPath("erydon", "riser_probe_atlas"), contents, 2048, 16, slot * 16, 0, 0); }
    }
    private static final class Reflection {
        final Constructor<?> capture, source;
        final Method emit, observe, repeat;
        Reflection() throws Exception {
            Class<?> captured = Class.forName(SynapheiaRepeatBakedModel.class.getName() + "$CapturedQuad");
            capture = captured.getDeclaredConstructor(Direction.class, Direction.class, Direction.class, RenderMaterial.class,
                    int.class, int.class, List.class, SynapheiaManifest.Rule.class); capture.setAccessible(true);
            Class<?> overlay = Class.forName(SynapheiaRepeatBakedModel.class.getName() + "$SourceOverlay");
            source = overlay.getDeclaredConstructor(captured, SynapheiaCellGeometry.Cell.class, SynapheiaManifest.Rule.class, int.class);
            source.setAccessible(true);
            emit = SynapheiaRepeatBakedModel.class.getDeclaredMethod("emitSourceOverlay", QuadEmitter.class, SynapheiaNeighbourCache.class,
                    Map.class, BlockState.class, BlockPos.class, overlay); emit.setAccessible(true);
            observe = SynapheiaRepeatBakedModel.class.getDeclaredMethod("observeOverlays", SynapheiaRepeatBakedModel.RenderCallState.class,
                    BlockState.class, MutableQuadView.class, List.class, boolean.class, TextureAtlasSprite.class,
                    SynapheiaManifest.Rule.class, BlockPos.class); observe.setAccessible(true);
            repeat = SynapheiaRepeatBakedModel.class.getDeclaredMethod("applySingleCellRepeat", MutableQuadView.class,
                    SynapheiaManifest.Rule.class, BlockState.class, BlockPos.class, SynapheiaCellGeometry.Cell.class, Direction.class);
            repeat.setAccessible(true);
        }
    }
    private static Field field(Class<?> type, String name) throws Exception { Field field = type.getDeclaredField(name); field.setAccessible(true); return field; }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
