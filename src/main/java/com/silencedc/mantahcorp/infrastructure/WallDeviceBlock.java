package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Something flat on a wall. */
public abstract class WallDeviceBlock extends Block {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    /** Null if the facility does not have to know where it hangs. */
    @Nullable
    private final DeviceRecord.Type type;
    private final VoxelShape[] shapes = new VoxelShape[4];

    /** Width, height and depth in pixels. */
    protected WallDeviceBlock(@Nullable DeviceRecord.Type type, int width, int height, int depth, Properties properties) {
        super(properties);
        this.type = type;
        int side = (16 - width) / 2;
        int below = (16 - height) / 2;
        shapes[Direction.NORTH.get2DDataValue()] = Block.box(side, below, 16 - depth, 16 - side, 16 - below, 16);
        shapes[Direction.SOUTH.get2DDataValue()] = Block.box(side, below, 0, 16 - side, 16 - below, depth);
        shapes[Direction.WEST.get2DDataValue()] = Block.box(16 - depth, below, side, 16, 16 - below, 16 - side);
        shapes[Direction.EAST.get2DDataValue()] = Block.box(0, below, side, depth, 16 - below, 16 - side);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(FACING).get2DDataValue()];
    }

    /** Elevators carry devices along and update them, which is neither a new device nor a removal. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (type != null && !level.isClientSide && !oldState.is(this) && !moved) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().add(type, level, pos, ""));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (type != null && !level.isClientSide && !newState.is(this) && !moved) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().remove(level, pos));
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }
}
