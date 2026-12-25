package com.silencedc.mantahcorp.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** Gets out of the water if nothing leads it anywhere else, and stays out: a post in the water moves to the shore. */
final class LeaveWaterGoal extends Goal {
    private static final int PATIENCE = 100;
    private static final int LOOK_INTERVAL = 20;
    private static final int FARTHEST = 32;
    private static final int RETRY = 400;

    private final SecurityRobot robot;
    private final Travel travel;
    @Nullable
    private BlockPos shore;
    private int wetSince = -1;
    private int lookAt;

    LeaveWaterGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (robot.isNoGravity() || !robot.isInWater() || robot.isPassenger() || robot.isVehicle()) {
            wetSince = -1;
            return false;
        }
        boolean swims = !robot.getNavigation().isDone() || robot.getDeltaMovement().horizontalDistanceSqr() > 0.0001;
        if (wetSince < 0 || swims && !isWet(robot.level(), robot.post())) {
            wetSince = robot.tickCount; // It swims somewhere.
        }
        if (robot.tickCount - wetSince < PATIENCE || robot.tickCount < lookAt) {
            return false;
        }
        lookAt = robot.tickCount + LOOK_INTERVAL;
        shore = findShore();
        return shore != null;
    }

    @Override
    public boolean canContinueToUse() {
        return shore != null;
    }

    @Override
    public void start() {
        travel.reset();
        if (isWet(robot.level(), robot.post())) {
            robot.resume(robot.order(), shore);
        }
    }

    @Override
    public void stop() {
        travel.stop();
        shore = null;
        wetSince = -1;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (shore == null) {
            return;
        }
        switch (travel.tick(Vec3.atBottomCenterOf(shore), 0.7, false)) {
            case ARRIVED -> shore = null;
            case BLOCKED -> {
                shore = null;
                lookAt = robot.tickCount + RETRY;
            }
            case MOVING -> { }
        }
    }

    private static boolean isWet(Level level, @Nullable BlockPos pos) {
        return pos != null && level.isLoaded(pos) && !level.getFluidState(pos).isEmpty();
    }

    /** The nearest dry place with room to stand, in growing squares around it. */
    @Nullable
    private BlockPos findShore() {
        BlockPos here = robot.blockPosition();
        for (int out = 1; out <= FARTHEST; out++) {
            BlockPos best = null;
            for (int dx = -out; dx <= out; dx++) {
                for (int dz = -out; dz <= out; dz += Math.abs(dx) == out ? 1 : 2 * out) {
                    for (int up = -1; up <= 6; up++) {
                        BlockPos pos = here.offset(dx, up, dz);
                        if (isDry(pos) && (best == null || pos.distSqr(here) < best.distSqr(here))) {
                            best = pos;
                        }
                    }
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private boolean isDry(BlockPos pos) {
        Level level = robot.level();
        return level.isLoaded(pos) && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.below()).isEmpty()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.noCollision(robot, robot.getDimensions(robot.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos)));
    }
}
