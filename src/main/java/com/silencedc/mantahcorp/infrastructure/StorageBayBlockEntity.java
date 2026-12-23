package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The robots inside a storage bay, exactly as they were when they went in. */
public class StorageBayBlockEntity extends BlockEntity {
    private final List<CompoundTag> robots = new ArrayList<>();

    public StorageBayBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.STORAGE_ENTITY.get(), pos, state);
    }

    public List<UUID> units() {
        return robots.stream().map(robot -> robot.getUUID("UUID")).toList();
    }

    public boolean isFull() {
        return robots.size() >= StorageBayBlock.ROOM;
    }

    public void add(CompoundTag robot) {
        robots.add(robot);
        changed();
    }

    public Optional<CompoundTag> take(UUID unit) {
        Optional<CompoundTag> found = robots.stream().filter(robot -> robot.getUUID("UUID").equals(unit)).findFirst();
        found.ifPresent(robots::remove);
        changed();
        return found;
    }

    /** One lamp for every robot. */
    private void changed() {
        setChanged();
        if (level != null && level.getBlockState(worldPosition).getBlock() instanceof StorageBayBlock) {
            level.setBlockAndUpdate(worldPosition, level.getBlockState(worldPosition).setValue(StorageBayBlock.STORED, robots.size()));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        list.addAll(robots);
        tag.put("Robots", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        robots.clear();
        for (Tag robot : tag.getList("Robots", Tag.TAG_COMPOUND)) {
            robots.add((CompoundTag) robot);
        }
    }
}
