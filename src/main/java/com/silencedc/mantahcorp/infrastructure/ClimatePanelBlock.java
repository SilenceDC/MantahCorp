package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.network.DomePayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A wall screen with the climate of the dome it is in, or of the nearest one if it hangs outside. */
public class ClimatePanelBlock extends WallDeviceBlock {
    private static final double REACH = 24;

    public ClimatePanelBlock(Properties properties) {
        super(null, 10, 14, 2, properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && !DomePayloads.offerClimate(serverPlayer, pos.getCenter(), REACH)) {
            DomePayloads.tell(serverPlayer, "none_near");
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
