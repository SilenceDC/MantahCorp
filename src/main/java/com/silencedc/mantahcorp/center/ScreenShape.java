package com.silencedc.mantahcorp.center;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds the screens in a wall of monitor blocks. Plain arithmetic, so tests can try every shape. The largest
 * full rectangle becomes one screen, then the largest in what is left, until every block belongs to one.
 */
public final class ScreenShape {
    /** Blocks to a side. */
    public static final int MOST = 20;

    /** Left and bottom count from zero, like the grid they were found in. */
    public record Rectangle(int left, int bottom, int width, int height) {
        public int area() {
            return width * height;
        }
    }

    /** @param wall true where a monitor block is, by row from the bottom and then by column */
    public static List<Rectangle> screens(boolean[][] wall) {
        boolean[][] left = new boolean[wall.length][];
        for (int row = 0; row < wall.length; row++) {
            left[row] = wall[row].clone();
        }
        List<Rectangle> found = new ArrayList<>();
        for (Rectangle next = largest(left); next != null; next = largest(left)) {
            found.add(next);
            for (int row = next.bottom; row < next.bottom + next.height; row++) {
                for (int column = next.left; column < next.left + next.width; column++) {
                    left[row][column] = false;
                }
            }
        }
        return found;
    }

    /** Null if nothing is left. Of equal ones the wider, then the lower, then the one to the left. */
    private static Rectangle largest(boolean[][] wall) {
        Rectangle best = null;
        int columns = wall.length == 0 ? 0 : wall[0].length;
        int[] tall = new int[columns]; // How many blocks stand on top of each other, down from this row.
        for (int row = 0; row < wall.length; row++) {
            for (int column = 0; column < columns; column++) {
                tall[column] = wall[row][column] ? Math.min(tall[column] + 1, MOST) : 0;
            }
            for (int column = 0; column < columns; column++) {
                int height = tall[column];
                for (int width = 1; width <= MOST && column + width <= columns && height > 0; width++) {
                    height = Math.min(height, tall[column + width - 1]);
                    if (height == 0) {
                        break;
                    }
                    Rectangle here = new Rectangle(column, row - height + 1, width, height);
                    if (best == null || here.area() > best.area() || here.area() == best.area() && here.width > best.width) {
                        best = here;
                    }
                }
            }
        }
        return best;
    }

    private ScreenShape() {}
}
