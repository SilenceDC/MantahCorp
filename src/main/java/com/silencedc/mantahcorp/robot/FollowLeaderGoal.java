package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Goes after the leader, and hurries when falling behind. The gaps between distances prevent stuttering. */
final class FollowLeaderGoal extends Goal {
    private static final double START = 5;
    private static final double STOP = 3;
    private static final double RUN_FROM = 9;
    private static final double WALK_FROM = 5;

    private final SecurityRobot robot;
    private final Travel travel;
    private Player leader;
    private boolean running;

    FollowLeaderGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        leader = robot.order() == UnitOrder.FOLLOW ? robot.leader() : null;
        return leader != null && !leader.isSpectator() && distance() > START;
    }

    @Override
    public boolean canContinueToUse() {
        return leader == robot.leader() && leader.isAlive() && !leader.isSpectator()
                && distance() > STOP;
    }

    private double distance() {
        return robot.position().distanceTo(robot.workingPlace(leader.position()));
    }

    @Override
    public void start() {
        travel.reset();
        running = false;
    }

    @Override
    public void stop() {
        travel.stop();
        leader = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        robot.getLookControl().setLookAt(leader, 10, robot.getMaxHeadXRot());
        double distance = distance();
        running = distance > RUN_FROM || running && distance > WALK_FROM;
        travel.tick(robot.workingPlace(leader.position()), STOP, running);
    }
}
