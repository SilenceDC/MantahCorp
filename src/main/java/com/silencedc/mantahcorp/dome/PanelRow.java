package com.silencedc.mantahcorp.dome;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the panels about dinosaurs hang: side by side along the back of the dome, high enough to walk below
 * and always inside the sky. Coordinates count from the middle of the floor. Plain arithmetic, so tests can
 * prove it for every size of dome.
 */
public final class PanelRow {
    /** More would go around the whole dome. */
    public static final int MOST = 8;
    /** Height of a panel for every block of its width. */
    public static final double SHAPE = 0.65;
    private static final double LOWEST = 2.4;
    private static final double FROM_SKY = 1.6;
    private static final double WIDEST_ROW = Math.toRadians(300);
    private static final double GAP = 0.06;

    /**
     * One panel, seen from the middle of the dome.
     *
     * @param angle around the dome, as in {@code x = sin(angle), z = cos(angle)}
     * @param y     the height of its middle
     */
    public record Place(double angle, double out, double y, double width, double height) {
        public double x() {
            return Math.sin(angle) * out;
        }

        public double z() {
            return Math.cos(angle) * out;
        }
    }

    /** @param back the direction the middle of the row lies in, as an angle */
    public static List<Place> places(DomeShape shape, double back, int count) {
        if (count <= 0) {
            return List.of();
        }
        double out = shape.radius() * 0.72;
        double width = Math.min(shape.radius() * 0.42, 24);
        // Smaller until all fit beside each other and below the sky.
        while (width > 1 && (step(width, out) * count > WIDEST_ROW || top(shape, out, width) - width * SHAPE < LOWEST)) {
            width *= 0.95;
        }
        double step = step(width, out);
        double height = width * SHAPE;
        // In a tall dome they do not hang from the ceiling but where one can read them.
        double y = Math.min(top(shape, out, width), LOWEST + height + shape.height() * 0.3) - height / 2;
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            places.add(new Place(back + (i - (count - 1) / 2.0) * step, out, y, width, height));
        }
        return places;
    }

    private static double step(double width, double out) {
        return 2 * Math.atan(width / 2 / out) + GAP;
    }

    /** The highest place for the upper corners, which are farther out than the middle. */
    private static double top(DomeShape shape, double out, double width) {
        double corner = Math.sqrt(out * out + width * width / 4);
        double top = shape.height();
        while (top > 0 && !shape.contains(corner, top, 0, -FROM_SKY)) {
            top -= 0.1;
        }
        return top;
    }

    private PanelRow() {}
}
