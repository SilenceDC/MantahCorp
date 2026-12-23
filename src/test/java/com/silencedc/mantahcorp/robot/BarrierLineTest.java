package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.robot.BarrierLine.Shape;
import com.silencedc.mantahcorp.robot.BarrierLine.Side;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BarrierLineTest {
    private static Vec3 at(double x, double z) {
        return new Vec3(x, 0, z);
    }

    @Test
    void aShapeIsClosedOnlyWhenItEndsWhereItStarted() {
        assertFalse(BarrierLine.shape(List.of(at(0, 0), at(20, 0), at(20, 20))).closed());
        Shape square = BarrierLine.shape(List.of(at(0, 0), at(20, 0), at(20, 20), at(0, 20), at(1, 1)));
        assertTrue(square.closed());
        assertEquals(4, square.corners().size());
        assertEquals(80, square.length(), 1e-6);
    }

    @Test
    void everyCornerGetsADroneAndNoGapIsTooLong() {
        Random random = new Random(11);
        for (int run = 0; run < 500; run++) {
            List<Vec3> marked = new ArrayList<>();
            for (int i = 0; i < 2 + random.nextInt(6); i++) {
                marked.add(at(random.nextInt(60), random.nextInt(60)));
            }
            Shape shape = BarrierLine.shape(marked);
            if (shape.corners().size() < 2) {
                continue;
            }
            int needed = BarrierLine.needed(shape, BarrierLine.LONGEST_GAP);
            for (int drones = needed; drones < needed + 5; drones++) {
                List<Vec3> places = BarrierLine.places(shape, drones);
                assertEquals(drones, places.size());
                assertTrue(places.containsAll(shape.corners()), "a corner is empty");
                for (int i = 0; i < places.size() - (shape.closed() ? 0 : 1); i++) {
                    assertTrue(BarrierLine.flat(places.get(i), places.get((i + 1) % places.size())) <= BarrierLine.LONGEST_GAP + 1e-6, "a gap is too long");
                }
            }
            // Fewer still span the whole line.
            for (int drones = 2; drones < shape.corners().size(); drones++) {
                List<Vec3> places = BarrierLine.places(shape, drones);
                assertEquals(drones, places.size());
                assertTrue(shape.closed() || BarrierLine.flat(places.getLast(), shape.corners().getLast()) < 1e-3);
            }
        }
    }

    /** Runs at random inside a closed shape with a sharp corner, at up to one and a half blocks each tick. */
    @Test
    void nothingGetsOutOfAClosedShape() {
        List<Vec3> corners = List.of(at(0, 0), at(20, 0), at(20, 14), at(10, 5), at(0, 14));
        List<Side> sides = new ArrayList<>();
        for (int i = 0; i < corners.size(); i++) {
            sides.add(new Side(corners.get(i), corners.get((i + 1) % corners.size()), -3, 5));
        }
        for (int run = 0; run < 300; run++) {
            Random random = new Random(run);
            Vec3 here = at(10, 2);
            double heading = random.nextDouble() * Math.PI * 2;
            for (int tick = 0; tick < 600; tick++) {
                heading += (random.nextDouble() - 0.5) * 0.6;
                Vec3 there = here.add(Math.cos(heading) * 1.5, 0, Math.sin(heading) * 1.5);
                here = BarrierLine.hold(here, there, 0.7, sides);
                assertTrue(isInside(here, corners), "run " + run + " got out at " + here);
            }
        }
    }

    @Test
    void anOpenWallCanBeWalkedAroundAndFlownOver() {
        List<Side> wall = List.of(new Side(at(0, 0), at(10, 0), -3, 5));
        assertEquals(at(12, 1), BarrierLine.hold(at(12, -1), at(12, 1), 0.7, wall));
        assertEquals(new Vec3(5, 8, 1), BarrierLine.hold(new Vec3(5, 8, -1), new Vec3(5, 8, 1), 0.7, wall));
        assertTrue(BarrierLine.hold(at(5, -1), at(5, 1), 0.7, wall).z < 0);
        assertTrue(BarrierLine.hold(at(5, 1), at(5, -1), 0.7, wall).z > 0);
    }

    private static boolean isInside(Vec3 p, List<Vec3> corners) {
        boolean inside = false;
        for (int i = 0, j = corners.size() - 1; i < corners.size(); j = i++) {
            Vec3 a = corners.get(i);
            Vec3 b = corners.get(j);
            if (a.z > p.z != b.z > p.z && p.x < (b.x - a.x) * (p.z - a.z) / (b.z - a.z) + a.x) {
                inside = !inside;
            }
        }
        return inside;
    }
}
