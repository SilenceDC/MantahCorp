package com.silencedc.mantahcorp.containment;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** What an area is for. */
public enum AreaPurpose {
    PADDOCK,
    /** Dinosaurs stay here for a while after a serious treatment. */
    RECOVERY,
    /** Dinosaurs stay here until somebody lets them out. Its doors open only for security staff and robots. */
    QUARANTINE;

    public static final Codec<AreaPurpose> CODEC = MoreCodecs.enumByName(AreaPurpose.class);
}
