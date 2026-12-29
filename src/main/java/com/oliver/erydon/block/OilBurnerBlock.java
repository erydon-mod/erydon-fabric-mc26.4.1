package com.oliver.erydon.block;

import com.oliver.erydon.ErydonConfig;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.level.BlockGetter;
import org.jetbrains.annotations.Nullable;

public final class OilBurnerBlock extends Block implements ConfigurableLuminance {

    public static final BooleanProperty OFFSET = BooleanProperty.create("offset");
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final FireVesselShapes CENTERED = FireVesselShapes.load("oil_burner");
    private static final FireVesselShapes[] OFFSET_SHAPES = offsetShapes();

    private static FireVesselShapes[] offsetShapes() {
        FireVesselShapes[] shapes = new FireVesselShapes[4];
        shapes[0] = FireVesselShapes.load("oil_burner_offset");
        for (int i = 1; i < shapes.length; i++) shapes[i] = shapes[i - 1].getClockWise();
        return shapes;
    }

    public OilBurnerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.getStateDefinition().any()
                .setValue(OFFSET, false)
                .setValue(FACING, Direction.NORTH));
    }

    public static int luminance(BlockState state) {
        return ErydonConfig.oilBurnerLightLevel();
    }

    @Override
    public int configuredLuminance(BlockState state) {
        return luminance(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OFFSET, FACING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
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
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return outlineShapeFor(state.getValue(OFFSET), state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return collisionShapeFor(state.getValue(OFFSET), state.getValue(FACING));
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state) {
        return Shapes.empty();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    static VoxelShape collisionShapeFor(boolean move, Direction facing) {
        return shapes(move, facing).body();
    }

    static VoxelShape outlineShapeFor(boolean move, Direction facing) {
        return shapes(move, facing).outline();
    }

    private static FireVesselShapes shapes(boolean move, Direction facing) {
        return move ? OFFSET_SHAPES[Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4)]
                : CENTERED;
    }
}
