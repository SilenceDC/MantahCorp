package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Walks back to the guarded spot whenever something has drawn the robot away from it. */
final class KeepPostGoal extends Goal {
    private static final double LEFT_POST = 2.5;
    private static final double RUN_FROM = 24;
    private static final int RETRY_AFTER_FAILURE = 600;

    private final SecurityRobot robot;
    private final Travel travel;
    private int notBefore;

    KeepPostGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = new Travel(robot);
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        BlockPos post = robot.post();
        return robot.order() == UnitOrder.STAY && post != null && robot.tickCount >= notBefore
                && !post.closerToCenterThan(robot.position(), LEFT_POST);
    }

    @Override
    public boolean canContinueToUse() {
        return robot.order() == UnitOrder.STAY && robot.post() != null && robot.tickCount >= notBefore
                && !robot.post().closerToCenterThan(robot.position(), 1);
    }

    @Override
    public void start() {
        travel.reset();
    }

    @Override
    public void stop() {
        travel.stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Vec3 post = Vec3.atBottomCenterOf(robot.post());
        boolean run = robot.position().distanceTo(post) > RUN_FROM;
        if (travel.tick(post, 0.8, run) == Travel.Status.BLOCKED) {
            notBefore = robot.tickCount + RETRY_AFTER_FAILURE;
            robot.facility().ifPresent(facility -> facility.warnAbout(robot, "unit_blocked"));
        }
    }
}
