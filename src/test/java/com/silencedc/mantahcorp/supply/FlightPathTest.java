package com.silencedc.mantahcorp.supply;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightPathTest {
    @Test
    void thePlaneComesDownWithoutAJumpAndStopsAtItsPlace() {
        for (int distance = 40; distance <= 150; distance += 5) {
            FlightPath path = new FlightPath(new Vec3(10, 63, -4), 0.7F, distance);
            Vec3 last = path.at(path.out(0));
            assertEquals(distance, path.out(0), 1e-6);
            for (int tick = 1; tick <= path.duration(); tick++) {
                Vec3 now = path.at(path.out(tick));
                double step = now.distanceTo(last);
                assertTrue(step < FlightPath.SPEED * 1.1, "jumps %s blocks at tick %s from %s".formatted(step, tick, distance));
                assertTrue(now.y <= last.y + 1e-9 && now.y >= 63, "climbs or dives at tick " + tick);
                last = now;
            }
            assertEquals(0, last.distanceTo(path.stop()), 0.02);
            assertTrue(path.at(path.out(path.duration() - 1)).distanceTo(last) < 0.05, "stops with a jerk");
        }
    }

    @Test
    void itTouchesTheWaterGently() {
        for (double out = 0; out <= FlightPath.WATER; out += 0.5) {
            assertEquals(0, FlightPath.height(out));
        }
        assertTrue(FlightPath.height(FlightPath.WATER + 1) < 0.05);
        assertTrue(FlightPath.height(150) > 25, "too low to be seen coming");
    }

    @Test
    void itLooksWhereItFlies() {
        FlightPath fromTheEast = new FlightPath(Vec3.ZERO, 0, 100);
        assertEquals(90, fromTheEast.yawIn(), 1e-3); // West.
        FlightPath fromTheSouth = new FlightPath(Vec3.ZERO, (float) (Math.PI / 2), 100);
        assertEquals(180, Math.abs(fromTheSouth.yawIn()), 1e-3); // North.
    }

    @Test
    void largeDinosaursEatMore() {
        assertEquals(1, Ration.portions(0.8, 1));
        assertEquals(4, Ration.portions(3.5, 1));
        assertEquals(1, Ration.portions(0.8, 0.5));
        assertEquals(8, Ration.portions(3.5, 2));
    }
}
