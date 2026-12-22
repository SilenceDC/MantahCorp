package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** An empty battery stops everything until someone recharges the robot. */
final class PowerOffGoal extends Goal {
    private final SecurityRobot robot;

    PowerOffGoal(SecurityRobot robot) {
        this.robot = robot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return !robot.hasPower();
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public void start() {
        robot.getNavigation().stop();
        robot.setStance(RobotStance.OFF);
        robot.facility().ifPresent(facility -> facility.warnAbout(robot, "unit_no_power"));
    }

    @Override
    public void stop() {
        robot.setStance(RobotStance.STANDING);
    }
}
