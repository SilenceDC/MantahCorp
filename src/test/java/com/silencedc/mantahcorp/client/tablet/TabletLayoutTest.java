package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.tablet.TabletSection;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabletLayoutTest {
    /** 320x240 is the smallest screen Minecraft's GUI scale ever produces. */
    @Test
    void nothingOverlapsOrLeavesTheScreenAtAnySize() {
        for (int width = 320; width <= 3840; width += 7) {
            for (int height = 240; height <= 2160; height += 7) {
                int rows = 1 + height % 3; // Pages have one to three rows of buttons.
                String size = width + "x" + height;
                TabletLayout layout = TabletLayout.compute(width, height, rows);
                assertTrue(new Rect(0, 0, width, height).encloses(layout.panel()), size);
                for (List<Rect> page : List.of(
                        List.of(layout.header(), layout.nav(), layout.search(), layout.list(), layout.footer()),
                        List.of(layout.header(), layout.nav(), layout.stats(), layout.list(), layout.footer()),
                        List.of(layout.header(), layout.nav(), layout.search(), layout.map(), layout.mapInfo(), layout.footer()))) {
                    for (int i = 0; i < page.size(); i++) {
                        assertTrue(layout.panel().encloses(page.get(i)), size + " part " + i);
                        for (int j = i + 1; j < page.size(); j++) {
                            assertFalse(page.get(i).overlaps(page.get(j)), size + " parts " + i + " and " + j);
                        }
                    }
                }
                assertTrue(layout.nav().encloses(layout.navRow(TabletSection.values().length - 1, TabletSection.values().length)), size);
                for (int column = 0; column < 3; column++) {
                    assertTrue(layout.footer().encloses(layout.footerCell(column, rows - 1, 3)), size);
                    assertFalse(layout.footerCell(column, 0, 3).overlaps(layout.footerCell(column + 1, 0, 3)), size);
                }
                assertTrue(layout.list().height() >= 4 * TabletLayout.LIST_ROW, size + " list too short");
            }
        }
    }
}
