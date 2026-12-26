package com.silencedc.mantahcorp.sea;

import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tells clients which walls start here. The facility decides, and this is only a copy for drawing. */
public class BuoyBlockEntity extends BlockEntity {
    private static final int DEEPEST = 96;
    private static final int LOOKS_AGAIN = 100;

    private List<SeaWall> walls = List.of();
    /** Client only: how far down the bottom is, at points along each wall. */
    private final Map<SeaWall, float[]> depths = new HashMap<>();
    private long measuredAt = Long.MIN_VALUE / 2;

    public BuoyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.BUOY_ENTITY.get(), pos, state);
    }

    public List<SeaWall> walls() {
        return walls;
    }

    public void show(List<SeaWall> walls) {
        if (!this.walls.equals(walls)) {
            this.walls = List.copyOf(walls);
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** Every two blocks along a wall: how far below the buoy the water ends. */
    public float[] depths(SeaWall wall) {
        if (level != null && level.getGameTime() - measuredAt > LOOKS_AGAIN) {
            measuredAt = level.getGameTime();
            depths.clear();
        }
        return depths.computeIfAbsent(wall, w -> {
            int parts = Math.max(1, Mth.ceil(w.length() / 2));
            float[] deep = new float[parts + 1];
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            BlockPos other = w.other(worldPosition);
            for (int i = 0; i <= parts; i++) {
                double t = (double) i / parts;
                int x = Mth.floor(Mth.lerp(t, worldPosition.getX() + 0.5, other.getX() + 0.5));
                int z = Mth.floor(Mth.lerp(t, worldPosition.getZ() + 0.5, other.getZ() + 0.5));
                int down = 1;
                while (down < DEEPEST && level != null && !level.getBlockState(pos.set(x, worldPosition.getY() - down, z)).isCollisionShapeFullBlock(level, pos)) {
                    down++;
                }
                deep[i] = down - 1;
            }
            return deep;
        });
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        SeaWall.CODEC.listOf().encodeStart(NbtOps.INSTANCE, walls).result().ifPresent(list -> tag.put("Walls", list));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        walls = tag.contains("Walls", Tag.TAG_LIST) ? SeaWall.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Walls")).result().orElse(List.of()) : List.of();
        depths.clear();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
