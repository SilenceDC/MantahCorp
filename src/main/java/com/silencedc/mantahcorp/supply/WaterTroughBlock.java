package com.silencedc.mantahcorp.supply;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Always full, because it is connected to the water of the facility. */
public class WaterTroughBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 10, 16);

    public WaterTroughBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide && !oldState.is(this) && !moved) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().add(DeviceRecord.Type.TROUGH, level, pos, ""));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide && !newState.is(this) && !moved) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().remove(level, pos));
        }
    }
}
