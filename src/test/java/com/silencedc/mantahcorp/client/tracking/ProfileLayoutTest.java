package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileLayoutTest {
    @Test
    void nothingOverlapsOrLeavesTheScreenAtAnySize() {
        for (int width = 320; width <= 3840; width += 7) {
            for (int height = 240; height <= 2160; height += 7) {
                for (int rows = 1; rows <= 2; rows++) {
                    String size = width + "x" + height + " with " + rows;
                    ProfileLayout layout = ProfileLayout.compute(width, height, rows);
                    assertTrue(new Rect(0, 0, width, height).encloses(layout.panel()), size);
                    List<Rect> parts = List.of(layout.header(), layout.name(), layout.save(), layout.figure(7), layout.facts(7), layout.right(), layout.buttons());
                    for (int i = 0; i < parts.size(); i++) {
                        assertTrue(layout.panel().encloses(parts.get(i)), size + " part " + i);
                        for (int j = i + 1; j < parts.size(); j++) {
                            assertFalse(parts.get(i).overlaps(parts.get(j)), size + " parts " + i + " and " + j);
                        }
                    }
                    assertTrue(layout.buttons().encloses(layout.button(rows - 1, 1, 2)), size);
                    assertTrue(layout.figure(7).height() >= 40, size + ": no room for the figure");
                }
            }
        }
    }

    @Test
    void mapKeepsWhatIsUnderTheMouse() {
        Rect area = new Rect(40, 30, 200, 120);
        MapProjection map = new MapProjection(area, 1000, -500, 2);
        assertEquals(140, map.screenX(1000), 1e-9);
        assertEquals(1000, map.worldX(map.screenX(1000)), 1e-9);
        MapProjection closer = map.zoomed(0.5, 70, 50);
        assertEquals(map.worldX(70), closer.worldX(70), 1e-9);
        assertEquals(map.worldZ(50), closer.worldZ(50), 1e-9);
        assertEquals(map.worldX(70), map.movedBy(10, 0).worldX(80), 1e-9);
        assertEquals(2, MapProjection.scaleFor(390, 100, area));
        assertEquals(8, MapProjection.scaleFor(100000, 100, area));
    }
}
