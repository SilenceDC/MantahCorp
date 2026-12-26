package com.silencedc.mantahcorp.client.tracking;

import java.util.List;

/** Which level of the world a map goes to next. Only numbers, so tests can go through all of it. */
final class MapLevels {
    /** Where the facility has no floors, a level is this far from the next. */
    static final int STEP = 4;
    /** A roof up to so high still belongs to a house on the ground. */
    static final int ROOF = 8;
    /** Floors closer than this are on the same picture. */
    private static final int SAME = 3;

    /**
     * @param level  SURFACE or a height
     * @param floors heights the facility has floors at, in any order
     * @param top    where the surface is
     */
    static int down(int level, List<Integer> floors, int lowest, int top) {
        int from = level == TerrainMap.SURFACE ? top + 1 : level;
        int step = level == TerrainMap.SURFACE ? top : level - STEP;
        int next = floors.stream().filter(floor -> level == TerrainMap.SURFACE ? floor <= from : floor <= from - SAME).mapToInt(floor -> floor).max().orElse(step);
        return Math.max(lowest, next);
    }

    static int up(int level, List<Integer> floors, int top) {
        if (level == TerrainMap.SURFACE) {
            return level;
        }
        int next = floors.stream().filter(floor -> floor >= level + SAME && floor <= top + 1).mapToInt(floor -> floor).min().orElse(level + STEP);
        return next > top + 1 ? TerrainMap.SURFACE : next;
    }

    private MapLevels() {}
}
