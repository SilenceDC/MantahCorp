package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.core.BlockArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The blocks of an elevator car, counted from its lowest corner. */
public record CarBlocks(int sizeX, int sizeY, int sizeZ, BlockState[] states) {
    public static final CarBlocks EMPTY = new CarBlocks(1, 1, 1, new BlockState[]{Blocks.AIR.defaultBlockState()});

    static CarBlocks of(BlockGetter level, BlockArea area) {
        CarBlocks blocks = new CarBlocks(area.sizeX(), area.sizeY(), area.sizeZ(), new BlockState[area.volume()]);
        for (BlockPos pos : area.blocks()) {
            BlockPos at = pos.subtract(area.min());
            blocks.states[blocks.index(at.getX(), at.getY(), at.getZ())] = level.getBlockState(pos);
        }
        return blocks;
    }

    private int index(int x, int y, int z) {
        return (y * sizeZ + z) * sizeX + x;
    }

    /** Air outside of the car. */
    public BlockState at(int x, int y, int z) {
        boolean inside = x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ;
        return inside ? states[index(x, y, z)] : Blocks.AIR.defaultBlockState();
    }

    /** True if that side of the car has something in it above the floor that people cannot stand in. */
    boolean hasWall(int x0, int x1, int z0, int z1) {
        for (int y = 1; y < Math.min(sizeY, 3); y++) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    if (at(x, y, z).blocksMotion()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeVarInt(sizeX).writeVarInt(sizeY).writeVarInt(sizeZ);
        for (BlockState state : states) {
            buffer.writeVarInt(Block.getId(state));
        }
    }

    static CarBlocks read(FriendlyByteBuf buffer) {
        int x = buffer.readVarInt();
        int y = buffer.readVarInt();
        int z = buffer.readVarInt();
        BlockState[] states = new BlockState[x * y * z];
        for (int i = 0; i < states.length; i++) {
            states[i] = Block.stateById(buffer.readVarInt());
        }
        return new CarBlocks(x, y, z, states);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("Size", new int[]{sizeX, sizeY, sizeZ});
        List<BlockState> palette = new ArrayList<>();
        int[] indices = new int[states.length];
        for (int i = 0; i < states.length; i++) {
            int known = palette.indexOf(states[i]);
            if (known < 0) {
                known = palette.size();
                palette.add(states[i]);
            }
            indices[i] = known;
        }
        ListTag list = new ListTag();
        palette.forEach(state -> list.add(NbtUtils.writeBlockState(state)));
        tag.put("Palette", list);
        tag.putIntArray("Blocks", indices);
        return tag;
    }

    static CarBlocks load(HolderGetter<Block> registry, CompoundTag tag) {
        int[] size = tag.getIntArray("Size");
        int[] indices = tag.getIntArray("Blocks");
        if (size.length != 3 || size[0] * size[1] * size[2] != indices.length) {
            return EMPTY;
        }
        ListTag list = tag.getList("Palette", Tag.TAG_COMPOUND);
        BlockState[] palette = new BlockState[list.size()];
        Arrays.setAll(palette, i -> NbtUtils.readBlockState(registry, list.getCompound(i)));
        BlockState[] states = new BlockState[indices.length];
        Arrays.setAll(states, i -> palette[indices[i]]);
        return new CarBlocks(size[0], size[1], size[2], states);
    }
}
