package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** Steps out of a shaft when the car wants to come. The car waits for anybody below it, and they might wait for the car. */
final class ClearShaftGoal extends Goal {
    private static final int LOOK_INTERVAL = 10;
    private static final int LONG_ENOUGH = 200;
    /** After this it is lifted out, because the pit is deeper than it can climb. */
    private static final int CLIMB = 50;

    private final SecurityRobot robot;
    private final Travel feet;
    @Nullable
    private Vec3 out;
    private int since;

    ClearShaftGoal(SecurityRobot robot) {
        this.robot = robot;
        this.feet = robot.wayOfMoving();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if ((robot.tickCount + robot.getId()) % LOOK_INTERVAL != 0 || robot.isPassenger()) {
            return false;
        }
        out = robot.facility().flatMap(facility -> facility.elevators().wayOut(robot)).orElse(null);
        return out != null;
    }

    @Override
    public boolean canContinueToUse() {
        return out != null && robot.tickCount - since < LONG_ENOUGH;
    }

    @Override
    public void start() {
        since = robot.tickCount;
        feet.reset();
    }

    @Override
    public void stop() {
        feet.stop();
        out = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (out == null) {
            return; // Goals are asked whether they go on only every other tick.
        }
        if (robot.tickCount - since > CLIMB && out.y > robot.getY() + 0.9) {
            robot.moveTo(out.x, out.y, out.z);
            out = null;
            return;
        }
        if (feet.tick(out, 0.8, false) != Travel.Status.MOVING || robot.tickCount % LOOK_INTERVAL == 0
                && robot.facility().flatMap(facility -> facility.elevators().wayOut(robot)).isEmpty()) {
            out = null;
        }
    }
}
