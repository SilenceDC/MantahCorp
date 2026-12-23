package com.silencedc.mantahcorp.supply;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Finds a straight stretch of open water near a beacon, with free air behind it. Looks only at loaded chunks. */
public final class LandingSite {
    private static final int REACH = 24;
    private static final int GRID = 3;
    private static final int HEADINGS = 24;
    private static final int LEVEL_DIFFERENCE = 48;
    /** Half the width of water the floats need, and of air the wings need. */
    private static final int FLOATS = 3;
    private static final int WINGS = 7;
    /** What may stand beside the water under the wings, such as a dock. */
    private static final int UNDER_WINGS = 2;
    private static final int CLEARANCE = 3;
    private static final int BOW = 5;
    private static final int LEAST = 56;
    private static final int MOST = 150;
    private static final double WATERLINE = 0.88;

    public static Optional<FlightPath> find(ServerLevel level, BlockPos beacon) {
        List<BlockPos> stops = new ArrayList<>();
        for (int dx = -REACH; dx <= REACH; dx += GRID) {
            for (int dz = -REACH; dz <= REACH; dz += GRID) {
                int x = beacon.getX() + dx;
                int z = beacon.getZ() + dz;
                int surface = water(level, x, z);
                if (surface != Integer.MIN_VALUE && Math.abs(surface - beacon.getY()) <= LEVEL_DIFFERENCE) {
                    stops.add(new BlockPos(x, surface, z));
                }
            }
        }
        // Not right at the shore, and not far away either.
        stops.sort(Comparator.comparingDouble(stop -> Math.abs(Math.hypot(stop.getX() - beacon.getX(), stop.getZ() - beacon.getZ()) - 7)));
        FlightPath best = null;
        for (BlockPos stop : stops) {
            for (int i = 0; i < HEADINGS; i++) {
                float heading = (float) (2 * Math.PI * i / HEADINGS);
                int distance = clear(level, stop, heading);
                if (distance >= LEAST && (best == null || distance > best.distance())) {
                    best = new FlightPath(new Vec3(stop.getX() + 0.5, stop.getY() + WATERLINE, stop.getZ() + 0.5), heading, distance);
                }
            }
            if (best != null) {
                return Optional.of(best); // The longest way in to the nearest good place.
            }
        }
        return Optional.empty();
    }

    /** How far out the way is free, or 0 if the water is too short. */
    private static int clear(ServerLevel level, BlockPos stop, float heading) {
        double cos = Math.cos(heading);
        double sin = Math.sin(heading);
        for (int out = -BOW; out <= FlightPath.WATER; out++) {
            for (int side = -WINGS; side <= WINGS; side++) {
                int x = (int) Math.floor(stop.getX() + 0.5 + cos * out - sin * side);
                int z = (int) Math.floor(stop.getZ() + 0.5 + sin * out + cos * side);
                if (Math.abs(side) <= FLOATS ? water(level, x, z) != stop.getY() : top(level, x, z) > stop.getY() + UNDER_WINGS) {
                    return 0;
                }
            }
        }
        int out = FlightPath.WATER;
        for (; out < MOST; out += 4) {
            for (int side = -WINGS; side <= WINGS; side += WINGS) {
                int x = (int) Math.floor(stop.getX() + 0.5 + cos * (out + 4) - sin * side);
                int z = (int) Math.floor(stop.getZ() + 0.5 + sin * (out + 4) + cos * side);
                BlockPos air = BlockPos.containing(x, stop.getY() + 1 + FlightPath.height(out + 4), z);
                if (!level.isPositionEntityTicking(air)) {
                    return out; // It appears where the world begins to move.
                }
                // The first blocks after the water it is still low.
                if (top(level, x, z) > stop.getY() + Math.max(0, FlightPath.height(out + 4) - CLEARANCE)) {
                    return out >= LEAST ? out : 0;
                }
            }
        }
        return out;
    }

    /** The height of open water here, with nothing above it. */
    private static int water(ServerLevel level, int x, int z) {
        int y = top(level, x, z);
        return y < Integer.MAX_VALUE && level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.WATER) ? y : Integer.MIN_VALUE;
    }

    /** The highest block that is solid or liquid. */
    private static int top(ServerLevel level, int x, int z) {
        return level.isLoaded(new BlockPos(x, level.getMinBuildHeight(), z)) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 : Integer.MAX_VALUE;
    }

    private LandingSite() {}
}
