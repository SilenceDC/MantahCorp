package com.silencedc.mantahcorp.center;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A security camera.
 *
 * @param mount the side it points away from: a wall, or down under a ceiling
 * @param yaw   where it looks, in Minecraft's degrees: 0 is south, 90 is west
 * @param pitch how far it looks down, in degrees
 * @param range how far it sees, in blocks
 */
public record CameraRecord(UUID id, String name, String dimension, BlockPos pos, Direction mount, int yaw, int pitch, int range, Alert alert) {
    /** Which dinosaurs raise an alert when they come into view. */
    public enum Alert {
        OFF,
        /** Only those that do not belong there: escaped, or not registered. */
        STRAYS,
        ALL;

        public static final Codec<Alert> CODEC = MoreCodecs.enumByName(Alert.class);
    }

    /** What it sees, in degrees to all sides together. */
    public static final double WIDE = 90;
    public static final double HIGH = 59;
    public static final int MIN_RANGE = 8;
    public static final int MAX_RANGE = 64;
    private static final int UP = -20;
    private static final int DOWN = 85;
    /** A wall is in the way of anything beyond this. */
    private static final int ASIDE = 80;

    public static final Codec<CameraRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(CameraRecord::id),
            Codec.STRING.fieldOf("name").forGetter(CameraRecord::name),
            Codec.STRING.fieldOf("dimension").forGetter(CameraRecord::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(CameraRecord::pos),
            Direction.CODEC.fieldOf("mount").forGetter(CameraRecord::mount),
            Codec.INT.fieldOf("yaw").forGetter(CameraRecord::yaw),
            Codec.INT.fieldOf("pitch").forGetter(CameraRecord::pitch),
            Codec.INT.fieldOf("range").forGetter(CameraRecord::range),
            Alert.CODEC.fieldOf("alert").forGetter(CameraRecord::alert)
    ).apply(i, CameraRecord::new));

    public CameraRecord named(String name) {
        return new CameraRecord(id, name, dimension, pos, mount, yaw, pitch, range, alert);
    }

    public CameraRecord seeing(int range) {
        return new CameraRecord(id, name, dimension, pos, mount, yaw, pitch, Mth.clamp(range, MIN_RANGE, MAX_RANGE), alert);
    }

    public CameraRecord alerting(Alert alert) {
        return new CameraRecord(id, name, dimension, pos, mount, yaw, pitch, range, alert);
    }

    /** Turned as far as its place allows. */
    public CameraRecord turned(int yaw, int pitch) {
        int wrapped = Math.floorMod(yaw + 180, 360) - 180;
        if (mount.getAxis().isHorizontal()) {
            int front = (int) mount.toYRot();
            int off = Math.floorMod(wrapped - front + 180, 360) - 180;
            wrapped = Math.floorMod(front + Mth.clamp(off, -ASIDE, ASIDE) + 180, 360) - 180;
        }
        return new CameraRecord(id, name, dimension, pos, mount, wrapped, Mth.clamp(pitch, UP, DOWN), range, alert);
    }

    /** Where the lens is. */
    public Vec3 eye() {
        return mount == Direction.DOWN ? Vec3.atLowerCornerOf(pos).add(0.5, 0.45, 0.5)
                : Vec3.atCenterOf(pos).subtract(mount.getStepX() * 0.1, 0, mount.getStepZ() * 0.1);
    }

    public Vec3 forward() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    /** Whether a place lies in front of the lens, not looking at what is in between. */
    public boolean covers(Vec3 place) {
        Vec3 to = place.subtract(eye());
        if (to.lengthSqr() > (double) range * range) {
            return false;
        }
        Vec3 ahead = forward();
        Vec3 right = right();
        Vec3 up = right.cross(ahead);
        double depth = to.dot(ahead);
        return depth > 0.1 && Math.abs(to.dot(right)) <= depth * Math.tan(Math.toRadians(WIDE / 2))
                && Math.abs(to.dot(up)) <= depth * Math.tan(Math.toRadians(HIGH / 2));
    }

    /** To the right of the picture. */
    public Vec3 right() {
        return Vec3.directionFromRotation(0, yaw + 90);
    }
}
