package com.oliver.erydon.client.particle;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;

import java.lang.reflect.Field;

/** Calls the transformed ClientLevel without creating a window, world or graphics context. */
public final class BlockBreakParticlesLaunchChecks {
    private BlockBreakParticlesLaunchChecks() { }

    /** Run after Minecraft bootstrap, while the test registry is still writable. */
    public static void run() throws Exception {
        Field singleton = field(Minecraft.class, "instance");
        Object previous = singleton.get(null);
        try {
            Minecraft client = allocate(Minecraft.class);
            var models = allocate(ModelManager.class);
            var sprite = new TextureAtlasSprite(Identifier.withDefaultNamespace("blocks"),
                    net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.create(), 16, 16, 0, 0, 0) {};
            field(ModelManager.class, "blockStateModelSet").set(models, new BlockStateModelSet(java.util.Map.of(), null) {
                @Override public Material.Baked getParticleMaterial(BlockState state) {
                    return new Material.Baked(sprite, false);
                }
            });
            field(Minecraft.class, "modelManager").set(client, models);
            field(Minecraft.class, "blockColors").set(client, new BlockColors());
            singleton.set(null, client);
            // Pre-launch skips the shader reload that initializes Iris's per-block render layers.
            // Supply the ordinary no-shader map, leaving Iris's real particle mixin installed.
            if (FabricLoader.getInstance().isModLoaded("iris")) {
                Class<?> type = Class.forName("net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings");
                Object properties = type.getField("INSTANCE").get(null);
                if (type.getMethod("getBlockTypeIds").invoke(properties) == null) {
                    type.getMethod("setBlockTypeIds", java.util.Map.class).invoke(properties, java.util.Map.of());
                }
            }
            Counter manager = allocate(Counter.class);
            manager.world = allocate(ClientLevel.class);
            field(Minecraft.class, "particleEngine").set(client, manager);
            field(ClientLevel.class, "minecraft").set(manager.world, client);
            require(count(manager, Blocks.STONE.defaultBlockState()) == 64, "Vanilla stone debris changed");
            require(count(manager, fixture("unrelated", "cube", Shapes.block())) == 64,
                    "Other namespaces must retain vanilla debris");
            require(count(manager, fixture("erydon", "cube", Shapes.block())) == 16,
                    "Own namespace must reach the actual ClientLevel cap");
            int otherExpected = FabricLoader.getInstance().isModLoaded("daedalon") ? 16 : 64;
            require(count(manager, fixture("daedalon", "cube", Shapes.block())) == otherExpected,
                    "The other mod's independent mixin must compose without double emission");
            require(count(manager, fixture("erydon", "empty", Shapes.empty())) == 0,
                    "Empty outlines must stay empty");
            require(count(manager, Blocks.AIR.defaultBlockState()) == 0, "Air unexpectedly emitted debris");
            VoxelShape fragmented = Shapes.empty();
            for (int i = 0; i < 32; i++) {
                double x = (i % 4) / 4.0, y = (i / 4 % 4) / 4.0, z = (i / 16) / 2.0;
                fragmented = Shapes.or(fragmented,
                        Shapes.create(x, y, z, x + 0.1, y + 0.1, z + 0.1));
            }
            require(fragmented.toAabbs().size() > 16, "Fragmented regression fixture is trivial");
            require(count(manager, fixture("erydon", "fragmented", fragmented)) <= 16,
                    "Separate outline boxes multiplied the event budget");
            var archId = Identifier.fromNamespaceAndPath("erydon", "break_budget_probe_romanesque");
            var arch = Registry.register(BuiltInRegistries.BLOCK, archId,
                    new com.oliver.erydon.block.ArchRomanesqueBlock(Block.Properties.ofFullCopy(Blocks.STONE).setId(ResourceKey.create(Registries.BLOCK, archId)).dynamicShape()));
            int states = 0, maximumOldBoxes = 0;
            for (var arrangement : com.oliver.erydon.block.ArchRomanesqueBlock.Arrangement.values())
                for (var facing : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    BlockState state = arch.defaultBlockState()
                            .setValue(com.oliver.erydon.block.ArchRomanesqueBlock.ARRANGEMENT, arrangement)
                            .setValue(com.oliver.erydon.block.ArchRomanesqueBlock.FACING, facing);
                    VoxelShape shape = state.getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                    maximumOldBoxes = Math.max(maximumOldBoxes, shape.toAabbs().size());
                    int emitted = count(manager, state);
                    require(shape.isEmpty() ? emitted == 0 : emitted > 0 && emitted <= 16,
                            "Romanesque arch exceeded the break cap: " + state);
                    states++;
                }
            require(maximumOldBoxes > 16, "Romanesque regression must exercise fragmented geometry");
            System.out.println("ERYDON_ROMANESQUE_BREAK_PARTICLES_OK: " + states + " poses; old maximum outline boxes=" + maximumOldBoxes);
            System.out.println("ERYDON_BREAK_PARTICLES_OK: actual mixed-in ClientLevel; own blocks <=16; empty=0; vanilla/foreign=64; other mod loaded=" + FabricLoader.getInstance().isModLoaded("daedalon"));
        } finally {
            singleton.set(null, previous);
        }
    }

    private static BlockState fixture(String namespace, String name, VoxelShape shape) {
        var id = Identifier.fromNamespaceAndPath(namespace, "break_budget_probe_erydon_" + name);
        return Registry.register(BuiltInRegistries.BLOCK, id,
                new Block(Block.Properties.ofFullCopy(Blocks.STONE).setId(ResourceKey.create(Registries.BLOCK, id)).dynamicShape()) {
                    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
                        return shape;
                    }
                }).defaultBlockState();
    }

    private static int count(Counter manager, BlockState state) {
        manager.count = 0;
        manager.world.addDestroyBlockEffect(new BlockPos(10, 70, -30), state);
        return manager.count;
    }

    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }
    private static <T> T allocate(Class<T> type) throws Exception {
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); field.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
    }
    private static final class Counter extends ParticleEngine {
        ClientLevel world;
        int count;
        private Counter() { super(null, null); }
        @Override public void add(Particle particle) {
            require(particle instanceof TerrainParticle, "Break effect changed particle type");
            count++;
        }
    }
}
