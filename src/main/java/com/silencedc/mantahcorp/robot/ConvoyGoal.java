package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Convoys.Escort;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Keeps its place in a convoy. With free ground between it and its place it steers there all the time, exactly as fast as the
 * convoy and a little faster while it is behind. Anywhere else it looks for a way like on any other errand.
 */
final class ConvoyGoal extends Goal {
    private static final double CLOSE = 1.2;
    private static final double RUN_FROM = 3;
    /** Slower than this the convoy stands. */
    private static final double ROLLS = 0.03;
    private static final double SEES = 24;
    private static final double CATCH_UP = 0.08;
    /** It aims at a point in front of its place, so it does not turn around whenever it is a step too far. */
    private static final double IN_FRONT = 5;
    private static final double DEEPEST_STEP = 1.6;

    private final SecurityRobot robot;
    private final Travel travel;
    private boolean steers;
    private int lookIn;

    ConvoyGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    private Escort escort() {
        return robot.facility().flatMap(facility -> facility.convoys().escort(robot)).orElse(null);
    }

    @Override
    public boolean canUse() {
        return !robot.isPassenger() && robot.batteryLevel() >= SecurityRobot.LOW_BATTERY && escort() != null;
    }

    @Override
    public void start() {
        travel.reset();
        steers = false;
        lookIn = 0;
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
        Escort escort = escort();
        if (escort == null) {
            return;
        }
        Vec3 place = robot.workingPlace(escort.spot());
        double away = robot.position().distanceTo(place);
        if (--lookIn <= 0) {
            lookIn = 5;
            boolean before = steers;
            steers = escort.speed() > ROLLS && away < SEES && isClear(place);
            if (steers && !before) {
                travel.stop();
            }
        }
        if (!steers || escort.speed() <= ROLLS) {
            travel.tick(place, CLOSE, away > RUN_FROM);
            return;
        }
        Vec3 way = place.subtract(robot.position());
        double late = way.dot(escort.ahead());
        double aside = way.subtract(escort.ahead().scale(late)).length();
        double pace = Math.clamp(escort.speed() + late * CATCH_UP + aside * CATCH_UP / 2, 0.02, robot.sprintPace());
        Vec3 aim = place.add(escort.ahead().scale(IN_FRONT));
        robot.getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, robot.factorFor(pace));
    }

    /** Nothing in between, and for those that walk no hole either. */
    private boolean isClear(Vec3 to) {
        Vec3 way = to.subtract(robot.position());
        int steps = Math.max(1, (int) Math.ceil(way.length() * 2));
        boolean flies = robot instanceof DroneEntity;
        AABB body = robot.getBoundingBox().deflate(0.05);
        if (!flies) {
            body = body.setMinY(Math.min(body.maxY - 0.2, body.minY + 1.05)); // It climbs over that.
        }
        for (int i = 1; i <= steps; i++) {
            Vec3 step = way.scale((double) i / steps);
            if (!robot.level().noBlockCollision(robot, body.move(step))) {
                return false;
            }
            Vec3 feet = robot.position().add(step);
            if (!flies && (robot.level().noBlockCollision(robot, new AABB(feet.x - 0.3, feet.y - DEEPEST_STEP, feet.z - 0.3, feet.x + 0.3, feet.y + 0.5, feet.z + 0.3))
                    || !robot.level().getFluidState(BlockPos.containing(feet.add(0, 0.2, 0))).isEmpty())) {
                return false;
            }
        }
        return true;
    }
}
