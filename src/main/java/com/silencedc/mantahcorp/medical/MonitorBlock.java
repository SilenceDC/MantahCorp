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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A large screen for a treatment bay, around the block it hangs on. A click changes its size. */
public class MonitorBlock extends WallDeviceBlock implements EntityBlock {
    /** 0 is three blocks wide, and every step adds three. */
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 2);

    public MonitorBlock(Properties properties) {
        super(DeviceRecord.Type.MONITOR, 16, 16, 2, properties);
        registerDefaultState(stateDefinition.any().setValue(SIZE, 1));
    }

    /** In blocks. The height is two thirds of it. */
    public static int width(BlockState state) {
        return 3 + 3 * state.getValue(SIZE);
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
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                resize(serverPlayer, level, pos, state);
            } else {
                ControlTool.tell(serverPlayer, "denied");
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static void resize(ServerPlayer player, Level level, BlockPos pos, BlockState state) {
        BlockState now = state.cycle(SIZE);
        level.setBlockAndUpdate(pos, now);
        player.displayClientMessage(Component.translatable("message.mantahcorp.medical.monitor_size", width(now), width(now) * 2 / 3), true);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MonitorBlockEntity(pos, state);
    }
}
