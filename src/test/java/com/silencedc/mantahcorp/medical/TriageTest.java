package com.silencedc.mantahcorp.medical;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TriageTest {
    @Test
    void healthDecides() {
        assertEquals(Triage.HEALTHY, Triage.of(1, false));
        assertEquals(Triage.SCRATCHED, Triage.of(0.8F, false));
        assertEquals(Triage.LIGHT, Triage.of(0.6F, false));
        assertEquals(Triage.SERIOUS, Triage.of(0.4F, false));
        assertEquals(Triage.CRITICAL, Triage.of(0.1F, false));
    }

    @Test
    void illnessNeedsCareEvenWithFullHealth() {
        assertTrue(Triage.of(1, true).needsCare());
        assertFalse(Triage.of(1, true).needsBay());
        assertFalse(Triage.of(0.8F, false).needsCare());
        assertTrue(Triage.of(0.4F, false).needsBay());
    }

    @Test
    void transporterFitsInOneDirectionOrTheOther() {
        assertTrue(BayRecord.fits(5, 9));
        assertTrue(BayRecord.fits(9, 5));
        assertFalse(BayRecord.fits(8, 8));
        assertFalse(BayRecord.fits(4, 20));
        assertFalse(BayRecord.fits(9, 40));
    }
}
