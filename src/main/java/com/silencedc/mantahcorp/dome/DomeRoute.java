package com.silencedc.mantahcorp.dome;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.IntPredicate;

/**
 * The way through or around one dome. A path finder searches block by block and gives up long before it has
 * felt its way around a large dome to the airlock on the other side. The dome knows where its airlocks are,
 * so it can say where to go next. Coordinates count from the middle of the floor.
 */
public final class DomeRoute {
    /** Nothing in the way, a place to go to first, or no airlock that would do. */
    public enum Kind { DIRECT, VIA, SHUT }

    /** @param gate whether the place is in front of a gate, and so level with it */
    public record Step(Kind kind, Vec3 place, boolean gate) {
        public Step(Kind kind, Vec3 place) {
            this(kind, place, false);
        }

        static final Step DIRECT = new Step(Kind.DIRECT, Vec3.ZERO);
        static final Step SHUT = new Step(Kind.SHUT, Vec3.ZERO);

        static Step via(Vec3 place) {
            return new Step(Kind.VIA, place, false);
        }

        static Step gate(Vec3 place) {
            return new Step(Kind.VIA, place, true);
        }
    }

    /**
     * Who is on the way.
     *
     * @param width  how wide a door has to be
     * @param along  its length, so all of it stands clear of a door before it turns
     * @param height how high a door has to be
     * @param close  how close to a place in front of a door counts as being there
     */
    public record Traveller(double width, double along, double height, double close) {
        public Traveller(double width, double along, double height) {
            this(width, along, height, Math.max(2, width));
        }

        /** How far from a door it lines up. */
        double run() {
            return 2.5 + along / 2;
        }
    }

    static final int OUTSIDE = -1;
    static final int INSIDE = -2;
    /** Steps around a dome, in radians. */
    private static final double TURN = 0.5;
    private static final double WALL = 1.5;
    private static final double OTHER_FLOOR = 4;

    private final DomeShape shape;
    private final List<DomeShape.Entrance> tunnels;
    private final double below;
    /** Nobody walks around it: it lies underground, or whoever asks is in a corridor or a room. */
    private final boolean enclosed;

    public DomeRoute(DomeShape shape, List<DomeShape.Entrance> tunnels, double below, boolean enclosed) {
        this.shape = shape;
        this.tunnels = tunnels;
        this.below = below;
        this.enclosed = enclosed;
    }

    /** @param passable whether the doors of a tunnel can be opened, by its number */
    public Step next(Vec3 from, Vec3 to, Traveller who, IntPredicate passable) {
        int here = spot(from);
        int there = spot(to);
        if (here == there) {
            return here == OUTSIDE ? around(from, to) : Step.DIRECT;
        }
        if (here >= 0) {
            // Already in an airlock: out on the side that leads there.
            return Step.gate(there == OUTSIDE ? front(here, who) : back(here, who));
        }
        int tunnel = there >= 0 ? there : choose(from, to, who, passable);
        if (tunnel < 0) {
            return Step.SHUT;
        }
        boolean out = here == INSIDE;
        Vec3 near = out ? back(tunnel, who) : front(tunnel, who);
        if (!linedUp(tunnel, from, out, who) && from.subtract(near).horizontalDistance() > who.close()) {
            Step detour = out ? Step.DIRECT : around(from, near);
            return detour.kind == Kind.VIA ? detour : Step.gate(near);
        }
        return there >= 0 ? Step.DIRECT : Step.gate(out ? front(tunnel, who) : back(tunnel, who));
    }

    /** The number of a tunnel, or inside or outside. */
    int spot(Vec3 at) {
        for (int i = 0; i < tunnels.size(); i++) {
            DomeShape.Entrance e = tunnels.get(i);
            if (along(e, at) > e.from() - 0.5 && along(e, at) < e.to() + 0.5 && Math.abs(across(e, at)) <= e.half() + 1 && at.y > -1.5 && at.y < e.height() + 1) {
                return i;
            }
            // The niche before a wide door lies outside the round wall, but still in the dome.
            if (along(e, at) >= e.mouth() && along(e, at) <= e.from() - 0.5 && Math.abs(across(e, at)) <= e.half() + 1 && at.y > -1.5 && at.y < e.height() + 1) {
                return INSIDE;
            }
        }
        return at.y >= -below && shape.contains(at.x, Math.max(0, at.y), at.z, 0) ? INSIDE : OUTSIDE;
    }

    private int choose(Vec3 from, Vec3 to, Traveller who, IntPredicate passable) {
        int best = -1;
        double shortest = Double.MAX_VALUE;
        for (int i = 0; i < tunnels.size(); i++) {
            DomeShape.Entrance e = tunnels.get(i);
            if (who.width > 2 * e.half() + 1 || who.height > e.height() || !passable.test(i)) {
                continue;
            }
            double length = walk(from, spot(from) == INSIDE ? back(i, who) : front(i, who)) + walk(to, spot(to) == INSIDE ? back(i, who) : front(i, who));
            if (length < shortest) {
                shortest = length;
                best = i;
            }
        }
        return best;
    }

    /** The distance, with a detour around the dome if it is in between. */
    private double walk(Vec3 a, Vec3 b) {
        double straight = a.subtract(b).horizontalDistance();
        return spot(a) == OUTSIDE && spot(b) == OUTSIDE && crosses(a, b, WALL) ? straight * Math.PI / 2 : straight;
    }

    private Vec3 front(int tunnel, Traveller who) {
        return at(tunnels.get(tunnel), tunnels.get(tunnel).to() + who.run());
    }

    private Vec3 back(int tunnel, Traveller who) {
        return at(tunnels.get(tunnel), tunnels.get(tunnel).from() - who.run());
    }

    /** Standing right in front of the door, so the rest of the way is straight. */
    private boolean linedUp(int tunnel, Vec3 at, boolean fromInside, Traveller who) {
        DomeShape.Entrance e = tunnels.get(tunnel);
        double beyond = fromInside ? e.from() - along(e, at) : along(e, at) - e.to();
        // Closer to the door it may be further to the side, or it would turn back halfway.
        double aside = Math.max(0.6, e.half() + 0.5 - who.width / 2) + Math.max(0, who.run() - beyond);
        return Math.abs(at.y) < OTHER_FLOOR && beyond > -1 && beyond < who.run() + 1 && Math.abs(across(e, at)) <= Math.min(aside, e.half() + 1);
    }

    // --- Around the outside ---

    private Step around(Vec3 from, Vec3 to) {
        // A place right beside the wall can only be reached by getting close to it.
        double room = crosses(to, to, WALL) ? 0 : WALL;
        if (enclosed || from.y > shape.height() + 1 || from.y < -12 || !crosses(from, to, room)) {
            return Step.DIRECT;
        }
        double start = Math.atan2(from.z, from.x);
        double way = Math.atan2(to.z, to.x) - start;
        way -= Math.round(way / (Math.PI * 2)) * Math.PI * 2;
        Vec3 next = onRing(start + Math.clamp(way, -TURN, TURN), from.y);
        // Beside a tunnel the first step is away from the dome.
        return Step.via(crosses(from, next, 0) ? onRing(start, from.y) : next);
    }

    private Vec3 onRing(double angle, double y) {
        double ring = ring();
        return new Vec3(Math.cos(angle) * ring, y, Math.sin(angle) * ring);
    }

    /** Clear of all tunnels, also between two places on it. */
    private double ring() {
        double reach = shape.radius();
        for (DomeShape.Entrance e : tunnels) {
            reach = Math.max(reach, Math.hypot(e.to(), e.half() + 1));
        }
        return (reach + 2.5) / Math.cos(TURN / 2);
    }

    /** Whether the straight way leads through the dome or one of its tunnels. */
    private boolean crosses(Vec3 a, Vec3 b, double room) {
        double dx = b.x - a.x;
        double dz = b.z - a.z;
        double length = dx * dx + dz * dz;
        double t = length < 1e-6 ? 0 : Math.clamp(-(a.x * dx + a.z * dz) / length, 0, 1);
        if (Math.hypot(a.x + dx * t, a.z + dz * t) < shape.radius() + 0.5 + room) {
            return true;
        }
        for (DomeShape.Entrance e : tunnels) {
            if (cuts(along(e, a), across(e, a), along(e, b), across(e, b), e.from(), e.to() + 0.5 + room, e.half() + 1 + room / 2)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a line meets the box from {@code low} to {@code high} and {@code half} to both sides. */
    private static boolean cuts(double x1, double y1, double x2, double y2, double low, double high, double half) {
        double enter = 0;
        double leave = 1;
        double[][] sides = {{x1, x2 - x1, low, high}, {y1, y2 - y1, -half, half}};
        for (double[] s : sides) {
            if (Math.abs(s[1]) < 1e-9) {
                if (s[0] < s[2] || s[0] > s[3]) {
                    return false;
                }
                continue;
            }
            double p = (s[2] - s[0]) / s[1];
            double q = (s[3] - s[0]) / s[1];
            enter = Math.max(enter, Math.min(p, q));
            leave = Math.min(leave, Math.max(p, q));
        }
        return enter < leave;
    }

    // --- Tunnels ---

    private static double along(DomeShape.Entrance e, Vec3 at) {
        return at.x * e.direction().getStepX() + at.z * e.direction().getStepZ();
    }

    private static double across(DomeShape.Entrance e, Vec3 at) {
        return at.x * e.direction().getStepZ() - at.z * e.direction().getStepX();
    }

    private static Vec3 at(DomeShape.Entrance e, double along) {
        return new Vec3(e.direction().getStepX() * along, 0, e.direction().getStepZ() * along);
    }
}
