package com.silencedc.mantahcorp.medical;

import net.minecraft.util.Mth;

/**
 * How a treatment arm with two joints stands, in radians. Plain arithmetic, so tests can prove that the
 * hand arrives where it should.
 *
 * @param yaw   to the left, seen from above, starting north
 * @param upper how far the upper arm leans forward from upright
 * @param fore  how far the forearm bends forward from there
 */
public record ArmPose(float yaw, float upper, float fore) {
    /** In blocks: the shoulder above the floor, and both parts of the arm, the hand included. */
    public static final double SHOULDER = 20 / 16.0;
    public static final double UPPER = 36 / 16.0;
    public static final double FORE = 40 / 16.0;

    /** Folded over its foot. */
    public static ArmPose resting(float yaw) {
        return new ArmPose(yaw, -0.45F, 2.45F);
    }

    /** Reaches for a place relative to the middle of the foot, as far as the arm goes. */
    public static ArmPose reaching(double x, double y, double z) {
        double far = Math.sqrt(x * x + z * z);
        double up = y - SHOULDER;
        double reach = Mth.clamp(Math.sqrt(far * far + up * up), Math.abs(FORE - UPPER) + 0.6, UPPER + FORE - 0.01);
        double direction = Math.atan2(far, up);
        double shoulder = Math.acos((UPPER * UPPER + reach * reach - FORE * FORE) / (2 * UPPER * reach));
        double elbow = Math.acos((UPPER * UPPER + FORE * FORE - reach * reach) / (2 * UPPER * FORE));
        return new ArmPose((float) Math.atan2(-x, -z), (float) (direction - shoulder), (float) (Math.PI - elbow));
    }

    /** Where the hand is, relative to the middle of the foot. */
    public double[] hand() {
        double far = Math.sin(upper) * UPPER + Math.sin(upper + fore) * FORE;
        double up = SHOULDER + Math.cos(upper) * UPPER + Math.cos(upper + fore) * FORE;
        return new double[]{-Math.sin(yaw) * far, up, -Math.cos(yaw) * far};
    }

    /** The direction from the elbow to the hand, one block long. */
    public double[] pointing() {
        double far = Math.sin(upper + fore);
        return new double[]{-Math.sin(yaw) * far, Math.cos(upper + fore), -Math.cos(yaw) * far};
    }

    public ArmPose towards(ArmPose goal, float part) {
        float turn = Mth.wrapDegrees((goal.yaw - yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        return new ArmPose(yaw + turn * part, Mth.lerp(part, upper, goal.upper), Mth.lerp(part, fore, goal.fore));
    }
}
