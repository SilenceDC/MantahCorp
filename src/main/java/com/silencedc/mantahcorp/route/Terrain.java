package com.silencedc.mantahcorp.route;

/** What a {@link RouteSearch} knows about the world. It asks for one block at a time, and never twice for the same one. */
public interface Terrain {
    /** Not looked up yet. Only for the search itself. */
    byte NEW = 0;
    /** Nothing there that anybody would hit. */
    byte OPEN = 1;
    /** Up to one block high, so one can stand on it. */
    byte FLOOR = 2;
    /** In the way, and nothing to stand on: fences, lava, cactus, doors that stay shut. */
    byte WALL = 3;
    byte WATER = 4;
    /** Not loaded. */
    byte UNKNOWN = 5;

    /** False while a place is still being loaded. The search looks elsewhere, and comes back. */
    default boolean isReady(int x, int z) {
        return true;
    }

    byte kind(int x, int y, int z);

    /** True where nothing is overhead. */
    boolean isOutdoors(int x, int y, int z);
}
