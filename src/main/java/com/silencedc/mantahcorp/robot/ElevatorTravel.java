package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Elevators;
import com.silencedc.mantahcorp.facility.Elevators.Ride;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
    private static final int RETRY_AFTER_FAILURE = 600;

    private final SecurityRobot robot;
    private final Travel feet;
    private Ride ride;
    private Stage stage;
    private int stageSince;
    private int lookAt;

    ElevatorTravel(SecurityRobot robot, Travel feet) {
        this.robot = robot;
        this.feet = feet;
    }

    @Override
    public void reset() {
        feet.reset();
        ride = null;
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
        Status status = feet.tick(target, within, run);
        boolean elsewhere = Math.abs(target.y - robot.getY()) > OTHER_FLOOR;
        if (status != Status.ARRIVED && elsewhere && robot.tickCount >= lookAt) {
            lookAt = robot.tickCount + LOOK_INTERVAL;
            Path path = robot.getNavigation().getPath();
            if (status == Status.BLOCKED || path == null || !path.canReach()) {
                ride = facility.elevators().plan(robot, target).orElse(null);
                if (ride != null) {
                    feet.reset();
                    enter(Stage.TO_LANDING);
                    return Status.MOVING;
                }
            }
        }
        return status;
    }

    private void enter(Stage next) {
        stage = next;
        stageSince = robot.tickCount;
    }

    private Status ride(Facility facility, Vec3 target, boolean run) {
        Elevators elevators = facility.elevators();
        ElevatorRecord elevator = elevators.elevator(ride.elevator()).orElse(null);
        int patience = stage == Stage.BOARDING || stage == Stage.LEAVING ? BOARDING_PATIENCE : PATIENCE;
        if (elevator == null || robot.tickCount - stageSince > patience) {
            return giveUp();
        }
        boolean outside = stage == Stage.TO_LANDING || stage == Stage.WAITING;
        if (outside && Math.abs(target.y - robot.getY()) < OTHER_FLOOR - 0.5) {
            stop(); // Whatever it was after has come back to this floor.
            return Status.MOVING;
        }
        switch (stage) {
            case TO_LANDING -> {
                switch (feet.tick(ride.board(), 1.2, run)) {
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
                } else if (robot.tickCount % 20 == 0) {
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
                } else if (elevators.isReady(ride.elevator(), ride.from()) && robot.tickCount % 40 == 0) {
                    elevators.call(ride.elevator(), ride.to());
                }
            }
            case LEAVING -> {
                if (feet.tick(ride.leave(), 1.2, false) != Status.MOVING) {
                    ride = null;
                    feet.reset();
                } else if (elevators.isInside(ride.elevator(), robot) && elevators.isReady(ride.elevator(), ride.to())) {
                    elevators.call(ride.elevator(), ride.to());
                }
            }
        }
        return Status.MOVING;
    }

    private Status giveUp() {
        stop();
        lookAt = robot.tickCount + RETRY_AFTER_FAILURE;
        return Status.BLOCKED;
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
