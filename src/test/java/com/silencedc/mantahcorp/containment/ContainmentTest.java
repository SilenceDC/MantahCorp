package com.silencedc.mantahcorp.containment;

import com.silencedc.mantahcorp.containment.ContainmentMonitor.Change;
import com.silencedc.mantahcorp.core.FacilityPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainmentTest {
    @Test
    void escapeAndReturnNeedThreeSamplesInARow() {
        ContainmentMonitor monitor = new ContainmentMonitor(false);
        assertEquals(Change.NONE, monitor.sample(false));
        assertEquals(Change.NONE, monitor.sample(false));
        assertEquals(Change.NONE, monitor.sample(true)); // Back inside: the count restarts.
        assertEquals(Change.NONE, monitor.sample(false));
        assertEquals(Change.NONE, monitor.sample(false));
        assertEquals(Change.ESCAPED, monitor.sample(false));
        assertEquals(Change.NONE, monitor.sample(false));
        assertEquals(Change.NONE, monitor.sample(true));
        assertEquals(Change.NONE, monitor.sample(true));
        assertEquals(Change.RETURNED, monitor.sample(true));
    }

    @Test
    void knownEscapeIsNotReportedAgainAfterRestart() {
        ContainmentMonitor monitor = new ContainmentMonitor(true);
        for (int i = 0; i < 10; i++) {
            assertEquals(Change.NONE, monitor.sample(false));
        }
    }

    @Test
    void areaIncludesItsEdgeBlocksOnly() {
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), "a", "w", 10, 70, 10, 0, 60, -5);
        assertTrue(area.contains(new FacilityPos("w", 10.99, 70.5, -5)));
        assertFalse(area.contains(new FacilityPos("w", 11, 65, 0)));
        assertFalse(area.contains(new FacilityPos("w", -0.01, 65, 0)));
        assertFalse(area.contains(new FacilityPos("other", 5, 65, 0)));
    }
}
