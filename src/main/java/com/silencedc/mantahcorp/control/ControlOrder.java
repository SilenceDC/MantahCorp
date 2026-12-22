package com.silencedc.mantahcorp.control;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** What a chipped dinosaur has been told to do. */
public enum ControlOrder {
    /** Nothing: it lives its own life. */
    NONE,
    /** Stand still. */
    STAY,
    /** Accompany the person who gave the order. */
    FOLLOW,
    /** Walk to a place, then stay there. */
    MOVE,
    /** Attack one creature, then stay. */
    ATTACK,
    SLEEP;

    public static final Codec<ControlOrder> CODEC = MoreCodecs.enumByName(ControlOrder.class);
}
