package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.WallDeviceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A large screen for a treatment bay, around the block it hangs on. The builder's tool changes its size. */
public class MonitorBlock extends WallDeviceBlock implements EntityBlock {
    /** 0 is three blocks wide, and every step adds two. */
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 2);

    public MonitorBlock(Properties properties) {
        super(DeviceRecord.Type.MONITOR, 16, 16, 2, properties);
        registerDefaultState(stateDefinition.any().setValue(SIZE, 1));
    }

    /** In blocks. The height is two thirds of it. */
    public static int width(BlockState state) {
        return 3 + 2 * state.getValue(SIZE);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SIZE);
    }

    /** Drawn by its renderer, because a block model cannot be larger than three blocks. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MonitorBlockEntity(pos, state);
    }
}
