package com.silencedc.mantahcorp.containment;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** What happens when a dinosaur leaves one particular area. */
public enum AreaResponse {
    /** Whatever is set for the whole facility. */
    FACILITY,
    AUTOMATIC,
    /** Units wait for somebody to send them. */
    ASK;

    public static final Codec<AreaResponse> CODEC = MoreCodecs.enumByName(AreaResponse.class);
}
