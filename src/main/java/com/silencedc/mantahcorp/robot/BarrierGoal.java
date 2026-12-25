package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Hovers at its place in a wall of drones. {@code Fences} decides where that is, and who is next to it. */
final class BarrierGoal extends Goal {
    private static final double IN_PLACE = 0.4;
    private static final double ADRIFT = 0.9;
    private static final int RETRY = 200;
    private static final int ACCOMPANY_INTERVAL = 40;

    private final DroneEntity drone;
    private final Travel travel;
    private boolean moving;
    private int retryAt;
    private int accompanyAt;

    BarrierGoal(DroneEntity drone) {
        this.drone = drone;
        this.travel = drone.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return drone.order() == UnitOrder.BARRIER;
    }

    @Override
    public void start() {
        travel.reset();
        moving = false;
        retryAt = 0;
        drone.onWall = true;
    }

    /** Charging, or another order. The others close the gap. */
    @Override
    public void stop() {
        travel.stop();
        drone.onWall = false;
        drone.wallJoined = false;
        drone.wallPlace = null;
        drone.unlink();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        // A barrier has to stand and to hold dinosaurs also where no person is near.
        if (drone.tickCount >= accompanyAt) {
            accompanyAt = drone.tickCount + ACCOMPANY_INTERVAL;
            drone.facility().ifPresent(facility -> facility.wayFinder().accompany(drone));
        }
        Vec3 place = drone.wallPlace;
        if (place == null || drone.tickCount < retryAt) {
            return;
        }
        double away = drone.position().distanceTo(place);
        moving |= away > ADRIFT || !drone.wallJoined;
        if (!moving) {
            return;
        }
        switch (travel.tick(place, IN_PLACE, away > 4)) {
            case ARRIVED -> {
                moving = false;
                drone.wallJoined = true;
            }
            case BLOCKED -> {
                retryAt = drone.tickCount + RETRY;
                drone.facility().ifPresent(facility -> facility.warnAbout(drone, "unit_blocked"));
            }
            case MOVING -> { }
        }
    }
}
