package com.silencedc.mantahcorp.medical;

import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** What a monitor shows. The server writes it, and clients draw it. */
public class MonitorBlockEntity extends BlockEntity {
    /**
     * @param state   the last part of a translation key
     * @param name    of the patient, or empty
     * @param supplies doses of medicine left
     */
    public record Shown(String bay, String state, String name, String species, float health, float maxHealth, int supplies) {
        public static Shown idle(String bay, String state) {
            return new Shown(bay, state, "", "", 0, 0, 0);
        }

        public boolean hasPatient() {
            return !name.isEmpty();
        }

        public float fraction() {
            return maxHealth <= 0 ? 0 : Math.clamp(health / maxHealth, 0, 1);
        }
    }

    /** In blocks. The height is two thirds of it. */
    private static final int[] WIDTHS = {3, 6, 9};

    private int size = 1;
    private Shown shown = Shown.idle("", "no_bay");

    public MonitorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.MONITOR_ENTITY.get(), pos, state);
    }

    public Shown shown() {
        return shown;
    }

    public int width() {
        return WIDTHS[size];
    }

    void nextSize() {
        size = (size + 1) % WIDTHS.length;
        send();
    }

    public void show(Shown now) {
        if (!now.equals(shown)) {
            shown = now;
            send();
        }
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
        tag.putInt("Size", size);
        tag.putString("Bay", shown.bay);
        tag.putString("State", shown.state);
        tag.putString("Name", shown.name);
        tag.putString("Species", shown.species);
        tag.putFloat("Health", shown.health);
        tag.putFloat("MaxHealth", shown.maxHealth);
        tag.putInt("Supplies", shown.supplies);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Size")) {
            size = Math.clamp(tag.getInt("Size"), 0, WIDTHS.length - 1);
        }
        if (tag.contains("State")) {
            shown = new Shown(tag.getString("Bay"), tag.getString("State"), tag.getString("Name"), tag.getString("Species"),
                    tag.getFloat("Health"), tag.getFloat("MaxHealth"), tag.getInt("Supplies"));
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
