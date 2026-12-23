package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.WallDeviceBlock;
import com.silencedc.mantahcorp.network.TabletPayloads;
import com.silencedc.mantahcorp.tablet.TabletSection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/** A terminal for laboratories. It opens the research database without a tablet. */
public class ResearchTerminalBlock extends WallDeviceBlock {
    public ResearchTerminalBlock(Properties properties) {
        super(null, 14, 12, 3, properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                PacketDistributor.sendToPlayer(serverPlayer, new TabletPayloads.OpenTablet(TabletSection.RESEARCH));
            } else {
                ControlTool.tell(serverPlayer, "denied");
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
