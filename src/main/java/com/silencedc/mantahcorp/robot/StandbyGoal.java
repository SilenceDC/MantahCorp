package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Sits down and stays down. */
final class StandbyGoal extends Goal {
    private final SecurityRobot robot;

    StandbyGoal(SecurityRobot robot) {
        this.robot = robot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return robot.order() == UnitOrder.STANDBY;
    }

    @Override
    public void start() {
        robot.getNavigation().stop();
        robot.setStance(RobotStance.SITTING);
    }

    @Override
    public void stop() {
        robot.setStance(RobotStance.STANDING);
    }
}
