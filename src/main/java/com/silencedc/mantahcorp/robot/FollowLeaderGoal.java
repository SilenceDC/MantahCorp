package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Walks after the leader, and runs when falling behind. The gaps between distances prevent stuttering. */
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
        this.travel = new Travel(robot);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        leader = robot.order() == UnitOrder.FOLLOW ? robot.leader() : null;
        return leader != null && !leader.isSpectator() && robot.distanceToSqr(leader) > START * START;
    }

    @Override
    public boolean canContinueToUse() {
        return leader == robot.leader() && leader.isAlive() && !leader.isSpectator()
                && robot.distanceToSqr(leader) > STOP * STOP;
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
        double distance = robot.distanceTo(leader);
        running = distance > RUN_FROM || running && distance > WALK_FROM;
        travel.tick(leader.position(), STOP, running);
    }
}
