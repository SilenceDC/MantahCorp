package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The lowest corner of a screen, to the left for somebody who looks at it. It knows how large the screen is and what it shows. */
public class ScreenBlockEntity extends BlockEntity {
    private int width = 1;
    private int height = 1;
    private ScreenState state;
    private boolean powered = true;

    public ScreenBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModBlocks.SCREEN_ENTITY.get(), pos, blockState);
        state = ScreenState.fresh(pos.getX(), pos.getZ());
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public ScreenState state() {
        return state;
    }

    public Direction facing() {
        return getBlockState().getValue(ScreenBlock.FACING);
    }

    public boolean contains(BlockPos pos) {
        Direction right = ScreenBlock.right(facing());
        BlockPos off = pos.subtract(worldPosition);
        int along = off.getX() * right.getStepX() + off.getZ() * right.getStepZ();
        int out = off.getX() * facing().getStepX() + off.getZ() * facing().getStepZ();
        return out == 0 && along >= 0 && along < width && off.getY() >= 0 && off.getY() < height;
    }

    void become(int width, int height, ScreenState state) {
        if (this.width != width || this.height != height || !state.equals(this.state)) {
            this.width = width;
            this.height = height;
            this.state = state;
            send();
        }
    }

    /** A screen without power is dark and does not react. */
    public boolean isPowered() {
        return powered;
    }

    public void power(boolean powered) {
        if (this.powered != powered) {
            this.powered = powered;
            send();
        }
    }

    public void show(ScreenState now) {
        become(width, height, now);
    }

    private void send() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        tag.put("Shown", state.save());
        tag.putBoolean("Dark", !powered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        width = Math.clamp(tag.getInt("Width"), 1, ScreenShape.MOST);
        height = Math.clamp(tag.getInt("Height"), 1, ScreenShape.MOST);
        powered = !tag.getBoolean("Dark");
        if (tag.contains("Shown")) {
            state = ScreenState.load(tag.getCompound("Shown"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
