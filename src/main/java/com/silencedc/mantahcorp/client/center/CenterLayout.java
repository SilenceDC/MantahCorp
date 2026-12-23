package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;

/**
 * Where the parts of the command center go, for windows and for walls of monitors of any shape. Plain
 * arithmetic, so tests can try every size.
 *
 * @param compact too small for more than what matters most
 */
public record CenterLayout(int width, int height, boolean compact, Rect bar, Rect rail, Rect body) {
    static final int BAR = 15;
    static final int GAP = 4;
    static final int BUTTON = 14;
    private static final int RAIL = 60;

    public static CenterLayout compute(int width, int height) {
        boolean compact = width < 300 || height < 170;
        Rect bar = new Rect(0, 0, width, BAR);
        Rect rail = new Rect(0, BAR, compact ? 0 : RAIL, height - BAR);
        int left = rail.right() + GAP;
        return new CenterLayout(width, height, compact, bar, rail, new Rect(left, BAR + GAP, width - left - GAP, height - BAR - 2 * GAP));
    }

    public Rect nav(int index, int count) {
        int row = Math.min(24, (rail.height() - GAP) / count);
        return new Rect(rail.x(), rail.y() + GAP + index * row, rail.width() - 1, row - 2);
    }

    /** The left part of a wide page, and what is left of it. In a narrow one they lie on top of each other. */
    static Rect[] split(Rect area, double share, int leastWide) {
        if (area.width() >= leastWide) {
            int first = (int) (area.width() * share);
            return new Rect[]{new Rect(area.x(), area.y(), first, area.height()),
                    new Rect(area.x() + first + GAP, area.y(), area.width() - first - GAP, area.height())};
        }
        return stack(area, (int) (area.height() * share));
    }

    static Rect[] stack(Rect area, int high) {
        int first = Math.clamp(high, 0, Math.max(0, area.height() - GAP));
        return new Rect[]{new Rect(area.x(), area.y(), area.width(), first),
                new Rect(area.x(), area.y() + first + GAP, area.width(), Math.max(0, area.height() - first - GAP))};
    }

    /** Columns of buttons that leave room for their words. */
    static int columns(Rect area) {
        return Math.max(2, area.width() / 62);
    }

    static int rows(Rect area, int buttons) {
        int columns = columns(area);
        return (buttons + columns - 1) / columns;
    }

    public static int gridHeight(Rect area, int buttons) {
        return rows(area, buttons) * (BUTTON + 2) - 2;
    }

    public static Rect cell(Rect area, int index) {
        int columns = columns(area);
        int wide = (area.width() - (columns - 1) * 2) / columns;
        return new Rect(area.x() + index % columns * (wide + 2), area.y() + index / columns * (BUTTON + 2), wide, BUTTON);
    }

    /** The largest picture of this shape in the middle of an area. */
    static Rect fit(Rect area, int shapeX, int shapeY) {
        int wide = Math.min(area.width(), area.height() * shapeX / shapeY);
        int high = wide * shapeY / shapeX;
        return new Rect(area.x() + (area.width() - wide) / 2, area.y() + (area.height() - high) / 2, wide, high);
    }

    /** How many units of the interface a block of the wall shows. Small walls show little, and large ones everything. */
    public static double unitsPerBlock(int wide, int high) {
        int least = Math.min(wide, high);
        int most = Math.max(wide, high);
        double units = Math.max(64.0, 160.0 / least);
        units = Math.min(units, 480.0 / least);
        return Math.min(units, 960.0 / most);
    }

    /** Pixels per unit, so letters are never drawn between pixels. */
    public static int sharpness(int width, int height) {
        return Math.clamp(1920 / Math.max(width, height), 1, 3);
    }
}
