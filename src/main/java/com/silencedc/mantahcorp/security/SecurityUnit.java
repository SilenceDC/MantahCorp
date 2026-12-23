package com.silencedc.mantahcorp.security;

import com.silencedc.mantahcorp.core.FacilityPos;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Optional;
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

    /** Goes to a place and guards it from now on. */
    default boolean guard(BlockPos ground) {
        return false;
    }

    /** Goes along these places in a loop. */
    default boolean patrol(List<BlockPos> grounds) {
        return false;
    }

    /** The places of its patrol, or none if it does not patrol. */
    default List<BlockPos> patrolRoute() {
        return List.of();
    }

    /** Walks around in a containment area from now on. */
    default boolean inspect(UUID area) {
        return false;
    }

    /** The area it walks around in, if that is its order. */
    default Optional<UUID> inspects() {
        return Optional.empty();
    }

    void onAssigned(Incident incident);

    void onReleased(Incident incident, ReleaseReason reason);
}
