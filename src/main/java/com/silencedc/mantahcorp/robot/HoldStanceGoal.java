package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Keeps a sitting or charging robot in place. */
final class HoldStanceGoal extends Goal {
    private final BradEntity robot;

    HoldStanceGoal(BradEntity robot) {
        this.robot = robot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return robot.stance() != RobotStance.STANDING;
    }

    @Override
    public void start() {
        robot.getNavigation().stop();
    }
}
