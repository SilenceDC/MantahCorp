package com.silencedc.mantahcorp.infrastructure;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

public enum DoorMode {
    /** Opens by itself for whoever has access. */
    AUTOMATIC,
    /** Stays shut for everyone, robots included. */
    LOCKED,
    /** Stays open. A lockdown still closes it. */
    OPEN;

    public static final Codec<DoorMode> CODEC = MoreCodecs.enumByName(DoorMode.class);
}
