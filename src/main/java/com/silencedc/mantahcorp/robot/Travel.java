package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Gets a robot to a place. Paths are planned at most once a second. A robot that makes no progress
 * first steps aside and tries again, and gives up only after that has failed too.
 */
final class Travel {
    enum Status { MOVING, ARRIVED, BLOCKED }

    private static final double DIRECT_APPROACH = 2;
    private static final int CHECK_INTERVAL = 20;
    private static final int SIDESTEP_EVERY = 3;
    private static final int GIVE_UP_AFTER = 9;

    private final SecurityRobot robot;
    private Vec3 plannedFor;
    private Vec3 lastTarget;
    private Vec3 lastPosition;
    private double bestDistance;
    private int stalled;
    private int checkIn;
    private boolean ran;
    /** Stepping aside is not progress, or an unreachable target would be tried forever. */
    private boolean sidestepping;

    Travel(SecurityRobot robot) {
        this.robot = robot;
    }

    /** Call when a goal starts, or picks a different destination. */
    void reset() {
        plannedFor = null;
        lastTarget = null;
        lastPosition = null;
        bestDistance = Double.MAX_VALUE;
        stalled = 0;
        checkIn = 0;
        sidestepping = false;
    }

    void stop() {
        robot.getNavigation().stop();
        reset();
    }

    /** Call every tick while travelling. */
    Status tick(Vec3 target, double within, boolean run) {
        double distance = robot.position().distanceTo(target);
        if (distance <= within) {
            stop();
            return Status.ARRIVED;
        }
        double speed = run ? robot.runFactor() : 1;
        // Paths end on block centers, up to a block short. Walk the rest straight.
        if (distance < DIRECT_APPROACH && robot.getNavigation().isDone()) {
            robot.getMoveControl().setWantedPosition(target.x, target.y, target.z, speed);
        }
        if (--checkIn > 0 && run == ran) {
            return Status.MOVING;
        }
        checkIn = CHECK_INTERVAL;
        ran = run;

        boolean targetMoved = lastTarget != null && lastTarget.distanceToSqr(target) > 4;
        // On a complete path, moving is progress even when a detour leads away from the target.
        Path path = robot.getNavigation().getPath();
        boolean onDetour = !sidestepping && path != null && path.canReach() && lastPosition != null && robot.position().distanceTo(lastPosition) > 0.5;
        lastPosition = robot.position();
        sidestepping = false;
        if (distance < bestDistance - 0.4 || targetMoved || onDetour) {
            bestDistance = Math.min(bestDistance, distance);
            if (targetMoved) {
                bestDistance = distance;
            }
            stalled = 0;
        } else if (robot.onGround() && ++stalled >= GIVE_UP_AFTER) {
            stop();
            return Status.BLOCKED;
        }
        lastTarget = target;

        if (stalled > 0 && stalled % SIDESTEP_EVERY == 0) {
            Vec3 aside = DefaultRandomPos.getPos(robot, 5, 3);
            if (aside != null) {
                robot.getNavigation().moveTo(aside.x, aside.y, aside.z, speed);
                plannedFor = null;
                sidestepping = true;
                return Status.MOVING;
            }
        }
        if (plannedFor == null || plannedFor.distanceToSqr(target) > 1 || robot.getNavigation().isDone()) {
            robot.getNavigation().moveTo(target.x, target.y, target.z, speed);
            plannedFor = target;
        } else {
            robot.getNavigation().setSpeedModifier(speed);
        }
        return Status.MOVING;
    }
}
