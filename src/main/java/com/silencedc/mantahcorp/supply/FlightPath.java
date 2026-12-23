package com.silencedc.mantahcorp.supply;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * One straight line over the water: down, along the surface, and to a stop. Leaving is the same way backwards in time.
 * Plain arithmetic, so server and clients agree on every tick without a packet, and tests can walk through it.
 *
 * @param stop     where the plane comes to rest, on the surface
 * @param heading  where it comes from, seen from there, in radians
 * @param distance how far out it appears
 */
public record FlightPath(Vec3 stop, float heading, float distance) {
    /** Blocks per tick in the air. */
    public static final double SPEED = 0.8;
    /** Blocks along the water. */
    public static final int WATER = 36;
    private static final double SLOPE = 0.32;
    /** Over this many blocks the way down bends into the surface. */
    private static final double FLARE = 14;
    private static final double PITCH_STEP = 0.5;

    /** Height above the water at a distance from the stop. */
    public static double height(double out) {
        double beyond = out - WATER;
        return beyond <= 0 ? 0 : SLOPE * (beyond - FLARE * (1 - Math.exp(-beyond / FLARE)));
    }

    public double airTime() {
        return Math.max(0, distance - WATER) / SPEED;
    }

    /** Ticks for one way. */
    public int duration() {
        return (int) Math.ceil(airTime() + 2 * WATER / SPEED);
    }

    /** Distance from the stop after some ticks of the way in. */
    public double out(double ticks) {
        double air = airTime();
        if (ticks <= air) {
            return distance - Math.max(0, ticks) * SPEED;
        }
        double braking = 2 * WATER / SPEED;
        double t = Math.min(ticks - air, braking);
        return WATER - SPEED * t + SPEED * t * t / (2 * braking);
    }

    public Vec3 at(double out) {
        return stop.add(Math.cos(heading) * out, height(out), Math.sin(heading) * out);
    }

    /** Degrees, nose up. */
    public static float pitch(double out, boolean leaving) {
        double steep = Math.toDegrees(Math.atan((height(out + PITCH_STEP) - height(Math.max(0, out - PITCH_STEP))) / (2 * PITCH_STEP)));
        // Coming in it holds its nose a little higher than it flies.
        return (float) (leaving ? steep : -steep * 0.55);
    }

    /** The way it looks, as Minecraft counts it, while it comes in. */
    public float yawIn() {
        return Mth.wrapDegrees((float) Math.toDegrees(heading) + 90);
    }
}
