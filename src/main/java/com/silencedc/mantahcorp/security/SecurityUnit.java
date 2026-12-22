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

    /** What it is doing, as the last part of a {@code tablet.mantahcorp.status.*} translation key. */
    default String activity() {
        return isOperational() ? "available" : "standby";
    }

    /** Gives a standing order. Returns false if this unit cannot carry it out. */
    default boolean order(UnitOrder order, UUID issuedBy) {
        return false;
    }

    void onAssigned(Incident incident);

    void onReleased(Incident incident, ReleaseReason reason);
}
