package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A treatment bay: a floor a transporter drives onto. The deck of the transporter is the operating table.
 *
 * @param floor the connected floor blocks
 * @param entry the side the transporter comes from
 */
public record BayRecord(UUID id, String name, BlockArea floor, Direction entry) {
    /** The transporter is 3.8 blocks wide and 7.4 long. */
    public static final int MIN_WIDTH = 5;
    public static final int MIN_LENGTH = 9;
    public static final int MAX_SIZE = 32;
    /** Equipment this close to the floor belongs to the bay. */
    private static final double REACH = 5;
    private static final double REACH_UP = 9;
    /** How far in front of the bay the transporter lines up. */
    private static final double RUN = 6;

    public static final Codec<BayRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(BayRecord::id),
            Codec.STRING.fieldOf("name").forGetter(BayRecord::name),
            BlockArea.CODEC.fieldOf("floor").forGetter(BayRecord::floor),
            Direction.CODEC.fieldOf("entry").forGetter(BayRecord::entry)
    ).apply(i, BayRecord::new));

    /** Whether a floor of this size has room for a transporter, in one direction or the other. */
    public static boolean fits(int sizeX, int sizeZ) {
        return Math.min(sizeX, sizeZ) >= MIN_WIDTH && Math.max(sizeX, sizeZ) >= MIN_LENGTH && Math.max(sizeX, sizeZ) <= MAX_SIZE;
    }

    public BayRecord named(String name) {
        return new BayRecord(id, name, floor, entry);
    }

    public BayRecord entered(Direction entry) {
        return new BayRecord(id, name, floor, entry);
    }

    /** Where the transporter stands while it is treated. */
    public Vec3 dock() {
        Vec3 middle = floor.box().getCenter();
        return new Vec3(middle.x, floor.max().getY() + 1, middle.z);
    }

    /** In front of the entry. */
    public Vec3 approach() {
        double length = entry.getAxis() == Direction.Axis.X ? floor.sizeX() : floor.sizeZ();
        return dock().add(Vec3.atLowerCornerOf(entry.getNormal()).scale(length / 2 + RUN));
    }

    /** The direction the transporter points in the bay. */
    public float yaw() {
        return entry.getOpposite().toYRot();
    }

    public AABB room() {
        return floor.box().inflate(REACH, 0, REACH).expandTowards(0, REACH_UP, 0);
    }

    public boolean serves(String dimension, BlockPos device) {
        return floor.dimension().equals(dimension) && room().contains(device.getCenter());
    }
}
