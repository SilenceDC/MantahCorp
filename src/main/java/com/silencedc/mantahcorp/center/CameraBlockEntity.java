package com.silencedc.mantahcorp.center;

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

/** Tells clients where the camera looks. Everything else is in its {@link CameraRecord}. */
public class CameraBlockEntity extends BlockEntity {
    private static final float QUICKNESS = 0.18F;

    private int yaw;
    private int pitch = 25;
    /** Client only: the head turns there, and does not jump. */
    private float shownYaw = Float.NaN;
    private float shownPitch;
    private long shownAt;

    public CameraBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.CAMERA_ENTITY.get(), pos, state);
        Direction facing = state.getValue(CameraBlock.FACING);
        yaw = facing.getAxis().isHorizontal() ? (int) facing.toYRot() : 0;
    }

    public void turn(int yaw, int pitch) {
        if (this.yaw != yaw || this.pitch != pitch) {
            this.yaw = yaw;
            this.pitch = pitch;
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** Called once per picture. */
    public void show(long gameTime) {
        if (Float.isNaN(shownYaw)) {
            shownYaw = yaw;
            shownPitch = pitch;
        } else if (gameTime != shownAt) {
            shownYaw += Mth.wrapDegrees(yaw - shownYaw) * QUICKNESS;
            shownPitch += (pitch - shownPitch) * QUICKNESS;
        }
        shownAt = gameTime;
    }

    public float shownYaw() {
        return shownYaw;
    }

    public float shownPitch() {
        return shownPitch;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Yaw", yaw);
        tag.putInt("Pitch", pitch);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        yaw = tag.getInt("Yaw");
        pitch = tag.getInt("Pitch");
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
