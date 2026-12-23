package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.facility.Elevators.Ride;
import com.silencedc.mantahcorp.route.Route;
import com.silencedc.mantahcorp.route.RouteSearch.State;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells whoever leads a dinosaur where it should walk next. Those who lead ask again and again, and it does not matter who
 * of them does. On the way through an elevator this calls the car, holds it, and sends it off with the dinosaur in it.
 */
public final class Guide {
    /** Nobody has led it for this long. */
    private static final int FORGET = 1200;
    private static final int AHEAD = 7;
    /** Farther from the route than this it comes back to it first, or it would cut a corner and get caught there. */
    private static final double ASIDE = 3;
    private static final double SAME_FLOOR = 2.5;
    /** It is asked for a way at once if home is farther than this, and otherwise if it gets no further. */
    private static final double CLOSE_BY = 12;
    private static final int STUCK_FOR = 100;
    private static final int RIDE_AT_MOST = 2400;
    private static final int ASK_AGAIN = 400;

    private static final class Tour {
        final Vec3 goal;
        WayFinder.Search search;
        Route route;
        int at;
        Ride ride;
        boolean arrived;
        boolean rode;
        long since;
        long seen;
        long stuckSince;
        Vec3 last;
        long askAt;
        long accompanyAt;
        /** Asked, and there is none. */
        boolean noWay;
        boolean unknown;

        Tour(Vec3 goal) {
            this.goal = goal;
        }
    }

    private final Facility facility;
    private final Map<UUID, Tour> tours = new HashMap<>();

    Guide(Facility facility) {
        this.facility = facility;
    }

    private Tour tour(Entity dinosaur, Vec3 to) {
        long now = facility.now();
        tours.values().removeIf(tour -> now - tour.seen > FORGET || now < tour.seen);
        Tour tour = tours.get(dinosaur.getUUID());
        if (tour == null || tour.goal.distanceTo(to) > 6 || Math.abs(tour.goal.y - to.y) > SAME_FLOOR) {
            tour = new Tour(to);
            tours.put(dinosaur.getUUID(), tour);
        }
        tour.seen = now;
        return tour;
    }

    /** Where it should walk now to get to a place in the end. The very same place means that it is close by. */
    public Vec3 lead(Entity dinosaur, Vec3 to) {
        Vec3 next = next(dinosaur, to);
        Tour tour = tours.get(dinosaur.getUUID());
        if (tour != null) {
            tour.last = next;
        }
        return next;
    }

    private Vec3 next(Entity dinosaur, Vec3 to) {
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.flying() || reading.marine()) {
            return facility.routes().lead(dinosaur, to);
        }
        long now = facility.now();
        Tour tour = tour(dinosaur, to);
        if (facility.elevators().isCarrying(dinosaur)) {
            return dinosaur.position();
        }
        look(tour, dinosaur, to, now);
        if (tour.unknown || tour.noWay) {
            return facility.routes().lead(dinosaur, to); // The old way: from dome to dome, as the crow flies.
        }
        if (tour.route == null) {
            return tour.search != null && !isCloseBy(dinosaur, to) ? dinosaur.position() : to;
        }
        if (now >= tour.accompanyAt) {
            tour.accompanyAt = now + 40;
            facility.wayFinder().accompany(dinosaur);
        }
        if (tour.ride != null) {
            Vec3 next = ride(tour, dinosaur, now);
            if (next != null) {
                return next;
            }
        }
        return tour.route == null ? to : follow(tour, dinosaur, to, now);
    }

    private static boolean isCloseBy(Entity dinosaur, Vec3 to) {
        return Math.abs(dinosaur.getY() - to.y) < SAME_FLOOR && dinosaur.position().distanceTo(to) < CLOSE_BY;
    }

    private void look(Tour tour, Entity dinosaur, Vec3 to, long now) {
        if (tour.search != null) {
            State state = tour.search.state();
            if (state == State.SEARCHING) {
                return;
            }
            if (state == State.FOUND) {
                tour.route = tour.search.route();
                tour.at = 0;
            }
            tour.noWay = state == State.NO_WAY;
            tour.unknown = state == State.UNKNOWN;
            tour.askAt = now + ASK_AGAIN;
            tour.search = null;
            tour.stuckSince = 0;
        }
        if (tour.route == null && now >= tour.askAt && (!isCloseBy(dinosaur, to) || isStuck(tour, dinosaur, now))) {
            tour.askAt = now + ASK_AGAIN;
            tour.search = facility.wayFinder().find(dinosaur, to, 0);
        }
    }

    private static boolean isStuck(Tour tour, Entity dinosaur, long now) {
        Path path = dinosaur instanceof Mob mob ? mob.getNavigation().getPath() : null;
        if (!Elevators.isDeadEnd(dinosaur, path)) {
            tour.stuckSince = 0;
            return false;
        }
        if (tour.stuckSince == 0) {
            tour.stuckSince = now;
        }
        return now - tour.stuckSince > STUCK_FOR;
    }

    private Vec3 follow(Tour tour, Entity dinosaur, Vec3 to, long now) {
        List<Route.Step> steps = tour.route.steps();
        int stop = steps.size() - 1;
        for (int i = tour.at; i < steps.size(); i++) {
            if (steps.get(i).ride() != null) {
                stop = i;
                break;
            }
        }
        // The nearest step on this side of the next elevator. It may have been pushed, or have run ahead.
        double nearest = Double.MAX_VALUE;
        for (int i = Math.max(0, tour.at - AHEAD); i <= Math.min(stop, tour.at + 3 * AHEAD); i++) {
            Vec3 off = steps.get(i).place().subtract(dinosaur.position());
            double away = off.horizontalDistance() + (Math.abs(off.y) > SAME_FLOOR ? 100 : 0);
            if (away <= nearest && steps.subList(i, Math.max(i, tour.at)).stream().noneMatch(step -> step.ride() != null)) {
                nearest = away;
                tour.at = i;
            }
        }
        if (nearest > 14 || isStuck(tour, dinosaur, now)) {
            tour.route = null; // It got away from the route altogether, perhaps to the other side of a wall.
            tour.stuckSince = 0;
            tour.askAt = 0;
            return dinosaur.position();
        }
        boolean rides = steps.get(stop).ride() != null;
        int clear = (int) Math.ceil(dinosaur.getBbWidth() / 2 + 1.5);
        if (rides && stop - tour.at <= clear + 4) {
            Route.Ride ride = steps.get(stop).ride();
            int out = stop + 1;
            while (out < Math.min(steps.size() - 1, stop + clear + 3) && steps.get(out + 1).ride() == null) {
                out++;
            }
            tour.ride = new Ride(ride.elevator(), ride.from() - 1, steps.get(Math.max(0, stop - clear)).place(), ride.to() - 1, steps.get(out).place());
            tour.since = now;
            tour.arrived = false;
            tour.at = stop + 1;
            Vec3 next = ride(tour, dinosaur, now);
            return next == null ? dinosaur.position() : next;
        }
        if (!rides && stop - tour.at <= AHEAD) {
            return to;
        }
        return steps.get(Math.min(rides ? stop - clear : stop, tour.at + (nearest > ASIDE ? 1 : AHEAD))).place();
    }

    /** Null once it is out of the elevator. */
    private Vec3 ride(Tour tour, Entity dinosaur, long now) {
        Elevators.Boarding boarding = now - tour.since > RIDE_AT_MOST ? Elevators.Boarding.FAILED : facility.elevators().board(tour.ride, dinosaur, tour.arrived);
        tour.arrived |= boarding.arrived();
        if (boarding.next() != null) {
            return boarding.next();
        }
        tour.ride = null;
        if (tour.arrived) {
            tour.rode = true;
        } else {
            tour.route = null;
            tour.askAt = 0;
        }
        return null;
    }

    /** True while it is on its way to an elevator, or in one. */
    public boolean isLeading(UUID dinosaur) {
        Tour tour = tours.get(dinosaur);
        return tour != null && (tour.ride != null || tour.search != null) && facility.now() - tour.seen < 100;
    }

    /** True from the first elevator on. The units around it get separated on the way, so any of them may lead. */
    public boolean isUnderWay(UUID dinosaur) {
        Tour tour = tours.get(dinosaur);
        return tour != null && (tour.ride != null || tour.rode);
    }

    /** For tests and for looking into a problem: how far along it is. */
    public String describe(UUID dinosaur) {
        Tour tour = tours.get(dinosaur);
        return tour == null ? "[none]" : "[%s, step %d of %d%s%s]".formatted(tour.noWay ? "no way" : tour.unknown ? "unknown" : tour.search != null ? "searching" : "led",
                tour.at, tour.route == null ? 0 : tour.route.steps().size(), tour.ride == null ? "" : ", riding", tour.last == null ? "" : ", to " + tour.last);
    }

    /** Whether it can get there on its own feet, as far as anybody knows yet. */
    public boolean canLead(Entity dinosaur, Vec3 to) {
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.flying() || reading.marine()) {
            return Math.abs(dinosaur.getY() - to.y) <= SAME_FLOOR * 2;
        }
        Tour tour = tour(dinosaur, to);
        look(tour, dinosaur, to, facility.now());
        return !tour.noWay;
    }
}
