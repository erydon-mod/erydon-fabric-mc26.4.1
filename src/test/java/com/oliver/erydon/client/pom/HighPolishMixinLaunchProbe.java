package com.oliver.erydon.client.pom;

import com.oliver.erydon.mixin.client.compat.iris.HighPolishIdMapAccessor;
import com.oliver.erydon.ErydonConfig;
import com.oliver.erydon.HighPolishSettings;
import com.oliver.erydon.block.CoverBlock;
import com.oliver.erydon.block.CeilingBlock;
import com.oliver.erydon.client.ErydonHighPolish;
import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.config.IrisConfig;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.irisshaders.iris.vertices.sodium.terrain.XHFPTerrainVertex;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.parameters.AlphaCutoffParameter;
import org.lwjgl.system.MemoryUtil;

import java.lang.reflect.Modifier;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Test-only Fabric entry point: applies real mixins, then exits before opening Minecraft. */
public final class HighPolishMixinLaunchProbe implements PreLaunchEntrypoint {
    @Override public void onPreLaunch() {
        try {
            verifyCoverClassification();
            Class<?> resources = Class.forName("net.minecraft.server.packs.resources.MultiPackResourceManager");
            var handler = Arrays.stream(resources.getDeclaredMethods())
                    .filter(m -> m.getName().contains("stoneFinishLabels")).findFirst().orElseThrow();
            require(Modifier.isStatic(handler.getModifiers()), "Constructor HEAD handler must be static");
            try (var manager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, List.of())) {
                require(manager.listPacks().anyMatch(p -> p.packId().equals("erydon:stone_finish_labels")),
                        "Stone-finish labels were not installed");
            }

            // Exercise the package-private Iris constructor through the real Mixin factory.
            var emptyShader = Files.createDirectories(Path.of("empty-shader"));
            var ids = HighPolishIdMapAccessor.erydon$create(emptyShader, null, List.of());
            require(ids != null, "Iris ID-map constructor invoker failed");
            Class.forName("net.irisshaders.iris.shaderpack.ShaderPack");
            Class.forName("net.irisshaders.iris.shaderpack.programs.ProgramSet");
            Class.forName("net.irisshaders.iris.shaderpack.materialmap.BlockMaterialMapping");
            Class<?> blockItem = Class.forName("net.minecraft.world.item.BlockItem", false, getClass().getClassLoader());
            require(Arrays.stream(blockItem.getDeclaredMethods())
                            .anyMatch(m -> m.getName().contains("preserveLayerPlacement")),
                    "Layer placement mixin did not apply to BlockItem");
            var transformed = new ClassNode();
            new ClassReader(Files.readAllBytes(Path.of(".mixin.out/class/net/irisshaders/iris/shaderpack/ShaderPack.class")))
                    .accept(transformed, 0);
            var constructor = transformed.methods.stream().filter(m -> m.name.equals("<init>")
                    && m.desc.contains("Ljava/util/Map;")).findFirst().orElseThrow();
            int check = -1, program = -1, reuse = -1, rawMapAllocations = 0;
            int optionsAssigned = -1, modeCapture = -1;
            for (int i = 0; i < constructor.instructions.size(); i++) {
                var instruction = constructor.instructions.get(i);
                if (instruction instanceof MethodInsnNode call) {
                    if (call.name.contains("checkIdsBeforePrograms")) check = i;
                    if (call.name.contains("reuseCheckedIds")) reuse = i;
                    if (call.name.contains("captureActiveResourcePackMode")) modeCapture = i;
                }
                if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                        && field.name.equals("shaderPackOptions")) optionsAssigned = i;
                if (instruction.getOpcode() == Opcodes.RETURN)
                    require(modeCapture > optionsAssigned && optionsAssigned >= 0,
                            "New ShaderPack must publish its own parsed RP_MODE at every constructor return");
                if (instruction instanceof TypeInsnNode allocation && allocation.getOpcode() == Opcodes.NEW) {
                    if (allocation.desc.endsWith("/ProgramSet")) program = i;
                    if (allocation.desc.endsWith("/IdMap")) rawMapAllocations++;
                }
            }
            require(check >= 0 && check < program && program < reuse,
                    "Real Iris constructor must check IDs before base shaders, then reuse that map");
            require(rawMapAllocations == 0, "Iris must not parse the ID map a second time");
            verifyMetalPreflightOrdering();
            verifySamplerProfilesAndGlassOptions(emptyShader);
            ColumnMeshNormalLaunchChecks.run();
            System.out.println("ERYDON_HIGH_POLISH_MIXIN_PROBE_OK: cover Matte/Gloss classification and lit vertex transport verified; resources installed; ID preflight precedes base programs; parsed map reused; metal preflight precedes every source read; metal sampler profile gate executed; multiface placement hook applied; native Iris terrain fallback confirmed.");
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static void verifyCoverClassification() throws Exception {
        // Capture the same restart-bound settings as production, with every optional control off.
        // Replace only the in-memory snapshot: never write or load a player's config.
        var settingsField = ErydonConfig.class.getDeclaredField("clientSettings");
        settingsField.setAccessible(true);
        var previous = (ErydonConfig.ClientSnapshot) settingsField.get(null);
        settingsField.set(null, new ErydonConfig.ClientSnapshot(previous.tooltipsEnabled(), previous.tooltipDelayMs(),
                new HighPolishSettings(false, false, false, Map.of())));
        try {
            require(!ErydonHighPolish.activeSettings().enabled() && !ErydonHighPolish.activeSettings().glazing()
                            && !ErydonHighPolish.activeSettings().twoWay(), "Probe must capture all optional polish controls off");
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
            var covers = new ArrayList<CoverBlock>();
            for (String finish : List.of("white", "black", "bronze", "silver")) {
                covers.add(registerProbeBlock("erydon", "cover_" + finish,
                        properties -> new CoverBlock(properties.noOcclusion()
                                .lightLevel(CoverBlock::luminance))));
            }
            var foreignCover = registerProbeBlock("cover_probe", "cover_silver",
                    properties -> new CoverBlock(properties.noOcclusion()
                            .lightLevel(CoverBlock::luminance)));
            var misleadingName = registerProbeBlock("erydon", "cover_probe_foreign",
                    Block::new);
            var ceilings = new ArrayList<CeilingBlock>();
            for (String style : List.of("georgian", "modern", "byzantine")) {
                for (String stone : List.of("", "glacium_")) {
                    for (String inset : List.of("white", "black")) {
                        ceilings.add(registerProbeBlock("erydon", stone + "ceiling_coffered_" + style + "_" + inset + "_small",
                        properties -> new CeilingBlock(properties.noOcclusion()
                                .lightLevel(CeilingBlock::luminance))));
                    }
                }
            }
            var states = new ArrayList<BlockState>();
            for (var cover : covers) states.addAll(cover.getStateDefinition().getPossibleStates());
            states.addAll(foreignCover.getStateDefinition().getPossibleStates());
            states.addAll(misleadingName.getStateDefinition().getPossibleStates());
            for (var ceiling : ceilings) states.addAll(ceiling.getStateDefinition().getPossibleStates());
            states.add(Blocks.GLASS.defaultBlockState());
            states.add(Blocks.STONE.defaultBlockState());
            Class<?> mapping = Class.forName("net.irisshaders.iris.shaderpack.materialmap.BlockMaterialMapping");
            Method handler = Arrays.stream(mapping.getDeclaredMethods())
                    .filter(method -> method.getName().contains("assignOpaquePolish")).findFirst().orElseThrow();
            require(Modifier.isStatic(handler.getModifiers()), "Actual woven material-map handler must be static");
            handler.setAccessible(true);
            var baseline = new Object2IntOpenHashMap<BlockState>();
            baseline.defaultReturnValue(-1);
            for (int i = 0; i < states.size(); i++) baseline.put(states.get(i), 700 + i % 37);

            prepareCoverShader(HighPolishShaderAdapter.Profile.COMPLEMENTARY, -1);
            require(HighPolishShaderAdapter.ready(), "Supported source fixtures must complete real shader preparation");
            var classified = new Object2IntOpenHashMap<BlockState>(baseline);
            invokeMaterialHandler(handler, classified);
            int gloss = 0, litGloss = 0, matte = 0, litMatte = 0;
            for (BlockState state : states) {
                var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                boolean cover = covers.contains(state.getBlock());
                boolean coverGloss = cover
                        && state.getValue(CoverBlock.FINISH) == CoverBlock.CoverFinish.GLOSS;
                int expected = coverGloss ? switch (id.getPath()) {
                    case "cover_bronze" -> 12065;
                    case "cover_silver" -> 12061;
                    default -> 12059;
                } : cover ? 12063 : baseline.getInt(state);
                // The ceiling inset is selected by its Gloss sprite, not by replacing the
                // entire block's material. The stone frame retains its existing Honed ID
                // with master polish off; lit states retain the shader's original ID.
                if (state.getBlock() instanceof CeilingBlock && id.getPath().startsWith("glacium_")
                        && state.getLightEmission() == 0) expected = 12033;
                require(classified.getInt(state) == expected, "Wrong actual shader classification: " + state);
                if (cover) {
                    if (coverGloss) gloss++; else matte++;
                    int light = switch (((net.minecraft.util.StringRepresentable)
                            state.getValue(CoverBlock.LIGHT)).getSerializedName()) {
                        case "off" -> 0;
                        case "low" -> 13;
                        case "bright" -> 15;
                        default -> throw new AssertionError("Unexpected Cover light state: " + state);
                    };
                    require(state.getLightEmission() == light && CoverBlock.luminance(state) == light,
                            "Classification changed Cover light level: " + state);
                    require((expected & 1) == 1, "Paper-thin covers must retain partial-block voxel lighting");
                    if (light > 0) {
                        if (coverGloss) litGloss++; else litMatte++;
                    }
                }
                if (state.getBlock() instanceof CeilingBlock) {
                    require(classified.getInt(state) != 12059 && classified.getInt(state) != 12061
                                    && classified.getInt(state) != 12063 && classified.getInt(state) != 12065,
                            "Gloss ceiling inset must not overwrite its stone frame's material ID");
                    require(state.getLightEmission() == CeilingBlock.luminance(state),
                            "Classification changed ceiling luminance: " + state);
                }
            }
            require(gloss == 4608 && litGloss == 3072 && matte == 4608 && litMatte == 3072,
                    "Every attachment/size/extension/light/water Cover combination must be checked");
            for (int material : List.of(12059, 12061, 12063, 12065)) {
                for (int light : List.of(0, 13, 15)) verifyCoverLightTransport(material, light);
            }
            verifyZeroMaximumLightClassification(handler, baseline, states);
            for (var profile : HighPolishShaderAdapter.Profile.values()) {
                if (profile == HighPolishShaderAdapter.Profile.COMPLEMENTARY) continue;
                prepareCoverShader(profile, -1);
                var skipped = new Object2IntOpenHashMap<BlockState>(baseline);
                invokeMaterialHandler(handler, skipped);
                require(skipped.equals(baseline), "Unsupported shader changed cover material states: " + profile);
            }
            for (int material : List.of(12059, 12061, 12063, 12065)) {
                prepareCoverShader(HighPolishShaderAdapter.Profile.COMPLEMENTARY, material);
                var skipped = new Object2IntOpenHashMap<BlockState>(baseline);
                invokeMaterialHandler(handler, skipped);
                require(skipped.equals(baseline), "Preflight collision changed existing material states: " + material);
                prepareCoverShader(HighPolishShaderAdapter.Profile.COMPLEMENTARY, -1);
                skipped.put(Blocks.STONE.defaultBlockState(), material);
                var collisionBaseline = new Object2IntOpenHashMap<BlockState>(skipped);
                invokeMaterialHandler(handler, skipped);
                require(skipped.equals(collisionBaseline), "Mapping collision must leave the entire map unchanged");
            }
            HighPolishShaderAdapter.beginShaderLoad(HighPolishShaderAdapter.Profile.COMPLEMENTARY, true);
            var incomplete = new Object2IntOpenHashMap<BlockState>(baseline);
            invokeMaterialHandler(handler, incomplete);
            require(incomplete.equals(baseline), "Incomplete shader preparation must preserve existing materials");
            for (String program : List.of("gbuffers_terrain", "deferred1", "gbuffers_water")) {
                prepareCoverShader(HighPolishShaderAdapter.Profile.COMPLEMENTARY, -1);
                HighPolishShaderAdapter.adaptFragment(program, "missing required shader anchors");
                require(!HighPolishShaderAdapter.ready(), "Missing required sources must fail closed: " + program);
                var skipped = new Object2IntOpenHashMap<BlockState>(baseline);
                invokeMaterialHandler(handler, skipped);
                require(skipped.equals(baseline), "Missing shader sources changed existing materials: " + program);
            }
            System.out.println("ERYDON_COVER_GLOSS_CLASSIFICATION_OK gloss=" + gloss + " lit=" + litGloss
                    + " matte=" + matte + " litMatte=" + litMatte
                    + " states=" + states.size() + " optionalSettings=off nativeLightEncodings=12");
        } finally {
            settingsField.set(null, previous);
            HighPolishShaderAdapter.beginShaderLoad(HighPolishShaderAdapter.Profile.UNSUPPORTED, false);
        }
    }

    private static <T extends Block> T registerProbeBlock(String namespace, String path, java.util.function.Function<BlockBehaviour.Properties, T> factory) {
        Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
        require(!BuiltInRegistries.BLOCK.containsKey(id), "Probe unexpectedly overlaps a pre-existing block: " + id);
        var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK, id);
        return Registry.register(BuiltInRegistries.BLOCK, id,
                factory.apply(BlockBehaviour.Properties.ofFullCopy(Blocks.CONCRETE.white()).setId(key)));
    }

    private static void verifyZeroMaximumLightClassification(Method handler,
            Object2IntMap<BlockState> baseline, List<BlockState> states) throws Exception {
        var previous = ErydonConfig.serverSettings();
        boolean mirrored = ErydonConfig.hasServerSettingsMirror();
        boolean editable = ErydonConfig.canEditServerSettings();
        try {
            ErydonConfig.installServerSettingsMirror(previous.withCofferedCeilingLightLevel(0), false);
            prepareCoverShader(HighPolishShaderAdapter.Profile.COMPLEMENTARY, -1);
            var classifiedAtZero = new Object2IntOpenHashMap<BlockState>(baseline);
            invokeMaterialHandler(handler, classifiedAtZero);
            int checked = 0;
            for (BlockState state : states) {
                if (!(state.getBlock() instanceof CeilingBlock)
                        || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().startsWith("glacium_")) continue;
                boolean enabled = state.getValue(CeilingBlock.LIGHT) != CeilingBlock.CeilingLight.NONE;
                int expected = enabled ? baseline.getInt(state) : HighPolishShaderAdapter.HONED_SHAPE_ID;
                require(state.getLightEmission() == 0, "Zero maximum fixture must emit no light");
                require(classifiedAtZero.getInt(state) == expected,
                        "Configured zero discarded the saved light mode from the Iris material map: " + state);
                checked++;
            }
            // Keep the same map: a brightness edit must work without another shader reload.
            ErydonConfig.installServerSettingsMirror(previous.withCofferedCeilingLightLevel(15), false);
            for (BlockState state : states) {
                if (!(state.getBlock() instanceof CeilingBlock)
                        || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().startsWith("glacium_")) continue;
                boolean enabled = state.getValue(CeilingBlock.LIGHT) != CeilingBlock.CeilingLight.NONE;
                require((state.getLightEmission() > 0) == enabled,
                        "Already-created ceiling state did not follow the brighter preference");
                require(classifiedAtZero.getInt(state) == (enabled ? baseline.getInt(state)
                                : HighPolishShaderAdapter.HONED_SHAPE_ID),
                        "Existing light material map needs a shader reload after a brightness edit");
            }
            require(checked > 0, "No shared stone ceiling modes were checked");
            System.out.println("ERYDON_ZERO_MAXIMUM_SHADER_CLASSIFICATION_OK states=" + checked + " shaderReloads=0");
        } finally {
            if (mirrored) ErydonConfig.installServerSettingsMirror(previous, editable);
            else ErydonConfig.clearServerSettingsMirror();
        }
    }

    private static void invokeMaterialHandler(Method handler, Object2IntMap<BlockState> map) throws Exception {
        handler.invoke(null, new CallbackInfoReturnable<>("createBlockStateIdMap", false, map));
    }

    private static void prepareCoverShader(HighPolishShaderAdapter.Profile profile, int collision) {
        HighPolishShaderAdapter.beginShaderLoad(profile, true, false);
        HighPolishShaderAdapter.acceptMaterialIds(id -> id == collision);
        HighPolishShaderAdapter.adaptFragment("gbuffers_terrain", """
                normalMap = ReadNormal(vTexCoord.st);
                normalM = normalMap.rgb;
                vec4 specularMap = texture2D(specular, texCoordM);
                emission = GetCustomEmission(specularMap, texCoordM);
                float smoothnessM = pow2(specularMap.r);
                if (specularMap.g < OSIEBCA * 229.1) {
                    materialMask = specularMap.g * OSIEBCA * 214.0;
                } else {
                    materialMask = specularMap.g - OSIEBCA * 15.0;
                }
                """);
        HighPolishShaderAdapter.adaptFragment("deferred1", "fresnelM = fresnelM * sqrt1(smoothnessD) - dither * 0.01;");
        HighPolishShaderAdapter.adaptFragment("gbuffers_water",
                "emission = GetCustomEmission(specularMap, texCoordM);\nreflectMult = smoothnessD;");
    }

    private static void verifyCoverLightTransport(int materialId, int lightLevel) {
        var writer = new XHFPTerrainVertex(20, 24, 28, 32, 36);
        var vertices = ChunkVertexEncoder.Vertex.uninitializedQuad();
        for (int i = 0; i < vertices.length; i++) {
            ((net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension) (Object) vertices[i])
                    .iris$setData((byte) lightLevel, (byte) 0, 701, 0, 0, 0);
            vertices[i].x = i >= 2 ? 1 : 0;
            vertices[i].y = .5F;
            vertices[i].z = i == 1 || i == 2 ? 1 : 0;
            vertices[i].u = .25F;
            vertices[i].v = .5F;
            vertices[i].color = 0xffd0c0b0;
            vertices[i].light = 0x00f00000 | lightLevel << 4;
        }
        var material = new Material(null, AlphaCutoffParameter.HALF, true);
        long memory = MemoryUtil.nmemAlloc(144);
        require(memory != 0, "Cover light probe allocation failed");
        try {
            writer.write(memory, material.bits(), vertices, 3);
            byte[] baseline = new byte[144];
            for (int i = 0; i < baseline.length; i++) baseline[i] = MemoryUtil.memGetByte(memory + i);
            for (var vertex : vertices) {
                ((net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension) (Object) vertex)
                        .iris$setData((byte) lightLevel, (byte) 0, materialId, 0, 0, 0);
            }
            writer.write(memory, material.bits(), vertices, 3);
            for (int vertex = 0; vertex < 4; vertex++) {
                require((MemoryUtil.memGetInt(memory + vertex * 36L + 20) >>> 1) - 1 == materialId,
                        "Real Iris encoder lost the Cover material ID");
                require(MemoryUtil.memGetByte(memory + vertex * 36L + 35) == lightLevel,
                        "Real Iris encoder lost Cover's luminance byte");
            }
            boolean materialChanged = false;
            for (int i = 0; i < baseline.length; i++) {
                if (i % 36 == 20 || i % 36 == 21) {
                    materialChanged |= MemoryUtil.memGetByte(memory + i) != baseline[i];
                } else {
                    require(MemoryUtil.memGetByte(memory + i) == baseline[i],
                            "Cover material changed light/geometry vertex byte " + i + " for light=" + lightLevel);
                }
            }
            require(materialChanged && ((net.irisshaders.iris.vertices.sodium.terrain.ChunkVertexExtension) (Object) vertices[0]).getBlockEmission() == lightLevel,
                    "Cover classification must change only its material ID and retain native luminance transport");
        } finally {
            MemoryUtil.nmemFree(memory);
        }
    }

    private static void verifyMetalPreflightOrdering() throws Exception {
        var transformed = new ClassNode();
        new ClassReader(Files.readAllBytes(Path.of(".mixin.out/class/net/irisshaders/iris/shaderpack/programs/ProgramSet.class")))
                .accept(transformed, 0);
        var constructor = transformed.methods.stream().filter(method -> method.name.equals("<init>"))
                .findFirst().orElseThrow();
        int initialized = -1, preflight = -1, firstRead = Integer.MAX_VALUE, firstSubmit = Integer.MAX_VALUE;
        for (int i = 0; i < constructor.instructions.size(); i++) {
            var instruction = constructor.instructions.get(i);
            if (instruction instanceof MethodInsnNode call) {
                if (call.owner.equals("java/lang/Object") && call.name.equals("<init>")) initialized = i;
                if (call.name.contains("preflightMetalPrograms")) preflight = i;
                if (call.name.startsWith("read") && call.owner.equals(transformed.name)) firstRead = Math.min(firstRead, i);
                // Iris 1.8 submits per-program source reads to a worker pool.
                if (call.owner.equals("java/util/concurrent/ExecutorService") && call.name.equals("submit"))
                    firstSubmit = Math.min(firstSubmit, i);
            }
        }
        require(initialized >= 0 && initialized < preflight && preflight < firstRead && firstRead < Integer.MAX_VALUE
                        && preflight < firstSubmit && firstSubmit < Integer.MAX_VALUE,
                "Real ProgramSet constructor must initialize this, then preflight before any shader source read");
        var handler = transformed.methods.stream().filter(method -> method.name.contains("preflightMetalPrograms"))
                .findFirst().orElseThrow();
        require((handler.access & Opcodes.ACC_STATIC) == 0, "Metal eligibility must belong to this ProgramSet");
        int transform = -1, accepted = -1;
        for (int i = 0; i < handler.instructions.size(); i++) {
            var instruction = handler.instructions.get(i);
            if (instruction instanceof MethodInsnNode call && call.owner.endsWith("/MetallicShaderAdapter")
                    && call.name.equals("adapt")) transform = i;
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                    && field.name.contains("metalEligible")) accepted = i;
        }
        require(transform >= 0 && accepted > transform,
                "Woven preflight must transform and validate all required sources before accepting metal eligibility");
        int polishPreflight = -1, polishAccepted = -1;
        for (int i = 0; i < handler.instructions.size(); i++) {
            var instruction = handler.instructions.get(i);
            if (instruction instanceof MethodInsnNode call && call.owner.endsWith("/HighPolishShaderAdapter")
                    && call.name.equals("preflight")) polishPreflight = i;
            if (instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.PUTFIELD
                    && field.name.contains("highPolishEligible")) polishAccepted = i;
        }
        require(polishPreflight >= 0 && polishAccepted > polishPreflight && transform > polishAccepted,
                "Woven reflection preflight must accept all three stages before metal preflight or program writes");
        require(transformed.methods.stream().anyMatch(method -> method.name.equals("erydon$isHighPolishEligible")),
                "Per-dimension reflection eligibility accessor must be woven into Iris");
    }

    private static void verifySamplerProfilesAndGlassOptions(Path emptyShader) throws Exception {
        // Pre-launch has not run Iris's initializer. Supply defaults in memory only: no load, save or graphics.
        var configField = Iris.class.getDeclaredField("irisConfig");
        configField.setAccessible(true);
        Object previousConfig = configField.get(null);
        try {
            configField.set(null, new IrisConfig(Path.of("unused-probe-iris.properties"), Path.of("unused-excluded-dimensions.json")));
            ShaderPackOptions options = new ShaderPackOptions(new IncludeGraph(emptyShader, ImmutableList.of(), false), Map.of(), new java.util.Properties(), "test");
            var handler = Arrays.stream(ShaderProperties.class.getDeclaredMethods())
                    .filter(method -> method.getName().contains("registerCuPomSamplerDirectly")).findFirst().orElseThrow();
            handler.setAccessible(true);
            for (HighPolishShaderAdapter.Profile profile : HighPolishShaderAdapter.Profile.values()) {
                // The real constructor establishes the unsupported/empty source baseline without graphics startup.
                ShaderProperties properties = new ShaderProperties("# empty probe shader\n", options, List.of());
                require(!properties.getIrisCustomTextures().containsKey("erydonMetalLookup"),
                        "Unrecognised shader properties must not add the metal sampler");
                HighPolishShaderAdapter.beginShaderLoad(profile, true);
                handler.invoke(properties, "# empty probe shader\n", options, List.of(), new CallbackInfo("<init>", false));
                require(properties.getIrisCustomTextures().containsKey("erydonMetalLookup")
                                == (profile == HighPolishShaderAdapter.Profile.COMPLEMENTARY),
                        "Metal sampler must be registered only for supported Complementary profiles: " + profile);
                require(!properties.getIrisCustomTextures().containsKey("erydonCtmPomLookup"),
                        "Metal material sampling must not enable the independent CTM-POM bridge");
            }
            // IncludeGraph reads the active debug options while opening the fixture.
            verifyGlassOptionModeCapture(emptyShader);
        } finally {
            configField.set(null, previousConfig);
            HighPolishShaderAdapter.beginShaderLoad(HighPolishShaderAdapter.Profile.UNSUPPORTED, false);
        }
    }

    private static void verifyGlassOptionModeCapture(Path emptyShader) throws Exception {
        var optionRoot = Files.createDirectories(emptyShader.resolve("glass-mode-options"));
        Files.writeString(optionRoot.resolve("gbuffers_terrain.fsh"),
                "#define RP_MODE 3 // [0 1 2 3]\nvoid main() { int resourceMode = RP_MODE; }\n");
        var graph = new IncludeGraph(optionRoot, ImmutableList.of(
                net.irisshaders.iris.shaderpack.include.AbsolutePackPath.fromAbsolutePath("/gbuffers_terrain.fsh")), false);
        var defaults = new ShaderPackOptions(graph, Map.of(), new java.util.Properties(), "test");
        require("3".equals(HighPolishShaderOptions.resourcePackMode(defaults)),
                "Active shader defaults must be read when no RP_MODE override is saved");
        var unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafeField.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) unsafeField.get(null);
        var shaderClass = net.irisshaders.iris.shaderpack.ShaderPack.class;
        var owner = unsafe.allocateInstance(shaderClass);
        var oldOwner = unsafe.allocateInstance(shaderClass);
        var optionsField = shaderClass.getDeclaredField("shaderPackOptions");
        optionsField.setAccessible(true);
        optionsField.set(oldOwner, new ShaderPackOptions(graph, Map.of("RP_MODE", "0"), new java.util.Properties(), "test"));
        var currentPack = Iris.class.getDeclaredField("currentPack");
        currentPack.setAccessible(true);
        Object previousPack = currentPack.get(null);
        var handler = Arrays.stream(shaderClass.getDeclaredMethods())
                .filter(method -> method.getName().contains("captureActiveResourcePackMode")).findFirst().orElseThrow();
        handler.setAccessible(true);
        try {
            // Iris.currentPack still points at the old pack during construction of its replacement.
            currentPack.set(null, oldOwner);
            for (String mode : List.of("0", "3", "0")) {
                prepareCoverShader(HighPolishShaderAdapter.Profile.COMPLEMENTARY, -1);
                require(!HighPolishShaderAdapter.labPbrEnabled(), "New shader load retained stale labPBR mode");
                optionsField.set(owner, new ShaderPackOptions(graph, Map.of("RP_MODE", mode), new java.util.Properties(), "test"));
                handler.invoke(owner, optionRoot, Map.of("RP_MODE", mode), ImmutableList.of(), false, new CallbackInfo("<init>", false));
                require(HighPolishShaderAdapter.labPbrEnabled() == mode.equals("3"),
                        "Woven constructor hook used the old Iris pack or lost active RP_MODE=" + mode);
            }
            HighPolishShaderAdapter.beginShaderLoad(HighPolishShaderAdapter.Profile.UNSUPPORTED, true);
            optionsField.set(owner, defaults);
            handler.invoke(owner, optionRoot, Map.of(), ImmutableList.of(), false, new CallbackInfo("<init>", false));
            require(!HighPolishShaderAdapter.labPbrEnabled(), "Unsupported shader's RP_MODE enabled glass enhancement");
            require(HighPolishShaderOptions.resourcePackMode(new ShaderPackOptions(
                    new IncludeGraph(emptyShader, ImmutableList.of(), false), Map.of(), new java.util.Properties(), "test")) == null,
                    "Missing RP_MODE must remain explicitly unavailable");
            System.out.println("ERYDON_GLASS_LABPBR_CAPTURE_OK transitions=0-3-0 default=3 unsupported=native currentPack=old");
        } finally {
            currentPack.set(null, previousPack);
            HighPolishShaderAdapter.beginShaderLoad(HighPolishShaderAdapter.Profile.UNSUPPORTED, false);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

}
