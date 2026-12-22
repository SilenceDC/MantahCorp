package com.silencedc.mantahcorp.security;

import com.silencedc.mantahcorp.core.FacilityPos;

import java.util.UUID;

/**
 * What the security network needs to know about a robot or drone. Entities implement this; the
 * network never depends on entity classes.
 */
public interface SecurityUnit {
    UUID unitId();

    UnitType unitType();

    FacilityPos unitPosition();

    /** Charge from 0 to 1. */
    float batteryLevel();

    /** False while destroyed, disabled, or under a manual order that must not be interrupted. */
    boolean isOperational();

    void onAssigned(Incident incident);

    void onReleased(Incident incident, ReleaseReason reason);
}
