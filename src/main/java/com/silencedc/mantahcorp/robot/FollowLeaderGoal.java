package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/** Walks after the leader, and runs when falling behind. The gaps between distances prevent stuttering. */
final class FollowLeaderGoal extends Goal {
    private static final double START = 5;
    private static final double STOP = 3;
    private static final double RUN_FROM = 9;
    private static final double WALK_FROM = 5;
    private static final int REPATH_INTERVAL = 10;

    private final BradEntity robot;
    private Player leader;
    private boolean running;
    private int repathIn;

    FollowLeaderGoal(BradEntity robot) {
        this.robot = robot;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        leader = robot.leader();
        return leader != null && !leader.isSpectator() && robot.distanceToSqr(leader) > START * START;
    }

    @Override
    public boolean canContinueToUse() {
        return leader == robot.leader() && leader.isAlive() && !leader.isSpectator()
                && robot.distanceToSqr(leader) > STOP * STOP;
    }

    @Override
    public void start() {
        repathIn = 0;
        running = false;
    }

    @Override
    public void stop() {
        robot.getNavigation().stop();
        leader = null;
    }

    @Override
    public void tick() {
        robot.getLookControl().setLookAt(leader, 10, robot.getMaxHeadXRot());
        double distance = robot.distanceToSqr(leader);
        boolean wasRunning = running;
        running = distance > RUN_FROM * RUN_FROM || running && distance > WALK_FROM * WALK_FROM;
        if (--repathIn <= 0 || wasRunning != running) {
            repathIn = adjustedTickDelay(REPATH_INTERVAL);
            robot.getNavigation().moveTo(leader, running ? BradEntity.RUN_FACTOR : 1);
        }
    }
}
