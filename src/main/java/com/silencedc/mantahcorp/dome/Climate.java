package com.silencedc.mantahcorp.dome;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;

/**
 * The settings of one dome. Values outside their range are brought back into it, so nothing a client
 * sends can do harm.
 *
 * @param temperature degrees Celsius
 * @param humidity    percent; it makes haze and clouds
 * @param light       percent of full daylight
 * @param worldClock  whether it is day in the dome when it is day outside
 * @param time        the time of day if it is not, in ticks like Minecraft counts them
 */
public record Climate(ClimatePreset preset, DomeWeather weather, int temperature, int humidity, int light, boolean worldClock, int time) {
    public static final int COLDEST = -40;
    public static final int WARMEST = 50;
    public static final int DAY = 24000;

    public static final Codec<Climate> CODEC = RecordCodecBuilder.create(i -> i.group(
            ClimatePreset.CODEC.fieldOf("preset").forGetter(Climate::preset),
            DomeWeather.CODEC.fieldOf("weather").forGetter(Climate::weather),
            Codec.INT.fieldOf("temperature").forGetter(Climate::temperature),
            Codec.INT.fieldOf("humidity").forGetter(Climate::humidity),
            Codec.INT.fieldOf("light").forGetter(Climate::light),
            Codec.BOOL.fieldOf("world_clock").forGetter(Climate::worldClock),
            Codec.INT.fieldOf("time").forGetter(Climate::time)
    ).apply(i, Climate::new));

    public Climate {
        temperature = Mth.clamp(temperature, COLDEST, WARMEST);
        humidity = Mth.clamp(humidity, 0, 100);
        light = Mth.clamp(light, 0, 100);
        time = Math.floorMod(time, DAY);
    }

    public static Climate of(ClimatePreset preset) {
        return new Climate(preset, preset.weather(), preset.temperature(), preset.humidity(), 100, true, 6000);
    }

    /** Another landscape, with its own weather. Light and time stay as they are. */
    public Climate with(ClimatePreset preset) {
        return new Climate(preset, preset.weather(), preset.temperature(), preset.humidity(), light, worldClock, time);
    }

    public Climate with(DomeWeather weather) {
        return new Climate(preset, weather, temperature, humidity, light, worldClock, time);
    }

    public Climate withTemperature(int temperature) {
        return new Climate(preset, weather, temperature, humidity, light, worldClock, time);
    }

    public Climate withHumidity(int humidity) {
        return new Climate(preset, weather, temperature, humidity, light, worldClock, time);
    }

    public Climate withLight(int light) {
        return new Climate(preset, weather, temperature, humidity, light, worldClock, time);
    }

    public Climate withClock(boolean worldClock, int time) {
        return new Climate(preset, weather, temperature, humidity, light, worldClock, time);
    }

    /** What really falls at this temperature. */
    public DomeWeather sky() {
        return weather.at(temperature);
    }
}
