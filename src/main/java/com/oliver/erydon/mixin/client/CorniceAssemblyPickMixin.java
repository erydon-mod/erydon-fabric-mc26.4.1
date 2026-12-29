package com.oliver.erydon.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oliver.erydon.block.CorniceAssemblyBlock;
import com.oliver.erydon.client.ErydonBlockPick;
import com.oliver.erydon.client.ErydonPropertyPickGesture;
import com.oliver.erydon.item.PickedBlockProperties;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
public abstract class CorniceAssemblyPickMixin {
    // Vanilla now delegates ordinary picks to the server. Only intercept creative
    // family picks that require decomposition or the explicit copy gesture.
    @WrapOperation(method = "pickBlockOrEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handlePickItemFromBlock(Lnet/minecraft/core/BlockPos;Z)V"))
    private void erydon$pickOriginalPart(MultiPlayerGameMode gameMode, BlockPos pos, boolean includeData,
                                          Operation<Void> original) {
        Minecraft client = (Minecraft) (Object) this;
        if (client.level != null && client.player != null && client.player.isCreative()) {
            BlockState state = client.level.getBlockState(pos);
            boolean copy = ErydonPropertyPickGesture.isCopying();
            if (PickedBlockProperties.owns(state) && (copy || state.getBlock() instanceof CorniceAssemblyBlock)) {
                ItemStack stack = ErydonBlockPick.pick(client.level, pos, state, copy);
                if (stack.isEmpty()) return;
                var inventory = client.player.getInventory();
                inventory.addAndPickItem(stack);
                gameMode.handleCreativeModeItemAdd(stack, 36 + inventory.getSelectedSlot());
                return;
            }
        }
        original.call(gameMode, pos, includeData);
    }
}
