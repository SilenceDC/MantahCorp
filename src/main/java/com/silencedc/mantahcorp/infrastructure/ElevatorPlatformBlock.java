package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The floor of an elevator car. Using it offers the floors, so even a bare platform needs no panel. */
public class ElevatorPlatformBlock extends Block {
    public ElevatorPlatformBlock(Properties properties) {
        super(properties);
    }

    /** A name tag names the elevator. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.NAME_TAG) || !stack.has(DataComponents.CUSTOM_NAME)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer serverPlayer && FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
            var elevators = FacilityEvents.facility().elevators();
            elevators.at(level, pos).ifPresent(elevator -> elevators.rename(elevator.id(), stack.getHoverName().getString()));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            var elevators = FacilityEvents.facility().elevators();
            elevators.at(level, pos).ifPresent(elevator -> elevators.offer(serverPlayer, elevator));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
