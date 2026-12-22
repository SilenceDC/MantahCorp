package com.silencedc.mantahcorp.infrastructure;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TripTest {
    @Test
    void movesSmoothlyFromOneHeightToTheOther() {
        for (float[] ends : new float[][]{{0, 1}, {10, 4}, {-60, 100}, {5, 5}, {3.4F, 3}}) {
            Trip trip = new Trip(ends[0], ends[1], 0.2F);
            assertEquals(ends[0], trip.height(0), 1.0E-4);
            assertEquals(ends[1], trip.height(trip.duration()), 1.0E-4);
            assertEquals(ends[1], trip.height(trip.duration() + 50), 1.0E-4);
            double way = Math.signum(ends[1] - ends[0]);
            double lastStep = 0;
            for (int t = 1; t <= trip.duration(); t++) {
                double step = (trip.height(t) - trip.height(t - 1)) * way;
                assertTrue(step >= -1.0E-4, "moved backwards at " + t);
                assertTrue(step <= 0.2 + 1.0E-3, "too fast at " + t + ": " + step);
                assertTrue(Math.abs(step - lastStep) < 0.02, "jerked at " + t);
                lastStep = step;
            }
        }
    }
}
