package com.silencedc.mantahcorp.dome;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** A kind of landscape. It decides the colors of the sky, and where the settings start. */
public enum ClimatePreset {
    TROPICAL(30, 70, DomeWeather.CLEAR),
    RAINFOREST(25, 95, DomeWeather.RAIN),
    DESERT(42, 8, DomeWeather.CLEAR),
    ARCTIC(-20, 45, DomeWeather.SNOW),
    SWAMP(19, 92, DomeWeather.FOG),
    REDWOOD(11, 60, DomeWeather.CLEAR);

    public static final Codec<ClimatePreset> CODEC = MoreCodecs.enumByName(ClimatePreset.class);

    private final int temperature;
    private final int humidity;
    private final DomeWeather weather;

    ClimatePreset(int temperature, int humidity, DomeWeather weather) {
        this.temperature = temperature;
        this.humidity = humidity;
        this.weather = weather;
    }

    public int temperature() {
        return temperature;
    }

    public int humidity() {
        return humidity;
    }

    public DomeWeather weather() {
        return weather;
    }
}
