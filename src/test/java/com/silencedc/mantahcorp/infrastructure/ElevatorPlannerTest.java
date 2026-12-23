package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.infrastructure.ElevatorPlanner.Leg;
import com.silencedc.mantahcorp.infrastructure.ElevatorPlanner.Shaft;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Two domes a hundred blocks apart, each with an elevator at its airlock down to one corridor. */
class ElevatorPlannerTest {
    private static final Shaft WEST = shaft(1, 0);
    private static final Shaft EAST = shaft(2, 100);

    private static Shaft shaft(int id, double x) {
        return new Shaft(new UUID(0, id), List.of(new Vec3(x, 40, 0), new Vec3(x, 64, 0)));
    }

    private static Optional<Leg> plan(Vec3 from, Vec3 to, Set<UUID> avoid) {
        return ElevatorPlanner.first(from, to, List.of(WEST, EAST), avoid, 128, place -> place.distanceTo(to));
    }

    @Test
    void theElevatorThatComesOutAtTheAirlockIsTaken() {
        // Also from right beside the other one, which leads up to the wrong lobby.
        for (double x : new double[]{2, 30, 60, 98}) {
            assertEquals(Optional.of(new Leg(EAST.id(), 0, 1)), plan(new Vec3(x, 40, 0), new Vec3(120, 64, 0), Set.of()), "from " + x);
            assertEquals(Optional.of(new Leg(WEST.id(), 0, 1)), plan(new Vec3(x, 40, 0), new Vec3(-20, 64, 0), Set.of()), "from " + x);
        }
    }

    @Test
    void theWayBetweenTwoDomesLeadsThroughTheCorridor() {
        assertEquals(Optional.of(new Leg(WEST.id(), 1, 0)), plan(new Vec3(-5, 64, 0), new Vec3(120, 64, 0), Set.of()));
        assertEquals(Optional.of(new Leg(EAST.id(), 1, 0)), plan(new Vec3(105, 64, 0), new Vec3(-20, 64, 0), Set.of()));
    }

    @Test
    void elevatorsThatLedNowhereAreNotTriedAgain() {
        assertEquals(Optional.of(new Leg(WEST.id(), 0, 1)), plan(new Vec3(60, 40, 0), new Vec3(120, 64, 0), Set.of(EAST.id())));
        assertEquals(Optional.empty(), plan(new Vec3(60, 40, 0), new Vec3(120, 64, 0), Set.of(EAST.id(), WEST.id())));
        assertEquals(Optional.empty(), plan(new Vec3(60, 40, 0), new Vec3(20, 40, 0), Set.of(EAST.id())));
    }

    @Test
    void anElevatorThatOnlyLeadsAwayIsNoHelp() {
        assertEquals(Optional.empty(), plan(new Vec3(0, 64, 0), new Vec3(10, 72, 0), Set.of()));
        // But a floor that is only roughly right is better than nothing.
        assertEquals(Optional.of(new Leg(WEST.id(), 0, 1)), plan(new Vec3(0, 40, 0), new Vec3(10, 72, 0), Set.of()));
    }
}
