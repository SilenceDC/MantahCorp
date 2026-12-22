package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** How badly a dinosaur is off. This alone decides who is sent and what is done. */
public enum Triage {
    HEALTHY,
    /** Heals by itself. Nobody is sent. */
    SCRATCHED,
    /** A B.R.A.D. with medicine is enough. */
    LIGHT,
    /** Has to go to a treatment bay. */
    SERIOUS,
    CRITICAL;

    public static final Codec<Triage> CODEC = MoreCodecs.enumByName(Triage.class);

    /** From here on it is well. */
    public static final float WELL = 0.9F;
    static final float LIGHT_BELOW = 0.7F;
    static final float SERIOUS_BELOW = 0.45F;
    static final float CRITICAL_BELOW = 0.25F;

    public static Triage of(float fraction, boolean ill) {
        if (fraction < CRITICAL_BELOW) {
            return CRITICAL;
        }
        if (fraction < SERIOUS_BELOW) {
            return SERIOUS;
        }
        if (fraction < LIGHT_BELOW || ill) {
            return LIGHT;
        }
        return fraction < WELL ? SCRATCHED : HEALTHY;
    }

    public boolean needsCare() {
        return this.compareTo(LIGHT) >= 0;
    }

    public boolean needsBay() {
        return this.compareTo(SERIOUS) >= 0;
    }
}
