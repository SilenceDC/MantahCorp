package com.silencedc.mantahcorp.route;

import java.util.UUID;

/**
 * An elevator the way a {@link RouteSearch} sees it: a shaft nobody walks through, and floors to get on and off at.
 *
 * @param floors the height somebody stands at in the car, for each stop from the bottom up
 * @param walls  whether the car has a wall at a place beside its edge. Asked with a place inside the shaft
 */
public record Lift(UUID id, int minX, int minZ, int maxX, int maxZ, int[] floors, Walls walls) {
    public interface Walls {
        boolean at(int x, int z);

        Walls NONE = (x, z) -> false;
    }

    boolean touches(int x, int z, int size) {
        return x + size > minX && x <= maxX && z + size > minZ && z <= maxZ;
    }
}
