package com.silencedc.mantahcorp.power;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PowerBalanceTest {
    @Test
    void aGeneratorRunsOnlyAsHardAsItHasTo() {
        PowerBalance idle = PowerBalance.next(12000, 12000, 100, 0, true);
        assertEquals(0, idle.produced());
        assertEquals(0, idle.running());
        assertTrue(idle.on());
        PowerBalance small = PowerBalance.next(12000, 12000, 300, 40, true);
        assertEquals(40, small.produced());
        assertEquals(1, small.running());
        assertEquals(100, PowerBalance.next(0, 12000, 100, 40, true).produced(), "it should charge the battery with the rest");
    }

    @Test
    void batteriesCarryTheFacilityUntilTheyAreEmpty() {
        double stored = 12000;
        boolean on = true;
        int seconds = 0;
        while (on) {
            PowerBalance next = PowerBalance.next(stored, 12000, 0, 100, on);
            stored = next.stored();
            on = next.on();
            seconds++;
            assertTrue(seconds < 1000);
        }
        assertEquals(121, seconds);
    }

    @Test
    void aDarkGridDoesNotFlicker() {
        // Too weak for what hangs on it: it charges, comes back for a while, and does not switch every second.
        double stored = 0;
        boolean on = false;
        int switches = 0;
        for (int second = 0; second < 600; second++) {
            PowerBalance next = PowerBalance.next(stored, 12000, 100, 150, on);
            switches += next.on() != on ? 1 : 0;
            stored = next.stored();
            on = next.on();
        }
        assertTrue(switches >= 2 && switches < 30, "switched " + switches + " times in ten minutes");
    }

    @Test
    void nothingComesFromNothing() {
        assertFalse(PowerBalance.next(0, 0, 0, 0, true).on());
        assertFalse(PowerBalance.next(0, 12000, 0, 5, false).on());
        Random random = new Random(3);
        for (int run = 0; run < 20000; run++) {
            double capacity = random.nextInt(4) * 12000;
            double stored = random.nextDouble() * capacity;
            int most = random.nextInt(5) * 100;
            int demand = random.nextInt(400);
            PowerBalance next = PowerBalance.next(stored, capacity, most, demand, random.nextBoolean());
            assertTrue(next.produced() >= 0 && next.produced() <= most && next.stored() >= 0 && next.stored() <= capacity);
            assertTrue(next.stored() <= stored + next.produced() - (next.on() ? demand : 0) + 1e-6 || next.stored() == 0, "energy out of nothing");
        }
    }
}
