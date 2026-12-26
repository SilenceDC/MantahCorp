package com.silencedc.mantahcorp.vehicle;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a car can do. Speeds are in blocks per tick, and the last three numbers of the {@link Motor} say how much of
 * its speed is left on hard ground, on earth and sand, and on snow and ice.
 */
public enum VehicleModel {
    RANGER(new Motor(0.85, 0.020, 4.5, 1, 0.95, 0.8), Sound.ENGINE, 0xC4B088, 5.3, seats(6.6, 16, 0, 15)),
    TRAIL_RUNNER(new Motor(0.95, 0.026, 4, 1, 1, 0.85), Sound.ENGINE, 0xBC2622, 5, seats(6.6, 16, 0)),
    SAFARI_TOURER(new Motor(0.75, 0.018, 4.5, 1, 0.95, 0.75), Sound.ENGINE, 0xE8E4D6, 5.3, seats(6.6, 16, 0, 13, 25)),
    MONARCH(new Motor(1.05, 0.024, 5.5, 1, 0.8, 0.6), Sound.ENGINE, 0x2E3036, 5.9, seats(7.4, 14, -2, 12, 28)),
    MONARCH_ELECTRIC(new Motor(1.1, 0.045, 5.5, 1, 0.8, 0.6), Sound.ELECTRIC, 0xDEE4EC, 5.9, seats(7.4, 14, -2, 12, 28)),
    SOVEREIGN(new Motor(1.1, 0.028, 6, 1, 0.7, 0.5), Sound.ELECTRIC, 0x2C284A, 5.8, seats(6.8, 12.4, 1, 20)),
    POLAR_CRAWLER(new Motor(0.6, 0.015, 2.5, 0.85, 0.9, 1), Sound.TRACKS, 0xCC4228, 5.8, seats(7.4, 19, -21, -7)),
    SNOWMOBILE(new Motor(1.2, 0.040, 4, 0.3, 0.35, 1), Sound.SLED, 0x246EBE, 3.3, List.of(seat(0, 14, 5), seat(0, 15.4, 15))),
    PATROL_BOAT(new Motor(1.0, 0.018, 7, 1, 1, 1), Sound.ENGINE, 0xE2E6E8, 6.2, seats(5.6, 19, 2, 20), Medium.SURFACE),
    SUBMARINE(new Motor(0.62, 0.014, 4.5, 1, 1, 1), Sound.ELECTRIC, 0xE8B026, 5.5, seats(5.8, 14.4, -1, 16), Medium.DIVES);

    /** Where it can drive. */
    public enum Medium { LAND, SURFACE, DIVES }

    public enum Sound { ENGINE, ELECTRIC, TRACKS, SLED }

    /** Where a person's hips are above their feet, sitting. */
    private static final double HIPS = 0.62;

    private final Motor motor;
    private final Sound sound;
    private final int color;
    private final double length;
    private final List<Vec3> seats;
    private final Medium medium;

    VehicleModel(Motor motor, Sound sound, int color, double length, List<Vec3> seats) {
        this(motor, sound, color, length, seats, Medium.LAND);
    }

    VehicleModel(Motor motor, Sound sound, int color, double length, List<Vec3> seats, Medium medium) {
        this.medium = medium;
        this.motor = motor;
        this.sound = sound;
        this.color = color;
        this.length = length;
        this.seats = seats;
    }

    /** From the units of the model: left, the top of the cushion, and back. */
    private static Vec3 seat(double x, double y, double z) {
        return new Vec3(x / 16, y / 16 - HIPS, -(z + 1) / 16);
    }

    /** Rows of two, the driver first. */
    private static List<Vec3> seats(double x, double y, double... rows) {
        List<Vec3> seats = new ArrayList<>();
        for (double z : rows) {
            seats.add(seat(x, y, z));
            seats.add(seat(-x, y, z));
        }
        return List.copyOf(seats);
    }

    public Medium medium() {
        return medium;
    }

    public Motor motor() {
        return motor;
    }

    public Sound sound() {
        return sound;
    }

    public int color() {
        return color;
    }

    /** In blocks. Only its middle collides with the world. */
    public double length() {
        return length;
    }

    /** Offsets to the left, up and forward. */
    public List<Vec3> seats() {
        return seats;
    }

    /** It has tracks or skis, and does not sink in. */
    public boolean isForSnow() {
        return this == POLAR_CRAWLER || this == SNOWMOBILE;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Its name for lists that the server makes. */
    public String label() {
        StringBuilder label = new StringBuilder();
        for (String word : id().split("_")) {
            label.append(label.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return label.toString();
    }

    public String translationKey() {
        return "entity.mantahcorp." + id();
    }
}
