package com.silencedc.mantahcorp.tracking;

import com.silencedc.mantahcorp.core.FacilityPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class TrackerRecordTest {
    @Test
    void trailGrowsWithDistanceAndNeverTooLong() {
        TrackerRecord tracker = TrackerRecord.fresh(UUID.randomUUID(), true, at(0));
        assertSame(tracker, tracker.movedTo(at(TrackerRecord.STEP - 1)));
        for (int i = 1; i <= 500; i++) {
            tracker = tracker.movedTo(at(i * TrackerRecord.STEP));
        }
        assertEquals(TrackerRecord.MAX_TRAIL, tracker.trail().size());
        assertEquals(at(500 * TrackerRecord.STEP), tracker.trail().getLast());
        assertEquals(at((501 - TrackerRecord.MAX_TRAIL) * TrackerRecord.STEP), tracker.trail().getFirst());
    }

    private static FacilityPos at(double x) {
        return new FacilityPos("minecraft:overworld", x, 64, 0);
    }
}
