package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Elevators;
import com.silencedc.mantahcorp.facility.Elevators.Ride;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Takes an elevator when the way on foot does not lead to another floor. It wraps the robot's usual way
 * of travelling, so every goal can cross floors without knowing about it.
 */
final class ElevatorTravel implements Travel {
    private enum Stage { TO_LANDING, WAITING, BOARDING, RIDING, LEAVING }

    /** Heights that differ less than this are the same floor. */
    private static final double OTHER_FLOOR = 3;
    private static final int LOOK_INTERVAL = 40;
    private static final int PATIENCE = 1200;
    /** A robot that cannot get in must not keep the car from everybody else. */
    private static final int BOARDING_PATIENCE = 300;
    private static final int FORGET_AFTER = 1200;
    /** Closer than this it does not take an elevator to a place on its own floor. */
    private static final double FAR = 10;
    private static final int DEAD_ENDS = 3;
    /** This close to a landing is there, as long as the shaft is clear. */
    private static final double BESIDE = 2.5;

    private final SecurityRobot robot;
    private final Travel feet;
    private Ride ride;
    private Stage stage;
    private int stageSince;
    private int lookAt;
    /** Elevators that did not lead to the goal, or have already been used on the way to it. */
    private final Set<UUID> used = new HashSet<>();
    private Vec3 goal = Vec3.ZERO;
    private int forgetAt;
    /** It rides although it is on the right floor, because the way there leads over another one. */
    private boolean detour;
    private int deadEnds;
    private int callAt;

    ElevatorTravel(SecurityRobot robot, Travel feet) {
        this.robot = robot;
        this.feet = feet;
    }

    @Override
    public void reset() {
        feet.reset();
        ride = null;
        used.clear();
        deadEnds = 0;
    }

    @Override
    public void stop() {
        feet.stop();
        reset();
    }

    @Override
    public Status tick(Vec3 target, double within, boolean run) {
        Facility facility = robot.facility().orElse(null);
        if (facility == null) {
            return feet.tick(target, within, run);
        }
        if (ride != null) {
            return ride(facility, target, run);
        }
        if (facility.elevators().isCarrying(robot)) {
            robot.getNavigation().stop(); // Along for the ride with somebody else.
            return Status.MOVING;
        }
        if (!used.isEmpty() && (robot.tickCount >= forgetAt || goal.distanceTo(target) > 8 || Math.abs(goal.y - target.y) > OTHER_FLOOR)) {
            used.clear();
        }
        Status status = feet.tick(target, within, run);
        boolean elsewhere = Math.abs(target.y - robot.getY()) > OTHER_FLOOR;
        if (status != Status.ARRIVED && robot.tickCount >= lookAt) {
            lookAt = robot.tickCount + LOOK_INTERVAL;
            Path path = robot.getNavigation().getPath();
            // On the right floor it first goes as far as it can.
            boolean far = robot.position().distanceTo(target) > FAR;
            deadEnds = !elsewhere && far && Elevators.isDeadEnd(robot, path) ? deadEnds + 1 : 0;
            if (elsewhere ? status == Status.BLOCKED || path == null || !path.canReach() : status == Status.BLOCKED && far || deadEnds >= DEAD_ENDS) {
                ride = facility.elevators().plan(robot, target, used).orElse(null);
                if (ride != null) {
                    detour = !elsewhere;
                    deadEnds = 0;
                    goal = target;
                    feet.reset();
                    enter(Stage.TO_LANDING);
                    return Status.MOVING;
                }
            }
        }
        return status;
    }

    /** Takes this elevator now, whatever it thinks of it. */
    void take(Ride ride, Vec3 goal) {
        this.ride = ride;
        this.goal = goal;
        detour = true;
        feet.reset();
        enter(Stage.TO_LANDING);
    }

    boolean isRiding() {
        return ride != null;
    }

    /** It has not got in yet. */
    boolean isWaiting() {
        return ride != null && (stage == Stage.TO_LANDING || stage == Stage.WAITING);
    }

    private void enter(Stage next) {
        stage = next;
        stageSince = robot.tickCount;
        callAt = 0;
    }

    private Status ride(Facility facility, Vec3 target, boolean run) {
        Elevators elevators = facility.elevators();
        ElevatorRecord elevator = elevators.elevator(ride.elevator()).orElse(null);
        int patience = stage == Stage.BOARDING || stage == Stage.LEAVING ? BOARDING_PATIENCE : PATIENCE;
        if (elevator == null || robot.tickCount - stageSince > patience) {
            return giveUp();
        }
        boolean outside = stage == Stage.TO_LANDING || stage == Stage.WAITING;
        if (outside && !detour && Math.abs(target.y - robot.getY()) < OTHER_FLOOR - 0.5) {
            stop(); // Whatever it was after has come back to this floor.
            return Status.MOVING;
        }
        switch (stage) {
            case TO_LANDING -> {
                if (isTimeToCall(20)) {
                    elevators.callFor(ride, robot);
                }
                Status way = feet.tick(ride.board(), 1.2, run);
                if (way == Status.MOVING && isBeside(ride.board()) && !elevators.isInTheWay(ride.elevator(), robot)) {
                    feet.stop();
                    way = Status.ARRIVED; // Close enough, and the car can come.
                }
                switch (way) {
                    case ARRIVED -> enter(Stage.WAITING);
                    case BLOCKED -> {
                        return giveUp();
                    }
                    case MOVING -> { }
                }
            }
            case WAITING -> {
                robot.getLookControl().setLookAt(elevator.car().box().getCenter());
                if (elevators.isReady(ride.elevator(), ride.from())) {
                    enter(Stage.BOARDING);
                    break;
                }
                if (elevators.isInTheWay(ride.elevator(), robot)) {
                    feet.tick(ride.board(), 0.4, false); // The car would wait forever.
                }
                if (isTimeToCall(20)) {
                    elevators.call(ride.elevator(), ride.from());
                }
            }
            case BOARDING -> {
                if (!elevators.isReady(ride.elevator(), ride.from())) {
                    enter(elevators.isCarrying(robot) ? Stage.RIDING : Stage.TO_LANDING);
                    break;
                }
                elevators.call(ride.elevator(), ride.from()); // Holds the doors.
                if (feet.tick(spot(elevator), 0.7, false) == Status.ARRIVED
                        || elevators.isInside(ride.elevator(), robot) && robot.tickCount - stageSince > 60) {
                    feet.stop();
                    elevators.call(ride.elevator(), ride.to());
                    enter(Stage.RIDING);
                }
            }
            case RIDING -> {
                if (elevators.isReady(ride.elevator(), ride.to())) {
                    enter(Stage.LEAVING);
                } else if (elevators.isReady(ride.elevator(), ride.from()) && isTimeToCall(40)) {
                    elevators.call(ride.elevator(), ride.to());
                }
            }
            case LEAVING -> {
                boolean out = !elevators.isInside(ride.elevator(), robot) && !elevators.isInTheWay(ride.elevator(), robot);
                if (feet.tick(ride.leave(), 1.2, false) != Status.MOVING || out && isBeside(ride.leave())) {
                    finish(goal);
                } else if (elevators.isInside(ride.elevator(), robot) && elevators.isReady(ride.elevator(), ride.to())) {
                    elevators.call(ride.elevator(), ride.to());
                }
            }
        }
        return Status.MOVING;
    }

    /** Many goals run only every other tick, so nothing here may count on one certain tick. */
    private boolean isTimeToCall(int interval) {
        if (robot.tickCount < callAt) {
            return false;
        }
        callAt = robot.tickCount + interval;
        return true;
    }

    private boolean isBeside(Vec3 landing) {
        Vec3 off = landing.subtract(robot.position());
        return off.horizontalDistance() < BESIDE && Math.abs(off.y) < 1.5;
    }

    private Status giveUp() {
        feet.stop();
        finish(goal);
        lookAt = robot.tickCount + LOOK_INTERVAL;
        return Status.BLOCKED;
    }

    /** The same elevator is not taken again for the same goal, or it might go up and down forever. */
    private void finish(Vec3 goal) {
        used.add(ride.elevator());
        this.goal = goal;
        forgetAt = robot.tickCount + FORGET_AFTER;
        ride = null;
        feet.reset();
    }

    /** Robots spread out in the car, each always in the same place. */
    private Vec3 spot(ElevatorRecord elevator) {
        AABB car = elevator.car().box();
        double margin = Math.max(1.6, robot.roomAlong() / 2);
        double roomX = Math.max(0, car.getXsize() / 2 - margin);
        double roomZ = Math.max(0, car.getZsize() / 2 - margin);
        double angle = robot.getUUID().hashCode();
        return new Vec3(car.getCenter().x + Math.cos(angle) * roomX, car.minY + 1, car.getCenter().z + Math.sin(angle) * roomZ);
    }
}
