package com.silencedc.mantahcorp.robot;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Speeds up, slows down and turns gradually, and brakes to a hover when there is nowhere to go. */
final class DroneMoveControl extends MoveControl {
    /** The share of the difference in speed made up each tick. Lower is smoother. */
    private static final double RESPONSE = 0.18;
    private static final double BRAKE_PER_BLOCK = 0.12;
    /** Around corners it must not swing wide into a wall. */
    private static final double MAX_ON_PATH = 0.28;
    private static final float TURN = 9;

    private final DroneEntity drone;
    @Nullable
    private Vec3 watched;

    DroneMoveControl(DroneEntity drone) {
        super(drone);
        this.drone = drone;
    }

    /** Faces this place during the next tick, instead of the way it flies. */
    void watch(Vec3 place) {
        watched = place;
    }

    @Override
    public void tick() {
        Vec3 wanted = Vec3.ZERO;
        if (operation == Operation.MOVE_TO) {
            operation = Operation.WAIT;
            Vec3 way = new Vec3(wantedX, wantedY, wantedZ).subtract(drone.position());
            double top = DroneEntity.CRUISE * speedModifier * drone.vigor();
            double speed = drone.getNavigation().isDone()
                    ? Math.min(top, way.length() * BRAKE_PER_BLOCK) : Math.min(top, MAX_ON_PATH);
            wanted = way.normalize().scale(speed);
        }
        Vec3 now = drone.getDeltaMovement().lerp(wanted, RESPONSE);
        drone.setDeltaMovement(now);

        Vec3 toward = watched != null ? watched.subtract(drone.position()) : now.horizontalDistance() > 0.05 ? now : null;
        if (toward != null && toward.horizontalDistanceSqr() > 1.0E-4) {
            float yaw = (float) (Mth.atan2(toward.z, toward.x) * Mth.RAD_TO_DEG) - 90;
            drone.setYRot(Mth.approachDegrees(drone.getYRot(), yaw, TURN));
        }
        watched = null;
    }
}
