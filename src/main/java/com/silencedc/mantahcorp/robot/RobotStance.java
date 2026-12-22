package com.silencedc.mantahcorp.robot;

/** How a robot holds its body when it is not walking. Set by whatever goal is running. */
public enum RobotStance {
    STANDING, SITTING,
    /** Crouched on a charging station. */
    CHARGING,
    /** Out of power. */
    OFF;

    static final RobotStance[] VALUES = values();
}
