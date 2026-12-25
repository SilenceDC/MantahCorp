package com.silencedc.mantahcorp.supply;

import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The contents of a {@link SupplyBlock}. Opened like a chest, and hoppers can fill it. */
public class SupplyBlockEntity extends BaseContainerBlockEntity {
    private NonNullList<ItemStack> items;
    /** Ticks an analyzer has worked on the sample. */
    private int work;

    public SupplyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SUPPLY_ENTITY.get(), pos, state);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
    }

    private int rows() {
        return getBlockState().getBlock() instanceof SupplyBlock block ? block.rows() : 6;
    }

    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return rows() == 1 ? new ChestMenu(MenuType.GENERIC_9x1, id, inventory, this, 1) : ChestMenu.sixRows(id, inventory, this);
    }

    @Override
    public int getContainerSize() {
        return rows() * 9;
    }

    /** Hoppers put only feed into a feeding station, and only fuel into a generator. */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (getBlockState().getBlock() instanceof SupplyBlock block ? block.type() : DeviceRecord.Type.DEPOT) {
            case FEEDER -> Ration.of(stack).isPresent();
            case GENERATOR -> stack.getBurnTime(null) > 0;
            case ANALYZER -> stack.has(ModItems.SAMPLE.get());
            case WORKBENCH -> stack.is(ModItems.REPAIR_PARTS.get());
            default -> true;
        };
    }

    /** Shows how full it is. */
    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide && getBlockState().getBlock() instanceof SupplyBlock block && block.type() != DeviceRecord.Type.ANALYZER) {
            int fill;
            if (rows() == 1) {
                int portions = items.stream().mapToInt(ItemStack::getCount).sum();
                fill = portions == 0 ? 0 : portions < 12 ? 1 : portions < 28 ? 2 : SupplyBlock.FULL;
            } else {
                int used = (int) items.stream().filter(stack -> !stack.isEmpty()).count();
                fill = used == 0 ? 0 : used < 12 ? 1 : used < 30 ? 2 : SupplyBlock.FULL;
            }
            show(fill);
        }
    }

    private void show(int fill) {
        if (level != null && getBlockState().getValue(SupplyBlock.FILL) != fill) {
            level.setBlock(worldPosition, getBlockState().setValue(SupplyBlock.FILL, fill), Block.UPDATE_CLIENTS);
        }
    }

    public int work() {
        return work;
    }

    /** How far an analyzer is, and how many of its lamps are on. */
    public void work(int work, int lamps) {
        if (this.work != work) {
            this.work = work;
            super.setChanged();
        }
        show(Math.min(lamps, SupplyBlock.FULL));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        if (work > 0) {
            tag.putInt("Work", work);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        work = tag.getInt("Work");
    }

    // --- For robots and the plane ---

    /** Takes up to this many out of a container. */
    public static ItemStack take(Container box, Item item, int most) {
        int taken = 0;
        for (int slot = 0; slot < box.getContainerSize() && taken < most; slot++) {
            if (box.getItem(slot).is(item)) {
                taken += box.removeItem(slot, most - taken).getCount();
            }
        }
        if (taken > 0) {
            box.setChanged();
        }
        return taken == 0 ? ItemStack.EMPTY : new ItemStack(item, taken);
    }

    /** Puts in what fits and returns the rest. */
    public static ItemStack put(Container box, ItemStack stack) {
        ItemStack left = stack.copy();
        for (int pass = 0; pass < 2; pass++) { // First onto what is there, then into empty places.
            for (int slot = 0; slot < box.getContainerSize() && !left.isEmpty(); slot++) {
                ItemStack there = box.getItem(slot);
                if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, left)) {
                    int moved = Math.min(left.getCount(), Math.min(there.getMaxStackSize(), box.getMaxStackSize()) - there.getCount());
                    if (moved > 0) {
                        there.grow(moved);
                        left.shrink(moved);
                    }
                } else if (pass == 1 && there.isEmpty()) {
                    box.setItem(slot, left.split(left.getMaxStackSize()));
                }
            }
        }
        if (left.getCount() < stack.getCount()) {
            box.setChanged();
        }
        return left;
    }
}
