package com.silencedc.mantahcorp.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** A box of blocks in one dimension, both corners included. */
public record BlockArea(String dimension, BlockPos min, BlockPos max) {
    public static final Codec<BlockArea> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dimension").forGetter(BlockArea::dimension),
            BlockPos.CODEC.fieldOf("min").forGetter(BlockArea::min),
            BlockPos.CODEC.fieldOf("max").forGetter(BlockArea::max)
    ).apply(i, BlockArea::new));

    public static BlockArea between(Level level, BlockPos a, BlockPos b) {
        return new BlockArea(level.dimension().location().toString(), BlockPos.min(a, b), BlockPos.max(a, b));
    }

    public int sizeX() {
        return max.getX() - min.getX() + 1;
    }

    public int sizeY() {
        return max.getY() - min.getY() + 1;
    }

    public int sizeZ() {
        return max.getZ() - min.getZ() + 1;
    }

    public int volume() {
        return sizeX() * sizeY() * sizeZ();
    }

    public boolean isIn(Level level) {
        return level.dimension().location().toString().equals(dimension);
    }

    public boolean contains(BlockPos pos) {
        return containsColumn(pos) && pos.getY() >= min.getY() && pos.getY() <= max.getY();
    }

    /** Ignores the height. */
    public boolean containsColumn(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    public boolean overlaps(BlockArea other) {
        return dimension.equals(other.dimension) && box().intersects(other.box());
    }

    public Iterable<BlockPos> blocks() {
        return BlockPos.betweenClosed(min, max);
    }

    public AABB box() {
        return AABB.encapsulatingFullBlocks(min, max);
    }

    /** The same box with its floor at another height. */
    public BlockArea atHeight(int y) {
        int up = y - min.getY();
        return new BlockArea(dimension, min.above(up), max.above(up));
    }

    public FacilityPos center() {
        return new FacilityPos(dimension, box().getCenter().x, min.getY(), box().getCenter().z);
    }
}
