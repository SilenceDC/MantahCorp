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
    private static final Member BRAD = new Member(1, false);
    private static final Member DRONE = new Member(1, true);

    @Test
    void everybodyHasRoomAndTheOrderStays() {
        List<Place> places = Column.places(List.of(BRAD, CAR, BRAD, CAR, CAR), 1);
        assertEquals(0, places.get(1).behind());
        assertTrue(places.get(0).behind() < -3, "the first one is in front: " + places);
        assertEquals(places.get(3).behind() + 5 + Column.GAP, places.get(4).behind(), 1e-9);
        for (int i = 1; i < places.size(); i++) {
            assertTrue(places.get(i).behind() > places.get(i - 1).behind() + 3, places.toString());
        }
    }

    @Test
    void dronesFlyBesideTheOthersAndTakeNoRoom() {
        List<Place> with = Column.places(List.of(CAR, DRONE, DRONE, CAR), 0);
        List<Place> without = Column.places(List.of(CAR, CAR), 0);
        assertEquals(without.get(1).behind(), with.get(3).behind(), 1e-9);
        assertEquals(-with.get(1).side(), with.get(2).side(), 1e-9);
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
