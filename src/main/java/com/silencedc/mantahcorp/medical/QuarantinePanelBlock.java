package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.WallDeviceBlock;
import com.silencedc.mantahcorp.network.TrackingPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/** Hangs at a quarantine area, shows whether somebody is in there, and opens the area on the tablet. */
public class QuarantinePanelBlock extends WallDeviceBlock {
    public enum Screen implements StringRepresentable {
        EMPTY, OCCUPIED,
        /** Everybody inside is well and may leave. */
        READY;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Screen> SCREEN = EnumProperty.create("screen", Screen.class);

    public QuarantinePanelBlock(Properties properties) {
        super(DeviceRecord.Type.QUARANTINE_PANEL, 14, 14, 2, properties);
        registerDefaultState(stateDefinition.any().setValue(SCREEN, Screen.EMPTY));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SCREEN);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            Facility facility = FacilityEvents.facility();
            ContainmentArea area = facility.medical().quarantineAt(level.dimension().location().toString(), pos).orElse(null);
            if (!facility.accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                ControlTool.tell(serverPlayer, "denied");
            } else if (area == null) {
                serverPlayer.displayClientMessage(Component.translatable("message.mantahcorp.medical.no_quarantine_here"), true);
            } else {
                PacketDistributor.sendToPlayer(serverPlayer, new TrackingPayloads.OpenArea(area.id()));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
