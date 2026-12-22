package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Part of the floor beside an elevator shaft. Every marker next to a shaft is a stop, level with the
 * marker, and robots wait on it. A marker renamed on an anvil gives the floor its name.
 */
public class FloorMarkerBlock extends Block {
    public FloorMarkerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide && !oldState.is(this)) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().add(DeviceRecord.Type.FLOOR, level, pos, ""));
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && stack.has(DataComponents.CUSTOM_NAME)) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().rename(level, pos, stack.getHoverName().getString()));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide && !newState.is(this)) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().remove(level, pos));
        }
    }
}
