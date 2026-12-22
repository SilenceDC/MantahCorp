package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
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

import java.util.Locale;

/** A wall screen that controls one door or one elevator. */
public class ControlPanelBlock extends WallDeviceBlock {
    public enum Screen implements StringRepresentable {
        /** Controls nothing yet. */
        BLANK,
        SHUT, LOCKED, OPEN, ELEVATOR;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Screen> SCREEN = EnumProperty.create("screen", Screen.class);

    public ControlPanelBlock(Properties properties) {
        super(DeviceRecord.Type.PANEL, 10, 14, 2, properties);
        registerDefaultState(stateDefinition.any().setValue(SCREEN, Screen.BLANK));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SCREEN);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            FacilityEvents.facility().devices().press(serverPlayer, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
