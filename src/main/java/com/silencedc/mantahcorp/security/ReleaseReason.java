package com.silencedc.mantahcorp.security;

public enum ReleaseReason {
    /** The dinosaur is back in containment, or the incident no longer exists. */
    INCIDENT_CLOSED,
    /** An operator ordered the units to stand down. */
    STOOD_DOWN,
    /** The others can finish without it. */
    NOT_NEEDED,
    LOW_BATTERY,
    /** The unit is gone, disabled, or in another dimension. */
    UNAVAILABLE,
    /** The unit reported that it cannot reach the dinosaur. */
    UNREACHABLE
}
