package com.silencedc.mantahcorp.center;

import java.util.UUID;

/** Somebody a camera sees right now. */
public record Contact(UUID id, Kind kind, String name, double x, double y, double z, boolean alarming) {
    public enum Kind { DINOSAUR, UNIT, PERSON }
}
