package com.silencedc.mantahcorp.robot;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The geometry of a wall of drones: where they hover along a line, and how a side of it is kept. */
public final class BarrierLine {
    public static final int MOST_DRONES = 40;
    /** No two neighbours are asked to be farther apart than this. */
    public static final double LONGEST_GAP = 16;
    /** Closing a shape does not need a perfect click. */
    private static final double CLOSES_WITHIN = 3;

    /** Corners in order. A closed line goes on from the last to the first. */
    public record Shape(List<Vec3> corners, boolean closed) {
        private int sides() {
            return closed ? corners.size() : corners.size() - 1;
        }

        private Vec3 corner(int index) {
            return corners.get(index % corners.size());
        }

        public double length() {
            double length = 0;
            for (int i = 0; i < sides(); i++) {
                length += flat(corner(i), corner(i + 1));
            }
            return length;
        }
    }

    /** One stretch of energy between two drones that hold it up. */
    public record Side(Vec3 from, Vec3 to, double bottom, double top) {
        private double along(double x, double z) {
            double dx = to.x - from.x;
            double dz = to.z - from.z;
            return ((x - from.x) * dx + (z - from.z) * dz) / (dx * dx + dz * dz);
        }

        /** How far to the left of it a place is. Negative on the right. */
        private double beside(double x, double z) {
            double dx = to.x - from.x;
            double dz = to.z - from.z;
            return ((z - from.z) * dx - (x - from.x) * dz) / Math.sqrt(dx * dx + dz * dz);
        }

        private boolean isHigh(double y) {
            return y > bottom && y < top;
        }

        public boolean separates(Vec3 a, Vec3 b) {
            double before = beside(a.x, a.z);
            double after = beside(b.x, b.z);
            if (before > 0 == after > 0 || !isHigh(Math.min(a.y, b.y))) {
                return false;
            }
            double part = before / (before - after);
            double t = along(a.x + (b.x - a.x) * part, a.z + (b.z - a.z) * part);
            return t >= 0 && t <= 1;
        }
    }

    /** Points that somebody marked. The shape is closed if the last one is back at the first. */
    public static Shape shape(List<Vec3> marked) {
        List<Vec3> corners = new ArrayList<>();
        for (Vec3 point : marked) {
            if (corners.isEmpty() || flat(corners.getLast(), point) >= 1) {
                corners.add(point);
            }
        }
        boolean closed = corners.size() > 3 && flat(corners.getFirst(), corners.getLast()) <= CLOSES_WITHIN;
        if (closed) {
            corners.removeLast();
        }
        return new Shape(List.copyOf(corners), closed);
    }

    /** The fewest drones that hold every corner and leave no gap longer than this. */
    public static int needed(Shape shape, double gap) {
        int drones = shape.closed ? 0 : 1;
        for (int i = 0; i < shape.sides(); i++) {
            drones += Math.max(1, (int) Math.ceil(flat(shape.corner(i), shape.corner(i + 1)) / gap - 1e-6));
        }
        return drones;
    }

    /** Places in order along the line: one at every corner, the others where the gaps are longest. Too few share the whole length evenly. */
    public static List<Vec3> places(Shape shape, int drones) {
        List<Vec3> places = new ArrayList<>();
        if (drones < shape.corners.size()) {
            double step = shape.length() / (shape.closed ? drones : Math.max(1, drones - 1));
            for (int i = 0; i < drones; i++) {
                places.add(at(shape, step * i));
            }
            return places;
        }
        int[] parts = new int[shape.sides()];
        Arrays.fill(parts, 1);
        for (int left = drones - shape.corners.size(); left > 0; left--) {
            int longest = 0;
            for (int i = 1; i < parts.length; i++) {
                if (flat(shape.corner(i), shape.corner(i + 1)) / parts[i] > flat(shape.corner(longest), shape.corner(longest + 1)) / parts[longest] + 1e-6) {
                    longest = i;
                }
            }
            parts[longest]++;
        }
        for (int i = 0; i < parts.length; i++) {
            for (int k = 0; k < parts[i]; k++) {
                places.add(shape.corner(i).lerp(shape.corner(i + 1), (double) k / parts[i]));
            }
        }
        if (!shape.closed) {
            places.add(shape.corners.getLast());
        }
        return places;
    }

    private static Vec3 at(Shape shape, double distance) {
        for (int i = 0; i < shape.sides(); i++) {
            double side = flat(shape.corner(i), shape.corner(i + 1));
            if (distance <= side + 1e-6) {
                return shape.corner(i).lerp(shape.corner(i + 1), Math.min(1, distance / side));
            }
            distance -= side;
        }
        return shape.corner(shape.sides());
    }

    /** Where something that went from one place to another may really be. Its height is not changed. */
    public static Vec3 hold(Vec3 before, Vec3 now, double radius, List<Side> sides) {
        Vec3 allowed = now;
        // Twice, because in a corner one side can push into the other.
        for (int round = 0; round < 2; round++) {
            for (Side side : sides) {
                boolean crossed = side.separates(before, allowed);
                double t = side.along(allowed.x, allowed.z);
                double beside = side.beside(allowed.x, allowed.z);
                if (!crossed && (Math.abs(beside) >= radius || t < 0 || t > 1 || !side.isHigh(allowed.y))) {
                    continue;
                }
                double own = side.beside(before.x, before.z) > 0 ? radius : -radius;
                double length = flat(side.from, side.to);
                double push = own - beside;
                allowed = allowed.add(-(side.to.z - side.from.z) / length * push, 0, (side.to.x - side.from.x) / length * push);
            }
        }
        for (Side side : sides) {
            if (side.separates(before, allowed)) {
                return new Vec3(before.x, now.y, before.z);
            }
        }
        return allowed;
    }

    static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private BarrierLine() {}
}
