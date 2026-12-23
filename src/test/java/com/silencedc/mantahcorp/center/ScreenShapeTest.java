package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.center.ScreenShape.Rectangle;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenShapeTest {
    @Test
    void everyRectangleUpToTheLargestIsOneScreen() {
        for (int width = 1; width <= ScreenShape.MOST; width++) {
            for (int height = 1; height <= ScreenShape.MOST; height++) {
                boolean[][] wall = new boolean[height][width];
                for (boolean[] row : wall) {
                    Arrays.fill(row, true);
                }
                assertEquals(List.of(new Rectangle(0, 0, width, height)), ScreenShape.screens(wall));
            }
        }
    }

    @Test
    void longWallIsDivided() {
        boolean[][] wall = new boolean[2][45];
        for (boolean[] row : wall) {
            Arrays.fill(row, true);
        }
        assertEquals(List.of(new Rectangle(0, 0, 20, 2), new Rectangle(20, 0, 20, 2), new Rectangle(40, 0, 5, 2)), ScreenShape.screens(wall));
    }

    /** Whatever the shape: every block belongs to exactly one screen, and gaps belong to none. */
    @Test
    void anyShapeIsCoveredExactlyOnce() {
        Random random = new Random(10);
        for (int run = 0; run < 400; run++) {
            boolean[][] wall = new boolean[1 + random.nextInt(24)][1 + random.nextInt(24)];
            for (boolean[] row : wall) {
                for (int column = 0; column < row.length; column++) {
                    row[column] = random.nextInt(8) > 0;
                }
            }
            boolean[][] covered = new boolean[wall.length][wall[0].length];
            int before = Integer.MAX_VALUE;
            for (Rectangle screen : ScreenShape.screens(wall)) {
                assertTrue(screen.width() <= ScreenShape.MOST && screen.height() <= ScreenShape.MOST && screen.area() <= before);
                before = screen.area();
                for (int row = screen.bottom(); row < screen.bottom() + screen.height(); row++) {
                    for (int column = screen.left(); column < screen.left() + screen.width(); column++) {
                        assertTrue(wall[row][column]);
                        assertFalse(covered[row][column]);
                        covered[row][column] = true;
                    }
                }
            }
            assertTrue(Arrays.deepEquals(wall, covered));
        }
    }
}
