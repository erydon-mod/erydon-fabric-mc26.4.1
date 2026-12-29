package com.oliver.erydon.mixin;

import com.oliver.erydon.block.AlcoveBlock;
import com.oliver.erydon.block.ArchRomanesqueBlock;
import com.oliver.erydon.block.CeilingBlock;
import com.oliver.erydon.block.ChimneyBlock;
import com.oliver.erydon.block.ColumnBlock;
import com.oliver.erydon.block.ColumnComponents;
import com.oliver.erydon.block.CoverBlock;
import com.oliver.erydon.block.CorniceAssemblyBlock;
import com.oliver.erydon.block.CorniceAssemblyDebugControls;
import com.oliver.erydon.block.DoubleCircularColumnBlock;
import com.oliver.erydon.block.EktabronBlock;
import com.oliver.erydon.block.EktabronDebugControls;
import com.oliver.erydon.block.LightBlock;
import com.oliver.erydon.block.LightPendantBlock;
import com.oliver.erydon.block.StairsSpiralLargeBlock;
import com.oliver.erydon.block.SurroundBlock;
import com.oliver.erydon.block.WindowArchBlock;
import com.oliver.erydon.block.WindowFrenchGeorgianBlock;
import com.oliver.erydon.block.WindowGothicBlock;
import com.oliver.erydon.compat.daedalon.CapitalDebugControls;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DebugStickItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

// The later-applied lower-priority HEAD injection runs before the older companion's handler.
@Mixin(value=DebugStickItem.class,priority=900)
public abstract class DebugStickItemMixin {
    @Inject(method="handleInteraction",at=@At("HEAD"),cancellable=true)
    private void erydon$companionCapitalControls(net.minecraft.server.level.ServerPlayer player,BlockState state,LevelAccessor world,
            BlockPos pos,boolean update,ItemStack stack,CallbackInfoReturnable<Boolean> callback) {
        if (state.getBlock() instanceof EktabronBlock && world instanceof Level mutableWorld) {
            callback.setReturnValue(EktabronDebugControls.use(player, state, mutableWorld, pos, update, stack));
        } else if (state.getBlock() instanceof CorniceAssemblyBlock && world instanceof Level mutableWorld) {
            callback.setReturnValue(CorniceAssemblyDebugControls.use(player, mutableWorld, pos, update, stack));
        } else if(CapitalDebugControls.handles(state)) callback.setReturnValue(
                CapitalDebugControls.use(player,state,world,pos,update,stack));
        else if (update && state.getBlock() instanceof ColumnBlock column && ColumnComponents.turnsTogether(state)
                && player.canUseGameMasterBlocks()) {
            {
                String name = com.oliver.erydon.util.BlockStateTagHelper.debugProperty(stack, column);
                if (name.equals(ColumnBlock.CAPITAL_ORIENTATION.getName()) || name.equals(ColumnBlock.BASE_ORIENTATION.getName())) {
                    column.turnColumn(state, world, pos, player);
                    callback.setReturnValue(true);
                }
            }
        } else if (update && player.canUseGameMasterBlocks() && state.getBlock() instanceof ArchRomanesqueBlock arch
                && world instanceof Level mutableWorld) {
            if (ArchRomanesqueBlock.WIDTH.getName().equals(com.oliver.erydon.util.BlockStateTagHelper.debugProperty(stack, arch))) {
                int width = arch.cycleDebugWidth(mutableWorld, pos, player.isSecondaryUseActive());
                player.sendOverlayMessage(Component.translatable("item.minecraft.debug_stick.update", "width", Integer.toString(width)));
                callback.setReturnValue(true);
            }
        }
    }

    @Redirect(method = "handleInteraction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/StateDefinition;getProperties()Ljava/util/Collection;"))
    private Collection<Property<?>> erydon$visibleProperties(StateDefinition<?, ?> manager,
            net.minecraft.server.level.ServerPlayer player, BlockState state, LevelAccessor world, BlockPos pos, boolean update, ItemStack stack) {
        Block block = state.getBlock();
        List<Property<?>> visible = manager.getProperties().stream()
                .filter(property -> !erydon$isHidden(block, property))
                .sorted(Comparator.comparingInt(property ->
                        (block instanceof WindowArchBlock || block instanceof WindowFrenchGeorgianBlock
                                || block instanceof WindowGothicBlock)
                                && property == WindowArchBlock.GLASS ? 0
                                : ((block instanceof WindowFrenchGeorgianBlock || block instanceof WindowGothicBlock)
                                && property == WindowFrenchGeorgianBlock.SILL_SIDE
                                || block instanceof WindowArchBlock && property == WindowArchBlock.SILL_ENABLED) ? 1 : 2))
                .toList();
        return visible;
    }

    @Redirect(method = "handleInteraction", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object erydon$visibleSelectedProperty(java.util.Map<?, ?> properties, Object key,
            net.minecraft.server.level.ServerPlayer player, BlockState state, LevelAccessor world, BlockPos pos, boolean update, ItemStack stack) {
        Property<?> selected = (Property<?>) properties.get(key);
        // Vanilla cycles by identity. Resolve stale selections by name before cycling.
        Property<?> property = selected == null ? null : state.getBlock().getStateDefinition().getProperty(selected.getName());
        return property != null && erydon$isHidden(state.getBlock(), property) ? null : property;
    }

    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "handleInteraction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), index = 2)
    private int erydon$pilasterUpdateFlags(BlockPos pos, BlockState edited, int flags) {
        return edited.getBlock() instanceof com.oliver.erydon.block.CircularPilasterBlock
                ? (flags & ~Block.UPDATE_KNOWN_SHAPE) | Block.UPDATE_ALL : flags;
    }

    private static boolean erydon$isHidden(Block block, Property<?> property) {
        if (block instanceof ColumnBlock && property == ColumnBlock.BASE_ORIENTATION
                && ColumnComponents.turnsTogether(block.defaultBlockState())) return true;
        if (block instanceof EktabronBlock) return true;
        if (block instanceof CeilingBlock) return property == CeilingBlock.UNUSED;
        if (block instanceof ArchRomanesqueBlock) {
            return property == ArchRomanesqueBlock.ARRANGEMENT || property == ArchRomanesqueBlock.REFLECTED;
        }
        if (block instanceof AlcoveBlock) return property == AlcoveBlock.PART;
        if (block instanceof CoverBlock) return property == CoverBlock.EXT;
        if (block instanceof LightBlock) return property == LightBlock.PART;
        if (block instanceof LightPendantBlock) return property == LightPendantBlock.PART;
        if (block instanceof ChimneyBlock) return property == ChimneyBlock.PART;
        if (block instanceof StairsSpiralLargeBlock) return property == StairsSpiralLargeBlock.PART;
        if (block instanceof DoubleCircularColumnBlock) {
            return property == DoubleCircularColumnBlock.X || property == DoubleCircularColumnBlock.Z;
        }
        if (block instanceof SurroundBlock) return property == SurroundBlock.SECTION;
        if (block instanceof WindowArchBlock) {
            return property == WindowArchBlock.PIECE || property == WindowArchBlock.SILL;
        }
        if (block instanceof WindowGothicBlock) return property == WindowGothicBlock.JOIN;
        if (block instanceof WindowFrenchGeorgianBlock) {
            return property == WindowFrenchGeorgianBlock.HINGE
                    || property == WindowFrenchGeorgianBlock.CORNER;
        }
        return false;
    }
}
