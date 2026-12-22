package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Walks the route in a loop, pausing at each waypoint. A waypoint it cannot reach is skipped. */
final class PatrolGoal extends Goal {
    private static final int PAUSE = 40;
    private static final int WARNING_INTERVAL = 6000;

    private final SecurityRobot robot;
    private final Travel travel;
    private int pause;
    private int warnAgainAt;

    PatrolGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return robot.order() == UnitOrder.PATROL && robot.route().size() >= 2;
    }

    @Override
    public void start() {
        travel.reset();
        pause = 0;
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
        if (pause > 0) {
            pause--;
            return;
        }
        Vec3 waypoint = robot.workingPlace(Vec3.atBottomCenterOf(robot.route().get(robot.routeIndex())));
        switch (travel.tick(waypoint, 1.2, false)) {
            case ARRIVED -> {
                robot.advanceRoute();
                pause = PAUSE;
            }
            case BLOCKED -> {
                robot.advanceRoute();
                if (robot.tickCount >= warnAgainAt) {
                    warnAgainAt = robot.tickCount + WARNING_INTERVAL;
                    robot.facility().ifPresent(facility -> facility.warnAbout(robot, "unit_waypoint_blocked"));
                }
            }
            case MOVING -> { }
        }
    }
}
