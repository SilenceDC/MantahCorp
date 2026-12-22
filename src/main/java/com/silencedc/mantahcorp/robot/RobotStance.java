package com.silencedc.mantahcorp.robot;

/** What a robot's body is doing while it is not walking anywhere. */
public enum RobotStance {
    STANDING, SITTING,
    /** Crouched on a charging station. */
    CHARGING;

    static final RobotStance[] VALUES = values();
}
