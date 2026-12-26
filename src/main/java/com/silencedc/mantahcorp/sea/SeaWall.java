package com.silencedc.mantahcorp.sea;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** The energy wall between two buoys, from the surface down to the bottom. Between two gate buoys it can be opened. */
public record SeaWall(UUID id, String dimension, BlockPos a, BlockPos b, boolean gate, boolean open) {
    /** In blocks. */
    public static final int LONGEST = 32;
    /** So far above the buoys it still works, for those that jump out of the water. */
    public static final double ABOVE = 2.5;

    public static final Codec<SeaWall> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(SeaWall::id),
            Codec.STRING.fieldOf("dimension").forGetter(SeaWall::dimension),
            BlockPos.CODEC.fieldOf("a").forGetter(SeaWall::a),
            BlockPos.CODEC.fieldOf("b").forGetter(SeaWall::b),
            Codec.BOOL.fieldOf("gate").forGetter(SeaWall::gate),
            Codec.BOOL.fieldOf("open").forGetter(SeaWall::open)
    ).apply(i, SeaWall::new));

    public SeaWall opened(boolean open) {
        return new SeaWall(id, dimension, a, b, gate, open);
    }

    public boolean isIn(Level level) {
        return level.dimension().location().toString().equals(dimension);
    }

    public boolean touches(BlockPos pos) {
        return a.equals(pos) || b.equals(pos);
    }

    public BlockPos other(BlockPos pos) {
        return a.equals(pos) ? b : a;
    }

    /** How far a place is along the wall, from 0 at the first buoy to 1 at the second. */
    public double along(Vec3 place) {
        double x = b.getX() - a.getX();
        double z = b.getZ() - a.getZ();
        return ((place.x - a.getX() - 0.5) * x + (place.z - a.getZ() - 0.5) * z) / (x * x + z * z);
    }

    /** How far a place is from the wall, in blocks. The sign says on which side. */
    public double beside(Vec3 place) {
        double x = b.getX() - a.getX();
        double z = b.getZ() - a.getZ();
        return ((place.x - a.getX() - 0.5) * z - (place.z - a.getZ() - 0.5) * x) / Math.sqrt(x * x + z * z);
    }

    /** One block away from the wall, on the side where {@link #beside} is more than 0. */
    public Vec3 normal() {
        Vec3 way = Vec3.atLowerCornerOf(b.subtract(a)).multiply(1, 0, 1).normalize();
        return new Vec3(way.z, 0, -way.x);
    }

    public double length() {
        return Vec3.atLowerCornerOf(b.subtract(a)).horizontalDistance();
    }
}
