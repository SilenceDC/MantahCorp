package com.silencedc.mantahcorp.robot;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;

/** Steers like a vehicle with every wheel turned: it turns first, and drives off once it points the right way. */
final class TransporterMoveControl extends MoveControl {
    private static final float TURN = 4;
    private static final float DRIVE_WITHIN = 25;

    private boolean creeping;
    private float creepSpeed;
    private float creepYaw;

    TransporterMoveControl(TransporterEntity transporter) {
        super(transporter);
    }

    /** Straight ahead or backwards, for this tick only. */
    void creep(float speed, float yaw) {
        creeping = true;
        creepSpeed = speed;
        creepYaw = yaw;
    }

    @Override
    public void tick() {
        if (creeping) {
            creeping = false;
            operation = Operation.WAIT;
            mob.setYRot(Mth.approachDegrees(mob.getYRot(), creepYaw, TURN / 2));
            boolean straight = Math.abs(Mth.wrapDegrees(creepYaw - mob.getYRot())) < 3;
            float speed = straight ? (float) (Math.abs(creepSpeed) * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)) : 0;
            mob.setSpeed(speed);
            mob.setZza(Math.signum(creepSpeed) * speed);
            return;
        }
        if (operation != Operation.MOVE_TO) {
            mob.setSpeed(0);
            mob.setZza(0);
            return;
        }
        operation = Operation.WAIT;
        double dx = wantedX - mob.getX();
        double dz = wantedZ - mob.getZ();
        if (dx * dx + dz * dz < 0.01) {
            mob.setZza(0);
            return;
        }
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90;
        mob.setYRot(Mth.approachDegrees(mob.getYRot(), yaw, TURN));
        float off = Math.abs(Mth.wrapDegrees(yaw - mob.getYRot()));
        if (off < DRIVE_WITHIN) {
            mob.setSpeed((float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
        } else {
            mob.setSpeed(0);
            mob.setZza(0);
        }
    }
}
