package com.silencedc.mantahcorp.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Swims straight where there is only water in between, and plans a path around everything else. It never leaves the water. */
final class SwimTravel implements Travel {
    private static final int CHECK_INTERVAL = 10;
    private static final int SIDESTEP_EVERY = 4;
    private static final int GIVE_UP_AFTER = 24;
    private static final double LOOK_AHEAD = 24;

    private final WaterDroneEntity drone;
    private Vec3 aim;
    private Vec3 lastTarget;
    private Vec3 lastPosition;
    private double best;
    private int stalled;
    private int checkIn;

    SwimTravel(WaterDroneEntity drone) {
        this.drone = drone;
    }

    @Override
    public void reset() {
        aim = null;
        lastTarget = null;
        lastPosition = null;
        best = Double.MAX_VALUE;
        stalled = 0;
        checkIn = 0;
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
            aim = target;
            lastTarget = target;
        }
        if (aim != null) {
            drone.getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, speed);
        }
        return Status.MOVING;
    }

    private boolean plan(Vec3 target, double distance, double speed) {
        boolean moved = lastTarget != null && lastTarget.distanceToSqr(target) > 1;
        Path path = drone.getNavigation().getPath();
        boolean onDetour = aim == null && path != null && lastPosition != null && drone.position().distanceTo(lastPosition) > 0.5;
        lastPosition = drone.position();
        if (distance < best - 0.3 || moved || onDetour) {
            best = moved ? distance : Math.min(best, distance);
            stalled = 0;
        } else if (++stalled >= GIVE_UP_AFTER) {
            return false;
        }
        lastTarget = target;
        if (stalled > 0 && stalled % SIDESTEP_EVERY == 0) {
            Vec3 aside = drone.position().add(drone.getRandom().nextDouble() * 8 - 4, drone.getRandom().nextDouble() * 4 - 2, drone.getRandom().nextDouble() * 8 - 4);
            if (isClear(aside)) {
                drone.getNavigation().stop();
                aim = aside;
                return true;
            }
        }
        if (isClear(target)) {
            drone.getNavigation().stop();
            aim = target;
            return true;
        }
        aim = null;
        if (drone.getNavigation().isDone() || moved) {
            drone.getNavigation().moveTo(target.x, target.y, target.z, speed);
        } else {
            drone.getNavigation().setSpeedModifier(speed);
        }
        return true;
    }

    /** Only water in between, with room for all of it. */
    private boolean isClear(Vec3 to) {
        Vec3 way = to.subtract(drone.position());
        double length = Math.min(way.length(), LOOK_AHEAD);
        Vec3 step = way.normalize().scale(0.5);
        var box = drone.getBoundingBox().deflate(0.05);
        for (double gone = 0.5; gone < length; gone += 0.5) {
            box = box.move(step);
            if (!isWater(drone.level(), box.getCenter()) || !drone.level().noBlockCollision(drone, box)) {
                return false;
            }
        }
        return true;
    }

    static boolean isWater(Level level, Vec3 place) {
        return level.getFluidState(BlockPos.containing(place)).is(FluidTags.WATER);
    }

    /** The place in the water that belongs to a place near it: a little above the ground, and below the surface. */
    static Vec3 inWater(Level level, Vec3 place, double above) {
        Vec3 from = place.add(0, 0.1, 0);
        if (!isWater(level, from)) {
            for (int down = 1; down <= 24; down++) {
                if (isWater(level, from.subtract(0, down, 0))) {
                    // Somebody on a boat, a bridge, or in the air.
                    Vec3 top = from.subtract(0, down, 0);
                    return isWater(level, top.subtract(0, 1, 0)) ? top.subtract(0, 1, 0) : top;
                }
            }
            return place;
        }
        double up = 0;
        while (up < above && isWater(level, from.add(0, up + 1.3, 0))) {
            up += 0.5;
        }
        return place.add(0, Math.min(up, above), 0);
    }
}
