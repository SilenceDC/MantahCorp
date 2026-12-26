package com.silencedc.mantahcorp.client.tracking;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapLevelsTest {
    private static final int SURFACE = TerrainMap.SURFACE;
    private static final List<Integer> FLOORS = List.of(-20, 20, 64);

    @Test
    void goesFromFloorToFloorAndBack() {
        int level = MapLevels.down(SURFACE, FLOORS, -64, 65);
        assertEquals(64, level);
        level = MapLevels.down(level, FLOORS, -64, 65);
        assertEquals(20, level);
        level = MapLevels.down(level, FLOORS, -64, 65);
        assertEquals(-20, level);
        level = MapLevels.up(level, FLOORS, 65);
        assertEquals(20, level);
        assertEquals(64, MapLevels.up(level, FLOORS, 65));
        assertEquals(SURFACE, MapLevels.up(64, FLOORS, 65));
        assertEquals(SURFACE, MapLevels.up(SURFACE, FLOORS, 65));
    }

    @Test
    void takesStepsWhereNothingIsKnown() {
        assertEquals(65, MapLevels.down(SURFACE, List.of(), -64, 65));
        assertEquals(61, MapLevels.down(65, List.of(), -64, 65));
        assertEquals(-64, MapLevels.down(-62, FLOORS, -64, 65));
        assertEquals(SURFACE, MapLevels.up(64, List.of(), 65));
        // A floor above the ground is no reason to skip what lies between.
        assertEquals(24, MapLevels.up(20, List.of(20, 90), 65));
    }
}
