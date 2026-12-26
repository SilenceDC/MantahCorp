package com.silencedc.mantahcorp.tracking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollarRecordTest {
    @Test
    void noNumberOfShocksKills() {
        float health = 40;
        for (int i = 0; i < 1000; i++) {
            health -= CollarRecord.shock(health, 40);
            assertTrue(health >= 24 - 1e-3, "health " + health);
        }
        assertEquals(0, CollarRecord.shock(5, 40));
        assertEquals(4, CollarRecord.shock(40, 40), 1e-5);
    }
}
