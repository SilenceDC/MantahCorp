package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.WallDeviceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A large screen for a treatment bay, centered on the block it hangs on. A click changes its size. */
public class MonitorBlock extends WallDeviceBlock implements EntityBlock {
    public MonitorBlock(Properties properties) {
        super(DeviceRecord.Type.MONITOR, 16, 16, 2, properties);
    }

    /** Drawn by code, because block models end one block past their own. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MonitorBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof MonitorBlockEntity monitor) {
            if (FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                monitor.nextSize();
                serverPlayer.displayClientMessage(Component.translatable("message.mantahcorp.medical.monitor_size", monitor.width(), monitor.width() * 2 / 3), true);
            } else {
                ControlTool.tell(serverPlayer, "denied");
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
