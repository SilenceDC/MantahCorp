package com.silencedc.mantahcorp.vehicle;

import com.silencedc.mantahcorp.vehicle.Column.Member;
import com.silencedc.mantahcorp.vehicle.Column.Place;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColumnTest {
    private static final Member CAR = new Member(5, false);
    private static final Member BRAD = new Member(1, true);
    private static final Member DRONE = new Member(1, true);

    @Test
    void carsFormTheLineAndRobotsTakeNoRoom() {
        List<Place> with = Column.places(List.of(BRAD, CAR, BRAD, DRONE, CAR, BRAD, CAR), 1);
        List<Place> without = Column.places(List.of(CAR, CAR, CAR), 0);
        assertEquals(without.get(1), with.get(4));
        assertEquals(without.get(2), with.get(6));
        assertEquals(5 + Column.GAP, with.get(4).behind(), 1e-9);
    }

    @Test
    void robotsGoLeftAndRightOfTheCarBeforeThem() {
        List<Place> places = Column.places(List.of(CAR, CAR, BRAD, DRONE, BRAD, BRAD), 0);
        assertEquals(places.get(1).behind(), places.get(2).behind(), 1e-9);
        assertEquals(-places.get(2).side(), places.get(3).side(), 1e-9);
        for (int i = 2; i < 6; i++) {
            assertEquals(Column.BESIDE, Math.abs(places.get(i).side()), 1e-9);
            assertEquals(places.get(1).behind() + 2.5 + Column.GAP / 2, places.get(i).narrow(), 1e-9);
            for (int k = 2; k < i; k++) {
                assertTrue(places.get(k).side() != places.get(i).side() || places.get(k).behind() != places.get(i).behind(), places.toString());
            }
        }
    }

    @Test
    void sideBySideTheRobotsStandBehindTheirCar() {
        List<Vec3> spots = Column.parking(new Vec3(0, 64, 0), 0, List.of(CAR, CAR, BRAD, DRONE), 0, true);
        assertEquals(spots.get(1).x, (spots.get(2).x + spots.get(3).x) / 2, 1e-4);
        assertTrue(spots.get(2).z < -4, spots.toString());
    }

    @Test
    void parkedCarsStandInARowOrSideBySide() {
        Vec3 goal = new Vec3(100, 64, 100);
        List<Member> cars = List.of(CAR, CAR, CAR);
        // To the south: the others are north of the first one.
        List<Vec3> row = Column.parking(goal, 0, cars, 0, false);
        assertEquals(goal, row.getFirst());
        assertEquals(100 - 2 * (5 + Column.GAP), row.get(2).z, 1e-4);
        assertEquals(100, row.get(2).x, 1e-4);
        List<Vec3> line = Column.parking(goal, 0, cars, 0, true);
        assertEquals(100, line.get(2).z, 1e-4);
        assertEquals(2 * Column.LANE, Math.abs(line.get(2).x - 100), 1e-4);
        // To the west.
        assertTrue(Column.parking(goal, 90, cars, 0, false).get(1).x > 106);
    }
}
