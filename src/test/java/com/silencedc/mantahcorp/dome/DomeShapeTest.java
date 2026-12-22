package com.silencedc.mantahcorp.dome;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomeShapeTest {
    /** Nothing can pass from a free block inside to one outside without crossing the shell. */
    @Test
    void everySizeIsClosed() {
        for (int radius : new int[]{8, 9, 13, 24, 40}) {
            for (int height : new int[]{6, 11, 20, 45}) {
                DomeShape shape = new DomeShape(radius, height);
                String size = radius + "x" + height;
                int blocks = 0;
                int ribs = 0;
                for (int x = -radius - 1; x <= radius + 1; x++) {
                    for (int z = -radius - 1; z <= radius + 1; z++) {
                        for (int y = 0; y <= height + 1; y++) {
                            boolean shell = shape.isShell(x, y, z);
                            if (shell) {
                                blocks++;
                                ribs += shape.isRib(x, y, z) ? 1 : 0;
                                assertTrue(y <= height && x * x + z * z <= (radius + 1) * (radius + 1), size);
                            } else if (shape.contains(x, y, z)) {
                                assertTrue(shape.contains(x + 1, y, z) && shape.contains(x - 1, y, z) && shape.contains(x, y + 1, z)
                                        && shape.contains(x, y, z + 1) && shape.contains(x, y, z - 1), size + " is open");
                            }
                        }
                    }
                }
                double share = (double) ribs / blocks;
                assertTrue(share > 0.08 && share < 0.55, size + ": " + share + " of it is metal");
            }
        }
    }

    @Test
    void tunnelsReachFromTheRoomToTheOutside() {
        for (int radius = DomeShape.MIN_RADIUS; radius <= DomeShape.MAX_RADIUS; radius += 3) {
            for (int height = DomeShape.MIN_HEIGHT; height <= DomeShape.MAX_HEIGHT; height += 3) {
                DomeShape shape = new DomeShape(radius, height);
                for (DomeEntrances kind : DomeEntrances.values()) {
                    if (!shape.fits(kind)) {
                        continue;
                    }
                    for (DomeShape.Entrance e : shape.entrances(kind, Direction.WEST)) {
                        String size = radius + "x" + height + " " + kind;
                        assertTrue(e.from() > 1, size + ": the tunnel reaches the middle");
                        assertTrue(e.to() - e.from() >= (e.gate() ? 11 : 5), size + ": too short");
                        // The frame of the inner door is still inside, so the ceiling closes above the tunnel.
                        assertTrue(shape.contains(e.from(), e.height(), e.half() + 1), size + ": a hole above the inner door");
                    }
                }
            }
        }
    }

    @Test
    void settingsStayInRangeAndWeatherFollowsTheTemperature() {
        Climate climate = Climate.of(ClimatePreset.TROPICAL).withTemperature(900).withHumidity(-5).withClock(false, -1000);
        assertEquals(Climate.WARMEST, climate.temperature());
        assertEquals(0, climate.humidity());
        assertEquals(23000, climate.time());
        assertEquals(DomeWeather.SNOW, climate.with(DomeWeather.RAIN).withTemperature(-10).sky());
        assertEquals(DomeWeather.THUNDERSTORM, climate.with(DomeWeather.BLIZZARD).withTemperature(20).sky());
        for (ClimatePreset preset : ClimatePreset.values()) {
            assertEquals(preset.weather(), Climate.of(preset).sky(), preset + " starts with weather that is not its own");
        }
        assertFalse(new DomeShape(10, 10).fits(DomeEntrances.BOTH));
    }
}
