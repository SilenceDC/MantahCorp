package com.silencedc.mantahcorp.security;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** The kinds of security unit. Each has one role during a recovery. */
public enum UnitType {
    /** Quadruped. Locates and tracks. */
    BRAD("BRAD"),
    /** Humanoid. Ground support. */
    BRAD_X("BRAD-X"),
    /** Airborne containment. */
    DRONE("DRONE"),
    /** Carries sleeping dinosaurs. */
    TRANSPORTER("TRUCK"),
    /** Containment under water. */
    WATER_DRONE("AQUA");

    public static final Codec<UnitType> CODEC = MoreCodecs.enumByName(UnitType.class);

    private final String prefix;

    UnitType(String prefix) {
        this.prefix = prefix;
    }

    public String callsign(int number) {
        return "%s-%03d".formatted(prefix, number);
    }
}
