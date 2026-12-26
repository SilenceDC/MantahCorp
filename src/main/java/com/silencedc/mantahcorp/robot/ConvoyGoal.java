package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Keeps its place in a convoy. The place moves on all the time, and it runs as soon as it falls behind. */
final class ConvoyGoal extends Goal {
    private static final double CLOSE = 1.2;
    private static final double RUN_FROM = 3;

    private final SecurityRobot robot;
    private final Travel travel;

    ConvoyGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    private Vec3 spot() {
        return robot.facility().flatMap(facility -> facility.convoys().spotFor(robot)).orElse(null);
    }

    @Override
    public boolean canUse() {
        return !robot.isPassenger() && robot.batteryLevel() >= SecurityRobot.LOW_BATTERY && spot() != null;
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
        Vec3 spot = spot();
        if (spot != null) {
            Vec3 place = robot.workingPlace(spot);
            travel.tick(place, CLOSE, robot.position().distanceTo(place) > RUN_FROM);
        }
    }
}
