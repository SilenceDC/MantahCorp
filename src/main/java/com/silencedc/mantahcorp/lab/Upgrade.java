package com.silencedc.mantahcorp.lab;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Locale;

/** Something a workbench builds into a robot. Every robot can have each of them once. */
public enum Upgrade {
    /** Works twice as long on one charge. */
    BATTERY(6),
    /** Half as much health again, and thicker plates. */
    ARMOR(10),
    /** A fifth faster. */
    SERVOS(8),
    /** Notices dinosaurs from farther away. */
    SENSORS(6);

    public static final Codec<Upgrade> CODEC = MoreCodecs.enumByName(Upgrade.class);

    /** Repair parts it takes. */
    public final int parts;

    Upgrade(int parts) {
        this.parts = parts;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
