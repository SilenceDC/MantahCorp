package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Walks back to the guarded spot whenever something has drawn the robot away from it. */
final class KeepPostGoal extends Goal {
    private static final double AT_POST = 0.8;
    private static final double RUN_FROM = 24;
    private static final int RETRY_AFTER_FAILURE = 600;
    private static final int ACCOMPANY_INTERVAL = 40;

    private final SecurityRobot robot;
    private final Travel travel;
    private int notBefore;
    private int accompanyAt;

    KeepPostGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return isAwayBy(robot.postSlack());
    }

    @Override
    public boolean canContinueToUse() {
        return isAwayBy(AT_POST);
    }

    private boolean isAwayBy(double distance) {
        BlockPos post = robot.post();
        return robot.order() == UnitOrder.STAY && post != null && robot.tickCount >= notBefore
                && robot.position().distanceTo(Vec3.atBottomCenterOf(post)) > distance;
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
        if (run && robot.tickCount >= accompanyAt) {
            accompanyAt = robot.tickCount + ACCOMPANY_INTERVAL;
            robot.facility().ifPresent(facility -> facility.wayFinder().accompany(robot)); // It may be sent to where no person is.
        }
        if (travel.tick(post, AT_POST, run) == Travel.Status.BLOCKED) {
            notBefore = robot.tickCount + RETRY_AFTER_FAILURE;
            robot.facility().ifPresent(facility -> facility.warnAbout(robot, "unit_blocked"));
        }
    }
}
