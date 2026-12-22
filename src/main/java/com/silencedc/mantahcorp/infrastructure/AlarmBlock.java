package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A warning light, or the emergency button. Both light up during a lockdown or an escape. */
public class AlarmBlock extends WallDeviceBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final boolean button;

    public AlarmBlock(boolean button, int width, int height, int depth, Properties properties) {
        super(DeviceRecord.Type.ALARM, width, height, depth, properties);
        this.button = button;
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!button) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            Facility facility = FacilityEvents.facility();
            facility.requestLockdown(serverPlayer, !facility.data().lockdown());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
