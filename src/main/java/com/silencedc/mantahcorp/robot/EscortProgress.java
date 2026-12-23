package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Facility;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Whether a dinosaur that is led home gets anywhere. Corridors and elevators may lead away from home for a while, so
 * only one that hardly moves, or gets no closer for a long time, is stuck. It probably faces a closed gate.
 */
final class EscortProgress {
    private static final int CHECK = 400;
    private static final int WARNING_INTERVAL = 6000;
    private static final double HARDLY_MOVED = 5;
    private static final int PATIENCE = 4;

    private final SecurityRobot robot;
    private Vec3 last;
    private double closest;
    private int checkAt;
    private int failures;
    private int warnAgainAt;
    private boolean stuck;

    EscortProgress(SecurityRobot robot) {
        this.robot = robot;
    }

    void reset() {
        last = null;
        closest = Double.MAX_VALUE;
        checkAt = robot.tickCount + CHECK;
        failures = 0;
        stuck = false;
    }

    boolean isStuck() {
        return stuck;
    }

    void watch(Facility facility, Entity dinosaur, Vec3 home) {
        if (facility.elevators().isLeading(dinosaur.getUUID())) {
            reset();
            return;
        }
        if (robot.tickCount < checkAt) {
            return;
        }
        checkAt = robot.tickCount + CHECK;
        double distance = home == null ? 0 : dinosaur.position().distanceTo(home);
        boolean closer = home != null && distance <= closest - 2;
        boolean stood = last == null || dinosaur.position().distanceTo(last) < HARDLY_MOVED;
        failures = closer ? 0 : failures + 1;
        stuck = home != null && failures > 0 && (stood || failures >= PATIENCE);
        last = dinosaur.position();
        closest = Math.min(closest, distance);
        if ((stuck || home == null) && robot.tickCount >= warnAgainAt) {
            warnAgainAt = robot.tickCount + WARNING_INTERVAL;
            facility.warnAbout(robot, "escort_stuck"); // A person has to know.
        }
    }
}
