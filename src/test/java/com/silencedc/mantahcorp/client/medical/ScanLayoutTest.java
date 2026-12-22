package com.silencedc.mantahcorp.client.medical;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScanLayoutTest {
    @Test
    void nothingOverlapsOrLeavesTheScreenAtAnySize() {
        for (int width = 320; width <= 3840; width += 7) {
            for (int height = 240; height <= 2160; height += 7) {
                String size = width + "x" + height;
                ScanLayout layout = ScanLayout.compute(width, height);
                assertTrue(new Rect(0, 0, width, height).encloses(layout.panel()), size);
                List<Rect> parts = List.of(layout.header(), layout.figure(), layout.facts(), layout.advice(), layout.buttons());
                for (int i = 0; i < parts.size(); i++) {
                    assertTrue(layout.panel().encloses(parts.get(i)), size + " part " + i);
                    for (int j = i + 1; j < parts.size(); j++) {
                        assertFalse(parts.get(i).overlaps(parts.get(j)), size + " parts " + i + " and " + j);
                    }
                }
                assertTrue(layout.facts().bottom() + 1 >= layout.line(ScanLayout.LINES - 1).bottom(), size + ": not every line fits");
                assertTrue(layout.buttons().encloses(layout.button(2, 3)), size);
            }
        }
    }
}
