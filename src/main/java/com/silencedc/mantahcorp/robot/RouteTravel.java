package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Elevators;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.WayFinder;
import com.silencedc.mantahcorp.route.Route;
import com.silencedc.mantahcorp.route.RouteSearch.State;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Gets a robot anywhere in the facility. To places close by it simply walks or flies. If that does not lead there, it asks the
 * {@link WayFinder} for a way, waits for the answer, and follows it from place to place, elevators included. It wraps the
 * robot's usual way of moving, so no goal has to know.
 */
final class RouteTravel implements Travel {
    private static final int LOOK_INTERVAL = 20;
    /** How far ahead on the route it aims, in steps. */
    private static final int AHEAD = 10;
    private static final double NEXT_WITHIN = 4.5;
    private static final double SAME_FLOOR = 2.5;
    /** So close to the end of the route it can do without. */
    private static final int LAST_STEPS = 6;
    private static final double CLOSE_BY = 16;
    private static final int FAILURES = 5;
    /** There is no way. People build, so it asks again later. */
    private static final int ASK_AGAIN = 200;
    private static final int REACH = 6;
    private static final int ACCOMPANY_INTERVAL = 40;
    /** Water this narrow is crossed without asking. */
    private static final int MOST_WET = 2;

    private final SecurityRobot robot;
    private final Travel feet;
    private final ElevatorTravel lift;
    /** For land the way finder cannot see. */
    private final Travel guess;
    private int guessUntil;

    @Nullable
    private WayFinder.Search search;
    private boolean nearby;
    @Nullable
    private Route route;
    private Vec3 goal = Vec3.ZERO;
    /** The step it is at, and the one it walks to. */
    private int at;
    private int aim;
    private int lookAt;
    private int failures;
    private int noWayUntil;
    private int accompanyAt;
    private boolean noWay;
    /** The route only leads beside the goal, because nothing leads to it. */
    private boolean onlyNear;

    RouteTravel(SecurityRobot robot) {
        this.robot = robot;
        feet = robot.wayOfMoving();
        lift = new ElevatorTravel(robot, robot.wayOfMoving());
        guess = new ElevatorTravel(robot, new DomeTravel(robot, robot.wayOfMoving()));
    }

    @Override
    public void reset() {
        feet.reset();
        lift.reset();
        guess.reset();
        guessUntil = 0;
        search = null;
        route = null;
        failures = 0;
        lookAt = 0;
        noWay = false;
        noWayUntil = 0;
        onlyNear = false;
    }

    @Override
    public void stop() {
        feet.stop();
        reset();
    }

    @Override
    public boolean knowsNoWay() {
        return noWay;
    }

    @Override
    public Status tick(Vec3 target, double within, boolean run) {
        Facility facility = robot.facility().orElse(null);
        if (facility == null) {
            return feet.tick(target, within, run);
        }
        if (lift.isRiding()) {
            return ride(facility, target, run);
        }
        if (facility.elevators().isCarrying(robot)) {
            robot.getNavigation().stop(); // Along for the ride with somebody else.
            return Status.MOVING;
        }
        if (robot.position().distanceTo(target) <= within) {
            stop();
            return Status.ARRIVED;
        }
        if (robot.tickCount < guessUntil) {
            accompany(facility);
            return guess.tick(target, within, run);
        }
        if (search != null) {
            accompany(facility);
            answer(facility);
        }
        if (route != null) {
            if (goal.distanceTo(target) > Math.max(6, robot.position().distanceTo(target) / 4) && search == null) {
                ask(facility, target, false); // It moves. Until the answer is there, the old way will do.
            }
            return follow(facility, target, within, run);
        }
        if (search != null && !isCloseBy(target)) {
            return Status.MOVING;
        }
        if (onlyNear) {
            if (goal.distanceTo(target) <= 4) {
                Status status = feet.tick(target, within, run); // As close as it gets. The feet notice when that is not enough.
                noWay |= status == Status.BLOCKED;
                return status;
            }
            onlyNear = false;
        }
        if (noWay && goal.distanceTo(target) > 4) {
            noWay = false;
            noWayUntil = 0;
        }
        if (robot.tickCount < noWayUntil) {
            return isCloseBy(target) ? feet.tick(target, within, run) : Status.BLOCKED;
        }
        Status status = feet.tick(target, within, run);
        if (search == null && status != Status.ARRIVED && (status == Status.BLOCKED || robot.tickCount >= lookAt)) {
            lookAt = robot.tickCount + LOOK_INTERVAL;
            if (status == Status.BLOCKED || isLost(target)) {
                ask(facility, target, false);
                if (!isCloseBy(target)) {
                    feet.stop(); // Rather a moment late than the wrong way.
                }
                return Status.MOVING;
            }
        }
        return status;
    }

    private boolean isCloseBy(Vec3 target) {
        return Math.abs(target.y - robot.getY()) < SAME_FLOOR && robot.position().distanceTo(target) < CLOSE_BY;
    }

    /** Whether walking on does not lead to the target. Drones that fly straight have no path, because they need none. */
    private boolean isLost(Vec3 target) {
        Path path = robot.getNavigation().getPath();
        if (path == null) {
            return !robot.isNoGravity() && robot.position().distanceTo(target) > SAME_FLOOR;
        }
        if (!path.canReach()) {
            return true;
        }
        // Minecraft swims as soon as that is a little shorter. The way finder knows whether there is a bridge.
        int wet = 0;
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount() && !robot.isNoGravity(); i++) {
            if (path.getNode(i).type == PathType.WATER && ++wet > MOST_WET) {
                return true;
            }
        }
        return false;
    }

    // --- Asking ---

    private void ask(Facility facility, Vec3 target, boolean nearby) {
        this.nearby = nearby;
        search = facility.wayFinder().find(robot, target, nearby ? REACH : 0);
    }

    private void answer(Facility facility) {
        switch (search.state()) {
            case SEARCHING -> { }
            case FOUND -> {
                route = search.route();
                goal = search.goal();
                search = null;
                onlyNear = nearby;
                noWay = false;
                at = 0;
                aim = 0;
                feet.reset();
            }
            case NO_WAY -> {
                Vec3 target = search.goal();
                if (nearby || route != null) {
                    search = null;
                    if (route == null) {
                        noWay = true;
                        goal = target;
                        noWayUntil = robot.tickCount + ASK_AGAIN;
                    }
                } else {
                    ask(facility, target, true); // Perhaps right beside it, or below.
                }
            }
            case UNKNOWN -> {
                search = null;
                if (route == null) {
                    guess.reset();
                    guessUntil = robot.tickCount + ASK_AGAIN * 2;
                }
            }
        }
    }

    // --- Following ---

    private Status follow(Facility facility, Vec3 target, double within, boolean run) {
        List<Route.Step> steps = route.steps();
        accompany(facility);
        for (int i = Math.min(steps.size() - 1, at + AHEAD * 2); i > at; i--) {
            if (isAt(steps.get(i).place(), 2) && steps.subList(at, i).stream().noneMatch(step -> step.ride() != null)) {
                at = i;
                break;
            }
        }
        int stop = steps.size() - 1;
        for (int i = at; i < steps.size(); i++) {
            if (steps.get(i).ride() != null) {
                stop = i;
                break;
            }
        }
        boolean rides = steps.get(stop).ride() != null;
        // A step or two clear of the shaft, or the car would not come.
        int clear = (int) Math.ceil(robot.roomAlong() / 2 + 1.5);
        if (rides && stop - at <= clear + 2) {
            board(steps, stop, clear);
            return Status.MOVING;
        }
        if (!rides && stop - at <= LAST_STEPS) {
            boolean reaches = goal.distanceTo(target) < 6;
            route = null;
            lookAt = robot.tickCount + LOOK_INTERVAL * 3;
            return reaches ? feet.tick(target, within, run) : Status.MOVING;
        }
        int last = rides ? Math.max(at, stop - clear) : stop;
        if (aim <= at || aim > last || isAt(steps.get(aim).place(), NEXT_WITHIN)) {
            aim = Math.min(last, Math.max(at, aim) + AHEAD);
        }
        Status status = feet.tick(robot.workingPlace(steps.get(aim).place()), 1.2, run);
        if (status == Status.ARRIVED) {
            at = Math.max(at, aim);
            aim = at;
        } else if (status == Status.BLOCKED && ++failures >= FAILURES) {
            stop();
            return Status.BLOCKED;
        } else if (status == Status.BLOCKED && failures % 2 == 0) {
            route = null; // Something has changed since. An airlock may only be busy, so not at once.
            ask(facility, target, false);
        }
        return Status.MOVING;
    }

    /** Goals may run only every other tick, so this must not wait for one certain tick. */
    private void accompany(Facility facility) {
        if (robot.tickCount >= accompanyAt) {
            accompanyAt = robot.tickCount + ACCOMPANY_INTERVAL;
            facility.wayFinder().accompany(robot);
        }
    }

    private boolean isAt(Vec3 place, double within) {
        Vec3 off = robot.workingPlace(place).subtract(robot.position());
        return off.horizontalDistance() < within && Math.abs(off.y) < SAME_FLOOR;
    }

    private void board(List<Route.Step> steps, int stop, int clear) {
        Route.Ride ride = steps.get(stop).ride();
        Vec3 board = steps.get(Math.max(at, stop - clear)).place();
        int out = Math.min(steps.size() - 1, stop + clear);
        for (int i = stop + 1; i <= out; i++) {
            if (steps.get(i).ride() != null) {
                out = i - 1;
            }
        }
        at = Math.max(out, stop + 1);
        aim = at;
        feet.stop();
        lift.take(new Elevators.Ride(ride.elevator(), ride.from() - 1, board, ride.to() - 1, steps.get(at).place()), goal);
    }

    private Status ride(Facility facility, Vec3 target, boolean run) {
        accompany(facility);
        // Whatever it was after is somewhere else by now, and it has not left yet.
        if (lift.isWaiting() && goal.distanceTo(target) > 8 && Math.abs(target.y - robot.getY()) < SAME_FLOOR) {
            lift.stop();
            route = null;
            return Status.MOVING;
        }
        if (lift.tick(goal, 0, run) == Status.BLOCKED) {
            route = null;
            if (++failures >= FAILURES) {
                stop();
                return Status.BLOCKED;
            }
        }
        if (!lift.isRiding()) {
            feet.reset();
        }
        return Status.MOVING;
    }
}
