package com.silencedc.mantahcorp.dome;

import com.silencedc.mantahcorp.dome.DomeRoute.Kind;
import com.silencedc.mantahcorp.dome.DomeRoute.Step;
import com.silencedc.mantahcorp.dome.DomeRoute.Traveller;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DomeRouteTest {
    private static final Traveller BRAD = new Traveller(0.95, 0.95, 1.35);
    private static final Traveller TRUCK = new Traveller(3.8, 7.4, 1.3);

    /** Walks straight to wherever it is told next, and must never go through the wall. */
    @Test
    void everybodyGetsEverywhereThroughTheDoors() {
        Random random = new Random(7);
        for (int radius : new int[]{8, 12, 17, 24, 48, 100}) {
            for (DomeEntrances entrances : DomeEntrances.values()) {
                DomeShape shape = new DomeShape(radius, Math.max(8, radius));
                if (!shape.fits(entrances)) {
                    continue;
                }
                DomeRoute route = new DomeRoute(shape, shape.entrances(entrances, Direction.EAST), 4, false);
                for (int i = 0; i < 400; i++) {
                    Traveller who = entrances != DomeEntrances.PEOPLE && i % 2 == 0 ? TRUCK : BRAD;
                    walk(route, somewhere(random, route, radius), somewhere(random, route, radius), who, shape + " " + entrances + " " + who);
                }
            }
        }
    }

    /** Dinosaurs stop a little short of where they are sent. That has to do, or they wait in front of an open gate forever. */
    @Test
    void imprecisePlaceInFrontOfTheGateIsGoodEnough() {
        DomeShape shape = new DomeShape(16, 16);
        DomeRoute route = new DomeRoute(shape, shape.entrances(DomeEntrances.LARGE, Direction.EAST), 4, false);
        Traveller raptor = new Traveller(0.9, 0.9, 1.7, 3.2);
        Step step = route.next(new Vec3(33.2, 0, 2.1), Vec3.ZERO, raptor, tunnel -> true);
        assertTrue(step.kind() == Kind.VIA && step.place().x < 16, "sent to " + step);
    }

    private static Vec3 somewhere(Random random, DomeRoute route, int radius) {
        double angle = random.nextDouble() * Math.PI * 2;
        // Not right at the wall, where nobody fits.
        double out = random.nextBoolean() ? random.nextDouble() * (radius - 3) : radius + 3 + random.nextDouble() * 60;
        return new Vec3(Math.cos(angle) * out, 0, Math.sin(angle) * out);
    }

    private static void walk(DomeRoute route, Vec3 from, Vec3 to, Traveller who, String what) {
        Vec3 at = from;
        double gone = 0;
        while (at.subtract(to).horizontalDistance() > 0.5) {
            Step step = route.next(at, to, who, tunnel -> true);
            assertTrue(step.kind() != Kind.SHUT, what + ": no way from " + from + " to " + to);
            Vec3 next = step.kind() == Kind.VIA ? step.place() : to;
            Vec3 way = next.subtract(at);
            Vec3 moved = way.horizontalDistance() < 0.4 ? next : at.add(way.normalize().scale(0.4));
            int before = route.spot(at);
            int after = route.spot(moved);
            assertTrue(before == after || before >= 0 || after >= 0, what + ": through the wall at " + moved + " on the way from " + from + " to " + to);
            at = moved;
            gone += 0.4;
            assertTrue(gone < 4000, what + ": walks in circles at " + at + " from " + from + " to " + to);
        }
    }

    @Test
    void onlyDoorsThatOpenAndFitAreUsed() {
        DomeShape shape = new DomeShape(24, 16);
        DomeRoute route = new DomeRoute(shape, shape.entrances(DomeEntrances.BOTH, Direction.EAST), 4, false);
        Vec3 outside = new Vec3(-60, 0, 0); // Right in front of the small door.
        assertTrue(route.next(outside, Vec3.ZERO, BRAD, tunnel -> true).place().x < 0);
        Step gate = route.next(outside, Vec3.ZERO, TRUCK, tunnel -> true);
        assertTrue(gate.kind() == Kind.VIA && Math.abs(gate.place().z) > 1, "straight through the dome: " + gate);
        assertEquals(Kind.SHUT, route.next(outside, Vec3.ZERO, TRUCK, tunnel -> tunnel == 1).kind());
        assertEquals(Kind.SHUT, route.next(Vec3.ZERO, outside, BRAD, tunnel -> false).kind());
        assertEquals(Kind.DIRECT, route.next(outside, new Vec3(-60, 0, 40), BRAD, tunnel -> true).kind());
        assertEquals(Kind.DIRECT, route.next(Vec3.ZERO, new Vec3(10, 0, 4), BRAD, tunnel -> true).kind());
    }

    /** In a corridor under the dome, or in a lobby at its gate, nobody can go around it. */
    @Test
    void nobodyIsSentAroundTheDomeFromIndoors() {
        DomeShape shape = new DomeShape(16, 16);
        DomeRoute route = new DomeRoute(shape, shape.entrances(DomeEntrances.LARGE, Direction.EAST), 4, true);
        for (Vec3 from : new Vec3[]{new Vec3(-14, -7, 0), new Vec3(8, -7, 0), new Vec3(35, -7, 1), new Vec3(31, 0, 3), new Vec3(40, 0, -2)}) {
            Step step = route.next(from, Vec3.ZERO, TRUCK, tunnel -> true);
            assertTrue(step.kind() == Kind.VIA && step.gate() && Math.abs(step.place().z) < 0.1, "from " + from + " sent to " + step);
        }
        // Another dome overhead is none of its business.
        assertEquals(Kind.DIRECT, route.next(new Vec3(-40, -7, 0), new Vec3(60, -7, 0), TRUCK, tunnel -> true).kind());
    }
}
