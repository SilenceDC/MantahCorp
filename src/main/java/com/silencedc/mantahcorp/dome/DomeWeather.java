package com.silencedc.mantahcorp.dome;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

public enum DomeWeather {
    CLEAR, RAIN, THUNDERSTORM, SNOW, BLIZZARD, SANDSTORM, FOG;

    public static final Codec<DomeWeather> CODEC = MoreCodecs.enumByName(DomeWeather.class);

    private static final int FREEZES_AT = 0;
    private static final int MELTS_AT = 3;

    /** What really falls: rain freezes in the cold, and snow melts in the warmth. */
    public DomeWeather at(int temperature) {
        return switch (this) {
            case RAIN -> temperature <= FREEZES_AT ? SNOW : this;
            case THUNDERSTORM -> temperature <= FREEZES_AT ? BLIZZARD : this;
            case SNOW -> temperature > MELTS_AT ? RAIN : this;
            case BLIZZARD -> temperature > MELTS_AT ? THUNDERSTORM : this;
            default -> this;
        };
    }
}
