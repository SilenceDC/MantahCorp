package com.silencedc.mantahcorp.robot;

import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/** Goes to the transporter this B.R.A.D. was assigned to, climbs on, and stays at the controls. */
final class DriveGoal extends Goal {
    private static final double CLIMB_FROM = 4;

    private final BradEntity brad;
    private final Travel travel;

    DriveGoal(BradEntity brad) {
        this.brad = brad;
        this.travel = brad.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return brad.isDriver();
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
        if (brad.getVehicle() instanceof TransporterEntity) {
            return;
        }
        TransporterEntity transporter = brad.transporter().orElse(null);
        if (transporter == null) {
            return; // Not loaded right now.
        }
        if (brad.distanceTo(transporter) < CLIMB_FROM) {
            travel.stop();
            if (!brad.startRiding(transporter)) {
                brad.stopDriving(); // Somebody else was faster.
            }
        } else if (travel.tick(transporter.position(), CLIMB_FROM - 0.5, true) == Travel.Status.BLOCKED) {
            brad.stopDriving();
        }
    }
}
