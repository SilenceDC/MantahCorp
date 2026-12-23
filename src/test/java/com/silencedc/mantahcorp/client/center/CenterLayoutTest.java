package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.center.ScreenShape;
import com.silencedc.mantahcorp.center.ScreenState.Page;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CenterLayoutTest {
    @Test
    void windowsOfAnySizeHaveRoomForEverything() {
        for (int width = 320; width <= 3840; width += 13) {
            for (int height = 240; height <= 2160; height += 11) {
                CenterLayout layout = CenterLayout.compute(width, height);
                assertFalse(layout.compact());
                check(layout, width + "x" + height);
                // Sixteen buttons are the most a page has, and there must be a map left above them.
                int buttons = CenterLayout.gridHeight(layout.body(), 18);
                assertTrue(layout.body().height() - buttons > 100, width + "x" + height + " leaves " + (layout.body().height() - buttons));
                for (int i = 0; i < 16; i++) {
                    Rect cell = CenterLayout.cell(layout.body(), i);
                    assertTrue(layout.body().encloses(cell) && cell.width() >= 56);
                    for (int j = 0; j < i; j++) {
                        assertFalse(cell.overlaps(CenterLayout.cell(layout.body(), j)));
                    }
                }
            }
        }
    }

    @Test
    void wallsOfEveryShapeAreSharpAndNeverTooLarge() {
        for (int wide = 1; wide <= ScreenShape.MOST; wide++) {
            for (int high = 1; high <= ScreenShape.MOST; high++) {
                double units = CenterLayout.unitsPerBlock(wide, high);
                int width = (int) Math.round(wide * units);
                int height = (int) Math.round(high * units);
                String size = wide + "x" + high + " is " + width + "x" + height;
                assertTrue(width <= 960 && height <= 960 && Math.min(width, height) >= 48, size);
                int pixels = Math.max(width, height) * CenterLayout.sharpness(width, height);
                assertTrue(pixels <= 1920 && pixels >= 480, size + ", " + pixels + " pixels");
                check(CenterLayout.compute(width, height), size);
            }
        }
    }

    private static void check(CenterLayout layout, String size) {
        Rect all = new Rect(0, 0, layout.width(), layout.height());
        assertTrue(all.encloses(layout.bar()) && all.encloses(layout.rail()) && all.encloses(layout.body()), size);
        assertTrue(layout.body().width() > 0 && layout.body().height() > 0, size);
        assertFalse(layout.body().overlaps(layout.bar()) || layout.body().overlaps(layout.rail()) || layout.bar().overlaps(layout.rail()), size);
        if (!layout.compact()) {
            int count = Page.values().length;
            assertTrue(layout.rail().encloses(layout.nav(count - 1, count)) && layout.nav(0, count).height() >= 10, size);
            assertFalse(layout.nav(0, count).overlaps(layout.nav(1, count)), size);
        }
        for (Rect[] parts : new Rect[][]{CenterLayout.split(layout.body(), 0.5, 220), CenterLayout.stack(layout.body(), layout.body().height() / 2)}) {
            assertTrue(layout.body().encloses(parts[0]) && !parts[0].overlaps(parts[1]), size);
        }
    }
}
