package com.silencedc.mantahcorp.infrastructure;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** What one door block currently is. */
public enum DoorPhase implements StringRepresentable {
    /** Not connected yet: an ordinary block. */
    LOOSE,
    CLOSED,
    /** Closed, and robots must not plan a way through. */
    LOCKED,
    OPEN;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
