package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Sits in the lowest corner of a connected door and tells clients what to draw. */
public class DoorBlockEntity extends BlockEntity {
    /** The part of the way in which the lock lets go, before the leaves move. */
    public static final float UNLOCKING = 0.25F;

    private int width = 1;
    private int height = 1;
    private boolean open;
    /** Whether the lamps are red. */
    private boolean locked;
    /** Client only: 0 is closed, 1 is open. Negative until the first update, which is shown at once. */
    private float progress = -1;
    private float oldProgress;

    public DoorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DOOR_ENTITY.get(), pos, state);
    }

    public DoorKind kind() {
        return getBlockState().getBlock() instanceof DoorBlock door ? door.kind() : DoorKind.DOOR;
    }

    public boolean alongX() {
        return getBlockState().getValue(DoorBlock.AXIS) == Direction.Axis.X;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean isLocked() {
        return locked;
    }

    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public void show(boolean open, boolean locked) {
        if (this.open == open && this.locked == locked) {
            return;
        }
        this.open = open;
        this.locked = locked;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    void animate() {
        oldProgress = progress;
        float step = 1F / kind().duration(width);
        progress = Mth.approach(progress, open ? 1 : 0, step);
    }

    public float progress(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, oldProgress, progress), 0, 1);
    }

    /** How far the leaves have slid, from 0 to 1. The lock lets go first. */
    public float apart(float partialTick) {
        float sliding = Mth.clamp((progress(partialTick) - UNLOCKING) / (1 - UNLOCKING), 0, 1);
        return sliding * sliding * (3 - 2 * sliding);
    }

    public boolean isMoving() {
        return progress > 0 && progress < 1;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        tag.putBoolean("Open", open);
        tag.putBoolean("Locked", locked);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        width = Math.max(1, tag.getInt("Width"));
        height = Math.max(1, tag.getInt("Height"));
        open = tag.getBoolean("Open");
        locked = tag.getBoolean("Locked");
        if (progress < 0) {
            progress = open ? 1 : 0;
            oldProgress = progress;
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
