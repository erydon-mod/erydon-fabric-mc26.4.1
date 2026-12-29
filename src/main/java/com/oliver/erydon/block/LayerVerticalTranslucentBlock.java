package com.oliver.erydon.block;

import com.oliver.erydon.util.BlockStateTagHelper;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

public class LayerVerticalTranslucentBlock extends Block implements StackableLayer {
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;               // 1..8
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    // SHAPES[FacingIndex][layers-1]
    private static final VoxelShape[][] SHAPES = new VoxelShape[4][8];

    static {
        for (int i = 1; i <= 8; i++) {
            int d = i * 2; // thickness in px (2..16)
            // NORTH: z 0..d
            SHAPES[idx(Direction.NORTH)][i-1] = Block.box(0, 0, 0, 16, 16, d);
            // SOUTH: z 16-d..16
            SHAPES[idx(Direction.SOUTH)][i-1] = Block.box(0, 0, 16 - d, 16, 16, 16);
            // WEST:  x 0..d
            SHAPES[idx(Direction.WEST)][i-1]  = Block.box(0, 0, 0, d, 16, 16);
            // EAST:  x 16-d..16
            SHAPES[idx(Direction.EAST)][i-1]  = Block.box(16 - d, 0, 0, 16, 16, 16);
        }
    }

    private static int idx(Direction d) {
        return switch (d) {
            case NORTH -> 0;
            case SOUTH -> 1;
            case WEST  -> 2;
            case EAST  -> 3;
            default    -> 0;
        };
    }

    public LayerVerticalTranslucentBlock(Properties properties) {
        super(properties.noOcclusion());
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(LAYERS, 1)
                .setValue(WATERLOGGED, false)
                .setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, WATERLOGGED, FACING);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[idx(state.getValue(FACING))][state.getValue(LAYERS) - 1];
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPES[idx(state.getValue(FACING))][state.getValue(LAYERS) - 1];
    }

    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        if (ctx.getPlayer() != null && ctx.getPlayer().isShiftKeyDown()) {
            return StackableLayer.canThickenClickedLayer(state, ctx);
        }
        ItemStack stack = ctx.getItemInHand();
        if (!stack.is(this.asItem())) return false;
        if (state.getValue(LAYERS) >= 8) return false;

        Direction side = ctx.getClickedFace();
        // We place with FACING = opposite(clicked side) for horizontal faces.
        if (side.getAxis().isHorizontal()) {
            return state.getValue(FACING) == side.getOpposite();
        } else {
            // Clicking top/bottom: qualify stacking using player's horizontal facing.
            Direction playerFacing = (ctx.getPlayer() != null) ? ctx.getPlayer().getDirection() : Direction.NORTH;
            return state.getValue(FACING) == playerFacing;
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        FluidState fluid = ctx.getLevel().getFluidState(pos);
        BlockState existing = ctx.getLevel().getBlockState(pos);

        // stacking onto same block
        if (existing.getBlock() == this) {
            if (!canBeReplaced(existing, ctx)) return null;
            int layers = Math.min(8, existing.getValue(LAYERS) + 1);
            return existing.setValue(LAYERS, layers);
        }

        Direction side = ctx.getClickedFace();
        // Paste onto the opposite face from the player when clicking a side.
        Direction facing = side.getAxis().isHorizontal()
                ? side.getOpposite()
                : (ctx.getPlayer() != null ? ctx.getPlayer().getDirection() : Direction.NORTH);

        BlockState placed = defaultBlockState()
                .setValue(FACING, facing)
                .setValue(LAYERS, 1)
                .setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
        return BlockStateTagHelper.applyBlockStateTag(placed, ctx.getItemInHand());
    }


    @Override
    public InteractionResult useItemOn(net.minecraft.world.item.ItemStack usedStack, BlockState state, Level world, BlockPos pos,
                              Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(this.asItem())) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (player.isShiftKeyDown() || hit.getDirection().getAxis() != Direction.Axis.Y) return InteractionResult.TRY_WITH_EMPTY_HAND;

        int current = state.getValue(LAYERS);
        if (current >= 8) return InteractionResult.TRY_WITH_EMPTY_HAND;

        BlockState newState = state.setValue(LAYERS, current + 1);
        world.setBlock(pos, newState, Block.UPDATE_ALL);
        if (!world.isClientSide()) {
            BlockSoundSet soundGroup = newState.getSounds(world);
            soundGroup.placeSound().ifPresent(event -> world.playSound(null, pos, event.value(), SoundSource.BLOCKS,
                    (soundGroup.volume() + 1.0F) / 2.0F,
                    soundGroup.pitch() * 0.8F));
        }
        if (!player.isCreative()) held.shrink(1);
        return InteractionResult.SUCCESS;
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource() : super.getFluidState(state);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader world,
                net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                BlockPos neighborPos, BlockState neighborState, net.minecraft.util.RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(world));
        }
        return super.updateShape(state, world, ticks, pos, dir, neighborPos, neighborState, random);
    }

    @Override
    public net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.MODEL;
    }

    @Override
    public boolean skipRendering(BlockState state, BlockState stateFrom, Direction direction) {
        // Diaphanes uses its own material and thickness checks on both sides of a join.
        if (stateFrom.getBlock() instanceof LayerVerticalTranslucentBlock
                && !(stateFrom.getBlock() instanceof DiaphanesBlock.Vertical)) {
            Direction facing = state.getValue(FACING);
            Direction facingFrom = stateFrom.getValue(FACING);

            if (facing == facingFrom) {
                return direction.getAxis() != facing.getAxis();
            }
        }
        return super.skipRendering(state, stateFrom, direction);
    }
}
