package com.silencedc.mantahcorp.route;

import com.silencedc.mantahcorp.route.RouteSearch.State;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An island like people build them: a cellar with stairs up to the surface, and a corridor of 140 blocks to two elevators. Each
 * comes up in a closed lobby, and leads to one of two buildings nobody can get into from outside.
 */
class RouteSearchTest {
    private static final int GROUND = 80;
    private static final int CELLAR = 50;
    private static final Vec3 MEDBAY = new Vec3(0.5, CELLAR, 0.5);
    private static final Vec3 WEST = new Vec3(-60.5, GROUND, -150.5);
    private static final Vec3 EAST = new Vec3(60.5, GROUND, -150.5);

    private final Map<Long, Byte> blocks = new HashMap<>();
    private final List<Lift> lifts = List.of(
            new Lift(new UUID(0, 1), -16, -153, -5, -147, new int[]{CELLAR, GROUND}, Lift.Walls.NONE),
            new Lift(new UUID(0, 2), 5, -153, 16, -147, new int[]{CELLAR, GROUND}, Lift.Walls.NONE));

    private final Terrain island = new Terrain() {
        @Override
        public byte kind(int x, int y, int z) {
            if (Math.abs(x) > 120 || z < -200 || z > 40) {
                return WATER;
            }
            return blocks.getOrDefault(key(x, y, z), y < GROUND ? FLOOR : OPEN);
        }

        @Override
        public boolean isOutdoors(int x, int y, int z) {
            for (int up = y; up < y + 12; up++) {
                if (kind(x, up, z) != OPEN) {
                    return false;
                }
            }
            return y >= GROUND;
        }
    };

    private static long key(int x, int y, int z) {
        return (long) (x + 1000) << 40 | (long) (z + 1000) << 20 | y;
    }

    private void fill(int x0, int x1, int y0, int y1, int z0, int z1, byte kind) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    blocks.put(key(x, y, z), kind);
                }
            }
        }
    }

    @BeforeEach
    void build() {
        fill(-10, 10, CELLAR, CELLAR + 5, -10, 10, Terrain.OPEN);
        fill(-3, 3, CELLAR, CELLAR + 5, -146, -10, Terrain.OPEN);
        fill(-4, 4, CELLAR, CELLAR + 5, -153, -146, Terrain.OPEN);
        for (int side : new int[]{-1, 1}) {
            int near = side * 5;
            int far = side * 16;
            fill(Math.min(near, far), Math.max(near, far), CELLAR - 1, GROUND + 6, -153, -147, Terrain.OPEN); // The shaft.
            fill(Math.min(side * 4, side * 80), Math.max(side * 4, side * 80), GROUND, GROUND + 7, -154, -146, Terrain.FLOOR);
            fill(Math.min(near, side * 70), Math.max(near, side * 70), GROUND, GROUND + 6, -153, -147, Terrain.OPEN);
        }
        // Stairs from the cellar to the surface, two wide.
        for (int i = 0; i <= GROUND - CELLAR; i++) {
            fill(8, 9, CELLAR + i, GROUND + 3, 11 + i, 11 + i, Terrain.OPEN);
        }
    }

    private RouteSearch search(Vec3 from, Vec3 to, int size, int tall) {
        RouteSearch search = new RouteSearch(island, lifts, from, to, size, tall, 400_000, 0);
        for (int i = 0; i < 1000 && search.state() == State.SEARCHING; i++) {
            search.work(2000);
        }
        return search;
    }

    private void check(Route route, Vec3 from, Vec3 to, int size) {
        assertTrue(route.steps().getFirst().place().distanceTo(from) < 3, "starts at " + route.steps().getFirst());
        assertTrue(route.end().distanceTo(to) < 3, "ends at " + route.end());
        for (int i = 1; i < route.steps().size(); i++) {
            Route.Step last = route.steps().get(i - 1);
            Route.Step step = route.steps().get(i);
            assertTrue(last.ride() != null || step.ride() != null || last.place().distanceTo(step.place()) < 1.8, "jumps from " + last + " to " + step);
        }
    }

    /** The stairs are right there and the way over the surface is shorter, but it ends at a wall. */
    @Test
    void robotAndTruckTakeTheCorridorAndNotTheStairs() {
        for (int[] body : new int[][]{{1, 2}, {1, 3}, {2, 2}, {4, 4}}) {
            for (Vec3 goal : new Vec3[]{WEST, EAST}) {
                RouteSearch search = search(MEDBAY, goal, body[0], body[1]);
                assertEquals(State.FOUND, search.state(), "width " + body[0]);
                check(search.route(), MEDBAY, goal, body[0]);
                assertEquals(1, search.route().rides());
                Route.Ride ride = search.route().steps().stream().filter(step -> step.ride() != null).findFirst().orElseThrow().ride();
                assertEquals(new Route.Ride(lifts.get(goal == WEST ? 0 : 1).id(), CELLAR, GROUND), ride);
            }
        }
    }

    @Test
    void betweenTheBuildingsItGoesDownAndUpAgain() {
        RouteSearch search = search(WEST, EAST, 1, 2);
        assertEquals(State.FOUND, search.state());
        check(search.route(), WEST, EAST, 1);
        assertEquals(2, search.route().rides());
    }

    /** After every ride there is somewhere to go. */
    @Test
    void theGoalMayBeInTheCar() {
        Route route = search(MEDBAY, new Vec3(-10, GROUND, -150), 1, 2).route();
        assertEquals(1, route.rides());
        assertTrue(route.steps().getLast().ride() == null && route.end().y == GROUND, "ends at " + route.end());
    }

    @Test
    void fromOutsideItGoesInThroughTheCellar() {
        Vec3 beside = new Vec3(0.5, GROUND, -158.5);
        RouteSearch search = search(beside, WEST, 1, 2);
        assertEquals(State.FOUND, search.state());
        assertTrue(search.route().steps().stream().anyMatch(step -> step.place().distanceTo(MEDBAY) < 25), "not through the cellar");
    }

    @Test
    void aClosedDoorMeansThereIsNoWay() {
        fill(-3, 3, CELLAR, CELLAR + 5, -70, -70, Terrain.WALL);
        assertEquals(State.NO_WAY, search(MEDBAY, WEST, 1, 2).state());
        blocks.put(key(2, CELLAR, -70), Terrain.OPEN);
        blocks.put(key(2, CELLAR + 1, -70), Terrain.OPEN);
        assertEquals(State.FOUND, search(MEDBAY, WEST, 1, 2).state());
        assertEquals(State.NO_WAY, search(MEDBAY, WEST, 1, 3).state(), "too tall for the hole");
        assertEquals(State.NO_WAY, search(MEDBAY, WEST, 4, 2).state(), "too wide for the hole");
    }

    /** Land that is loaded only when somebody asks for it, and some time later. */
    @Test
    void itWaitsForLandThatIsNotLoadedYet() {
        Set<Long> loaded = new HashSet<>();
        Set<Long> asked = new HashSet<>();
        Terrain slow = new Terrain() {
            @Override
            public boolean isReady(int x, int z) {
                long chunk = key(x >> 4, 0, z >> 4);
                asked.add(chunk);
                return loaded.contains(chunk);
            }

            @Override
            public byte kind(int x, int y, int z) {
                return loaded.contains(key(x >> 4, 0, z >> 4)) ? island.kind(x, y, z) : UNKNOWN;
            }

            @Override
            public boolean isOutdoors(int x, int y, int z) {
                return island.isOutdoors(x, y, z);
            }
        };
        RouteSearch search = new RouteSearch(slow, lifts, MEDBAY, WEST, 1, 2, 400_000, 0);
        for (int i = 0; i < 2000 && search.state() == State.SEARCHING; i++) {
            search.work(1000);
            if (i % 5 == 4) {
                loaded.addAll(asked);
            }
        }
        assertEquals(State.FOUND, search.state());
        check(search.route(), MEDBAY, WEST, 1);
    }

    @Test
    void closeEnoughCountsIfTheGoalItselfCannotBeReached() {
        fill(-6, -4, CELLAR, CELLAR + 3, -6, -4, Terrain.FLOOR);
        Vec3 onTop = new Vec3(-4.5, CELLAR + 4, -4.5);
        assertEquals(State.NO_WAY, search(MEDBAY, onTop, 1, 2).state());
        RouteSearch near = new RouteSearch(island, lifts, MEDBAY, onTop, 1, 2, 400_000, 6);
        near.work(100_000);
        assertEquals(State.FOUND, near.state());
        assertEquals(CELLAR, near.route().end().y, 0.01);
    }

    private State search(Vec3 from, Vec3 to, int size) {
        RouteSearch search = new RouteSearch(island, lifts, from, to, size, 3, 700_000, 0, false);
        for (int i = 0; i < 1000 && search.state() == State.SEARCHING; i++) {
            search.work(1000);
        }
        return search.state();
    }

    /** Terraces two blocks deep for a car, and three for a truck. They stand on the edges while they climb. */
    @Test
    void wideBodiesClimbHills() {
        for (int deep = 2; deep <= 3; deep++) {
            int side = deep == 2 ? 1 : -1;
            for (int i = 0; i < 5; i++) {
                int near = side * (40 + deep * i);
                int far = side * (90 - deep * i);
                fill(Math.min(near, far), Math.max(near, far), GROUND + i, GROUND + i, -80 + deep * i, -20 - deep * i, Terrain.FLOOR);
            }
            for (int size = 1; size <= deep + 1; size++) {
                assertEquals(State.FOUND, search(new Vec3(side * 30.5, GROUND, -50.5), new Vec3(side * 65.5, GROUND + 5, -50.5), size), "size " + size);
            }
        }
    }

    /** A ledge one block wide is nothing to drive over with wheels on both sides. */
    @Test
    void wideBodiesDoNotStraddleALedge() {
        fill(-120, 120, GROUND, GROUND, -100, -100, Terrain.FLOOR);
        assertEquals(State.FOUND, search(new Vec3(30.5, GROUND, -120.5), new Vec3(30.5, GROUND, -80.5), 1));
        assertEquals(State.NO_WAY, search(new Vec3(30.5, GROUND, -120.5), new Vec3(30.5, GROUND, -80.5), 3));
    }
}
