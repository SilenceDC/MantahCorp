package com.silencedc.mantahcorp.behavior;

import java.util.Locale;
import java.util.UUID;

/** The character of one dinosaur. It is born with it, and people find out with an experiment. */
public enum Temperament {
    /** Comes to look at everything, and gets bored soon. */
    CURIOUS,
    /** Does not like people close by. */
    SHY,
    /** Needs more room than others. */
    BOLD,
    /** Hardly anything upsets it. */
    EASYGOING;

    public static Temperament of(UUID dinosaur) {
        long bits = dinosaur.getMostSignificantBits() ^ dinosaur.getLeastSignificantBits();
        return values()[Math.floorMod(Long.hashCode(bits * 0x9E3779B97F4A7C15L), values().length)];
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
