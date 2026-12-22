package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.WallDeviceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A large screen for a treatment bay. It is three blocks wide and two high, around the block it hangs on. */
public class MonitorBlock extends WallDeviceBlock implements EntityBlock {
    public MonitorBlock(Properties properties) {
        super(DeviceRecord.Type.MONITOR, 16, 16, 2, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MonitorBlockEntity(pos, state);
    }
}
