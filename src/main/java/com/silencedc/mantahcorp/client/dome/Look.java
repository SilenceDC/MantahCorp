package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeWeather;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * How a climate looks at one moment of the day. Two of these are mixed while the climate changes.
 *
 * @param cover  how much of the sky is cloud, from 0 to 1
 * @param haze   how much of the sky disappears in rain, snow or sand
 * @param sight  how far one can see, in blocks
 * @param light  the color of full daylight in this climate, at its brightness
 */
record Look(Vector3f zenith, Vector3f horizon, Vector3f clouds, Vector3f ground, float cover, float haze, float sight, Vector3f light,
            float rain, float snow, float sand, float wind, float storm) {
    private static final Vector3f NIGHT_ZENITH = new Vector3f(0.012F, 0.02F, 0.06F);
    private static final Vector3f NIGHT_HORIZON = new Vector3f(0.05F, 0.08F, 0.17F);
    private static final Vector3f DUSK = new Vector3f(0.95F, 0.46F, 0.26F);
    private static final Vector3f DUSK_ZENITH = new Vector3f(0.22F, 0.20F, 0.45F);
    /** Between the redwoods the evening is amber under a deep green blue. */
    private static final Vector3f WOODS_DUSK = new Vector3f(0.98F, 0.64F, 0.30F);
    private static final Vector3f WOODS_DUSK_ZENITH = new Vector3f(0.10F, 0.24F, 0.32F);
    private static final Vector3f MOONLIGHT = new Vector3f(0.13F, 0.17F, 0.28F);

    /** {@code sun} is the height of the sun: 1 at noon, 0 at the horizon. */
    static Look of(Climate climate, float sun) {
        Vector3f zenith;
        Vector3f horizon;
        Vector3f ground;
        switch (climate.preset()) {
            case RAINFOREST -> {
                zenith = color(0x4C8FBE);
                horizon = color(0xBBD8D4);
                ground = color(0x3E6B43);
            }
            case DESERT -> {
                zenith = color(0x3A7BD0);
                horizon = color(0xF0DCB4);
                ground = color(0xB26A44);
            }
            case ARCTIC -> {
                zenith = color(0x5C9BDA);
                horizon = color(0xDDEDF8);
                ground = color(0xDCE8F2);
            }
            case SWAMP -> {
                zenith = color(0x7C9A9B);
                horizon = color(0xB9C4AE);
                ground = color(0x3F4F33);
            }
            case REDWOOD -> {
                zenith = color(0x5E9DB4);
                horizon = color(0xECE3C4);
                ground = color(0x2F5B40);
            }
            default -> {
                zenith = color(0x2F86EC);
                horizon = color(0xAFDDF8);
                ground = color(0x4E8A4C);
            }
        }
        Vector3f clouds = color(0xFFFFFF);
        Vector3f light = new Vector3f(1, 1, 1);
        float damp = climate.humidity() / 100F;
        float cover = 0.12F + 0.42F * damp;
        float haze = 0.25F * damp * damp;
        float sight = 360 - 230 * damp;
        float rain = 0;
        float snow = 0;
        float sand = 0;
        float wind = 0.15F;
        float storm = 0;
        DomeWeather weather = climate.sky();
        switch (weather) {
            case RAIN -> {
                mix(zenith, 0x59646F, 0.75F);
                mix(horizon, 0x8C979E, 0.75F);
                mix(clouds, 0x9AA3AB, 0.8F);
                light.set(0.74F, 0.79F, 0.84F);
                cover = 0.82F;
                haze = 0.3F;
                sight = 110;
                rain = 0.85F;
                wind = 0.25F;
            }
            case THUNDERSTORM -> {
                mix(zenith, 0x232932, 0.92F);
                mix(horizon, 0x4A535D, 0.92F);
                mix(clouds, 0x565E68, 0.95F);
                light.set(0.46F, 0.51F, 0.60F);
                cover = 0.95F;
                haze = 0.35F;
                sight = 80;
                rain = 1;
                wind = 0.6F;
                storm = 1;
            }
            case SNOW -> {
                mix(zenith, 0x9FAEBC, 0.8F);
                mix(horizon, 0xD3DCE4, 0.8F);
                mix(clouds, 0xDDE4EA, 0.7F);
                light.set(0.86F, 0.90F, 0.96F);
                cover = 0.8F;
                haze = 0.4F;
                sight = 80;
                snow = 0.9F;
                wind = 0.2F;
            }
            case BLIZZARD -> {
                mix(zenith, 0xAAB6C2, 0.95F);
                mix(horizon, 0xCBD5DE, 0.95F);
                mix(clouds, 0xC6D0DA, 0.9F);
                light.set(0.74F, 0.80F, 0.90F);
                cover = 1;
                haze = 0.86F;
                sight = 24;
                snow = 1;
                wind = 1;
            }
            case SANDSTORM -> {
                mix(zenith, 0x9A6A38, 0.95F);
                mix(horizon, 0xC99A5E, 0.95F);
                mix(clouds, 0xB98A52, 0.95F);
                light.set(0.90F, 0.70F, 0.46F);
                cover = 1;
                haze = 0.86F;
                sight = 20;
                sand = 1;
                wind = 1;
            }
            case FOG -> {
                mix(zenith, 0xA9B5AE, 0.75F);
                mix(horizon, 0xBCC5BB, 0.6F);
                mix(clouds, 0xC3CCC4, 0.8F);
                light.set(0.78F, 0.83F, 0.78F);
                cover = 0.75F;
                haze = 0.42F;
                sight = 42;
                wind = 0.05F;
            }
            default -> { }
        }

        // The time of day.
        float day = Mth.clamp((sun + 0.12F) / 0.34F, 0, 1);
        float dusk = Math.max(0, 1 - Math.abs(sun - 0.02F) / 0.24F) * (1 - 0.75F * haze) * (1 - 0.6F * Math.max(0, cover - 0.55F) / 0.45F);
        boolean woods = climate.preset() == ClimatePreset.REDWOOD;
        float brightness = climate.light() / 100F;
        Vector3f nightTint = new Vector3f(zenith).mul(0.05F);
        zenith = new Vector3f(NIGHT_ZENITH).add(nightTint).lerp(zenith, day).lerp(woods ? WOODS_DUSK_ZENITH : DUSK_ZENITH, dusk * (woods ? 0.85F : 0.6F));
        horizon = new Vector3f(NIGHT_HORIZON).lerp(horizon, day).lerp(woods ? WOODS_DUSK : DUSK, dusk * 0.8F);
        clouds.mul(0.10F + 0.90F * day).lerp(new Vector3f(0.98F, 0.60F, 0.55F), dusk * 0.5F);
        light = new Vector3f(MOONLIGHT).lerp(light, day).lerp(new Vector3f(0.95F, 0.70F, 0.55F), dusk * 0.45F * day);
        ground.mul(0.12F + 0.88F * day).lerp(new Vector3f(horizon), 0.35F);
        float shown = 0.12F + 0.88F * brightness;
        zenith.mul(shown);
        horizon.mul(shown);
        clouds.mul(shown);
        ground.mul(shown);
        light.mul(0.10F + 0.90F * brightness);
        return new Look(zenith, horizon, clouds, ground, cover, haze, sight, light, rain, snow, sand, wind, storm);
    }

    /** Halfway values between two looks. */
    Look mixedWith(Look other, float t) {
        if (t <= 0) {
            return this;
        }
        return new Look(new Vector3f(zenith).lerp(other.zenith, t), new Vector3f(horizon).lerp(other.horizon, t),
                new Vector3f(clouds).lerp(other.clouds, t), new Vector3f(ground).lerp(other.ground, t),
                Mth.lerp(t, cover, other.cover), Mth.lerp(t, haze, other.haze),
                // Sight as its opposite, so fog comes and goes evenly.
                1 / Mth.lerp(t, 1 / sight, 1 / other.sight), new Vector3f(light).lerp(other.light, t),
                Mth.lerp(t, rain, other.rain), Mth.lerp(t, snow, other.snow), Mth.lerp(t, sand, other.sand),
                Mth.lerp(t, wind, other.wind), Mth.lerp(t, storm, other.storm));
    }

    private static Vector3f color(int rgb) {
        return new Vector3f((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
    }

    private static void mix(Vector3f color, int rgb, float t) {
        color.lerp(color(rgb), t);
    }
}
