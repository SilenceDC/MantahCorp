package com.silencedc.mantahcorp.medical;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmPoseTest {
    @Test
    void handArrivesWhereItShould() {
        for (double x = -2.5; x <= 2.5; x += 0.5) {
            for (double z = -2.5; z <= 2.5; z += 0.5) {
                for (double y = 1; y <= 3.5; y += 0.5) {
                    double reach = Math.sqrt(x * x + z * z + Math.pow(y - ArmPose.SHOULDER, 2));
                    if (reach > 0.9 && reach < ArmPose.UPPER + ArmPose.FORE - 0.1) {
                        assertArrayEquals(new double[]{x, y, z}, ArmPose.reaching(x, y, z).hand(), 1e-4, x + ", " + y + ", " + z);
                    }
                }
            }
        }
    }

    @Test
    void elbowStaysAboveTheShoulder() {
        for (double far = 1.5; far <= 4; far += 0.25) {
            assertTrue(Math.cos(ArmPose.reaching(far, 2, 0).upper()) > 0, "elbow hangs down at " + far);
        }
    }

    @Test
    void takesTheShortWayAround() {
        ArmPose almostBehind = new ArmPose(3, 0, 0);
        assertTrue(almostBehind.towards(new ArmPose(-3, 0, 0), 0.5F).yaw() > 3);
    }
}
