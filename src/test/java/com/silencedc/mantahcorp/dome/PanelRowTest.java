package com.silencedc.mantahcorp.dome;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelRowTest {
    @Test
    void panelsHangInsideTheSkyBesideEachOther() {
        for (int radius = DomeShape.MIN_RADIUS; radius <= DomeShape.MAX_RADIUS; radius++) {
            for (int height = DomeShape.MIN_HEIGHT; height <= DomeShape.MAX_HEIGHT; height += 3) {
                DomeShape shape = new DomeShape(radius, height);
                for (int count = 1; count <= PanelRow.MOST; count++) {
                    String what = shape + " with " + count;
                    List<PanelRow.Place> places = PanelRow.places(shape, 1, count);
                    assertTrue(places.size() == count, what);
                    for (int i = 0; i < count; i++) {
                        PanelRow.Place p = places.get(i);
                        assertTrue(p.width() >= 2, what + ": only " + p.width() + " wide");
                        assertTrue(p.y() - p.height() / 2 >= 2.2, what + ": hangs too low");
                        double corner = Math.hypot(p.out(), p.width() / 2);
                        assertTrue(shape.contains(corner, p.y() + p.height() / 2, 0, -1.4), what + ": in the glass");
                        if (i > 0) {
                            double half = Math.atan(p.width() / 2 / p.out());
                            assertTrue(p.angle() - places.get(i - 1).angle() > 2 * half, what + ": they overlap");
                        }
                    }
                    double around = places.getLast().angle() - places.getFirst().angle() + 2 * Math.atan(places.getFirst().width() / 2 / places.getFirst().out());
                    assertTrue(around < Math.PI * 2, what + ": the row bites its tail");
                }
            }
        }
    }
}
