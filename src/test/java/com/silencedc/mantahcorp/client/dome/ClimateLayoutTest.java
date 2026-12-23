package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClimateLayoutTest {
    @Test
    void nothingOverlapsOrLeavesTheScreenAtAnySize() {
        for (int width = 320; width <= 3840; width += 7) {
            for (int height = 240; height <= 2160; height += 7) {
                String size = width + "x" + height;
                ClimateLayout layout = ClimateLayout.compute(width, height);
                assertTrue(new Rect(0, 0, width, height).encloses(layout.panel()), size);
                List<Rect> parts = List.of(layout.header(), layout.temperature(), layout.pictures(), layout.status(), layout.controls());
                for (int i = 0; i < parts.size(); i++) {
                    assertTrue(layout.panel().encloses(parts.get(i)), size + " part " + i);
                    for (int j = i + 1; j < parts.size(); j++) {
                        assertFalse(parts.get(i).overlaps(parts.get(j)), size + " parts " + i + " and " + j);
                    }
                }
                assertTrue(layout.row() >= 16, size + ": buttons too small");
                assertTrue(layout.status().height() >= 10, size + ": no room for the status");
                assertTrue(layout.controls().encloses(layout.control(ClimateLayout.ROWS - 1, 2, 3)), size);
                assertTrue(layout.pictures().encloses(layout.picture(5, 6)) && layout.picture(5, 6).height() >= 24, size);
            }
        }
    }
}
