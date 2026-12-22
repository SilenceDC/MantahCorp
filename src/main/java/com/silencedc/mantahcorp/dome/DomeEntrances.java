package com.silencedc.mantahcorp.dome;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** Which airlocks a dome gets. */
public enum DomeEntrances {
    /** One for people and robots on foot. */
    PEOPLE,
    /** One for dinosaurs and transporters. */
    LARGE,
    /** A large one in front and a small one at the back. */
    BOTH;

    public static final Codec<DomeEntrances> CODEC = MoreCodecs.enumByName(DomeEntrances.class);
}
