package com.silencedc.mantahcorp.power;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A battery bank, whose lamps show how full it is, a distributor, which is lit while there is power, or a solar panel. */
public class PowerNodeBlock extends Block implements PowerPart {
    public static final int FULL = 3;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, FULL);

    private final DeviceRecord.Type type;
    private final VoxelShape shape;

    /** Its height is in pixels. */
    public PowerNodeBlock(DeviceRecord.Type type, int height, Properties properties) {
        super(properties);
        this.type = type;
        this.shape = Block.box(0, 0, 0, 16, height, 16);
        registerDefaultState(stateDefinition.any().setValue(CHARGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide && !oldState.is(this) && !moved) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().add(type, level, pos, ""));
            PowerPart.changed(level);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide && !newState.is(this) && !moved) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().remove(level, pos));
            PowerPart.changed(level);
        }
    }
}
