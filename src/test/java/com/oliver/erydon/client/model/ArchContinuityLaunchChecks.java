package com.oliver.erydon.client.model;

import com.oliver.erydon.block.ArchRomanesqueBlock;
import com.oliver.erydon.block.ArchLayerBlock;
import com.oliver.erydon.block.EktabronBlock;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Proxy;

/** Exercises Continuity's block-state callback and the narrow Synapheia ownership filter. */
public final class ArchContinuityLaunchChecks {
    private ArchContinuityLaunchChecks() {}

    public static void run() throws Exception {
        if (!FabricLoader.getInstance().isModLoaded("continuity")) return;
        var type = Class.forName("me.pepperbell.continuity.client.resource.ModelWrappingHandler");
        var wrap = type.getDeclaredMethod("lambda$init$3", boolean.class, boolean.class,
                BlockStateModel.class, ModelModifier.AfterBakeBlock.Context.class);
        wrap.setAccessible(true);
        BlockStateModel base = (BlockStateModel) Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[]{BlockStateModel.class}, (proxy, method, args) -> {
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == int.class) return 0;
                    throw new AssertionError("Unexpected model query: " + method.getName());
                });

        int arches = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block != Blocks.STONE && !(block instanceof ArchRomanesqueBlock || block instanceof EktabronBlock)) continue;
            BlockState state = block.defaultBlockState();
            var context = Proxy.newProxyInstance(type.getClassLoader(),
                    new Class<?>[]{ModelModifier.AfterBakeBlock.Context.class}, (proxy, method, args) -> {
                        if (method.getName().equals("state")) return state;
                        throw new AssertionError(method.getName());
                    });
            if (wrap.invoke(null, false, false, base, context) != base) throw new AssertionError("Disabled CTM changed " + state);
            Object wrapped = wrap.invoke(null, true, false, base, context);
            boolean owned = SynapheiaModelLoadingPlugin.ownsCtmModel(BlockModelId.of(state));
            if (owned ? wrapped != base : !wrapped.getClass().getName().endsWith(".CtmBlockStateModel")) {
                throw new AssertionError("Unexpected Continuity wrapping for " + state);
            }
            if (block != Blocks.STONE) arches++;
        }
        if (arches == 0) throw new AssertionError("Missing registered arches");
        System.out.println("ERYDON_ARCH_CONTINUITY_OK arches=" + arches + " foreignCtm=true");
    }
}
