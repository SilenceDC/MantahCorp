package com.silencedc.mantahcorp.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Flies straight when nothing is in the way, over buildings under the open sky, and plans a path around obstacles anywhere else. A
 * drone that makes no progress tries a random step aside, and gives up after about nine seconds.
 */
final class FlightTravel implements Travel {
    private static final int CHECK_INTERVAL = 10;
    /** Planning is the expensive part, so a way that was not found is not looked for at every check. */
    private static final int REPLAN_INTERVAL = 4;
    private static final int SIDESTEP_EVERY = 5;
    private static final int GIVE_UP_AFTER = 18;
    /** Beyond this the way is not checked, because a drone looks again long before it gets there. */
    private static final double LOOK_AHEAD = 24;
    private static final double ABOVE_ROOFS = 2.5;
    private static final double HIGHEST_CLIMB = 80;
    /** Flying over something is not tried forever, in checks. */
    private static final int MOST_OVER = 200;

    private final DroneEntity drone;
    private Vec3 aim;
    private Vec3 plannedFor;
    private Vec3 lastTarget;
    private Vec3 lastPosition;
    private double bestDistance;
    private int stalled;
    private int checkIn;
    private int planIn;
    private int over;

    FlightTravel(DroneEntity drone) {
        this.drone = drone;
    }

    @Override
    public void reset() {
        aim = null;
        plannedFor = null;
        lastTarget = null;
        lastPosition = null;
        bestDistance = Double.MAX_VALUE;
        stalled = 0;
        checkIn = 0;
        planIn = 0;
        over = 0;
    }

    @Override
    public void stop() {
        drone.getNavigation().stop();
        reset();
    }

    @Override
    public Status tick(Vec3 target, double within, boolean run) {
        double distance = drone.position().distanceTo(target);
        if (distance <= within) {
            stop();
            return Status.ARRIVED;
        }
        double speed = run ? drone.runFactor() : 1;
        if (--checkIn <= 0) {
            checkIn = CHECK_INTERVAL;
            if (!plan(target, distance, speed)) {
                stop();
                return Status.BLOCKED;
            }
        } else if (aim != null && aim == lastTarget) {
            aim = target; // It moves with a dinosaur between checks.
            lastTarget = target;
        }
        if (aim != null) {
            drone.getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, speed);
        }
        return Status.MOVING;
    }

    private boolean plan(Vec3 target, double distance, double speed) {
        boolean targetMoved = lastTarget != null && lastTarget.distanceToSqr(target) > 1;
        // On a complete path, moving is progress even when a detour leads away from the target.
        Path path = drone.getNavigation().getPath();
        boolean moved = lastPosition != null && drone.position().distanceTo(lastPosition) > 0.5;
        boolean onDetour = moved && (over > 0 && over < MOST_OVER && aim != null && aim != target || aim == null && path != null && path.canReach());
        lastPosition = drone.position();
        if (distance < bestDistance - 0.3 || targetMoved || onDetour) {
            bestDistance = targetMoved ? distance : Math.min(bestDistance, distance);
            stalled = 0;
        } else if (++stalled >= GIVE_UP_AFTER) {
            return false;
        }
        lastTarget = target;

        if (stalled > 0 && stalled % SIDESTEP_EVERY == 0) {
            Vec3 aside = drone.position().add(drone.getRandom().nextDouble() * 6 - 3, drone.getRandom().nextDouble() * 4 - 1.5, drone.getRandom().nextDouble() * 6 - 3);
            if (isClear(aside)) {
                drone.getNavigation().stop();
                plannedFor = null;
                aim = aside;
                return true;
            }
        }
        if (isClear(target)) {
            drone.getNavigation().stop();
            plannedFor = null;
            aim = target;
            return true;
        }
        Vec3 above = over < MOST_OVER ? overRoofs(target) : null;
        if (above != null) {
            over++;
            drone.getNavigation().stop();
            plannedFor = null;
            aim = above;
            return true;
        }
        aim = null;
        planIn--;
        if (plannedFor == null || planIn <= 0 && (plannedFor.distanceToSqr(target) > 1 || drone.getNavigation().isDone())) {
            planIn = REPLAN_INTERVAL;
            drone.getNavigation().moveTo(target.x, target.y, target.z, speed);
            plannedFor = target;
        } else {
            drone.getNavigation().setSpeedModifier(speed);
        }
        return true;
    }

    /** Up first, and then along above whatever stands between. Null if one of the two is not under the open sky. */
    private Vec3 overRoofs(Vec3 target) {
        Vec3 here = drone.position();
        Vec3 way = target.subtract(here).multiply(1, 0, 1);
        if (roof(here) > here.y + 0.5 || roof(target) > target.y + 0.5) {
            return null;
        }
        double length = Math.min(way.length(), LOOK_AHEAD);
        Vec3 step = way.length() < 0.01 ? Vec3.ZERO : way.normalize();
        Vec3 side = new Vec3(-step.z, 0, step.x);
        double top = target.y;
        for (double gone = 0; gone <= length; gone++) {
            Vec3 at = here.add(step.scale(gone));
            top = Math.max(top, Math.max(roof(at), Math.max(roof(at.add(side)), roof(at.subtract(side)))) + ABOVE_ROOFS);
        }
        if (top - here.y > HIGHEST_CLIMB) {
            return null;
        }
        Vec3 next = here.y < top - 0.7 ? new Vec3(here.x, top, here.z) : new Vec3(here.x + step.x * length, top, here.z + step.z * length);
        return isClear(next) ? next : null;
    }

    /** The lowest height with nothing but air above. Land that is not loaded says nothing. */
    private double roof(Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return drone.level().hasChunkAt(pos) ? drone.level().getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) : drone.level().getMinBuildHeight();
    }

    /** Moves the drone's own outline along the line, half a block at a time. */
    private boolean isClear(Vec3 to) {
        Vec3 way = to.subtract(drone.position());
        double length = Math.min(way.length(), LOOK_AHEAD);
        Vec3 step = way.normalize().scale(0.5);
        var box = drone.getBoundingBox().deflate(0.05);
        for (double gone = 0.5; gone < length; gone += 0.5) {
            box = box.move(step);
            if (!drone.level().noBlockCollision(drone, box)) {
                return false;
            }
        }
        return true;
    }
}
