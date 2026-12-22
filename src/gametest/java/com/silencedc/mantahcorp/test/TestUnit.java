package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.ReleaseReason;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitType;

import java.util.UUID;

/** Stands in for the robots and drones that arrive in later phases. */
public final class TestUnit implements SecurityUnit {
    private final UUID id = UUID.randomUUID();
    private final UnitType type;
    private final FacilityPos position;
    private final float battery;

    public TestUnit(UnitType type, FacilityPos position, float battery) {
        this.type = type;
        this.position = position;
        this.battery = battery;
    }

    @Override
    public UUID unitId() {
        return id;
    }

    @Override
    public UnitType unitType() {
        return type;
    }

    @Override
    public FacilityPos unitPosition() {
        return position;
    }

    @Override
    public float batteryLevel() {
        return battery;
    }

    @Override
    public boolean isOperational() {
        return true;
    }

    @Override
    public void onAssigned(Incident incident) {}

    @Override
    public void onReleased(Incident incident, ReleaseReason reason) {}
}
