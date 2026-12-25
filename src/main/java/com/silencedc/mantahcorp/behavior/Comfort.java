package com.silencedc.mantahcorp.behavior;

import com.silencedc.mantahcorp.dome.ClimatePreset;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** What makes a dinosaur feel well or not. Only numbers, so tests can go through all of it. */
public final class Comfort {
    public enum Cause {
        COLD, HOT, DRY, WET, HUNGRY, THIRSTY, HURT, CROWDED, LONELY, AFRAID, BORED, VISITORS, UPSET;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** One thing that bothers it, and how much of its stress comes from it. */
    public record Strain(Cause cause, int amount) {}

    /**
     * @param temperature degrees where it is. Swimmers do not mind, see {@code climate}
     * @param climate     what it likes, or null if that does not matter
     * @param health      from 0 to 1
     * @param crowding    how much room everybody there needs, compared to what there is
     * @param company     how many of its kind it wants around
     * @param idleDays    since it last had something to do
     */
    public record Situation(ClimatePreset climate, int temperature, int humidity, int energy, int water, float health, double crowding,
                            int company, int friends, boolean threatened, boolean visitors, boolean upset, double idleDays) {}

    private static final int TEMPERATURE_TOLERANCE = 10;
    private static final int HUMIDITY_TOLERANCE = 35;
    private static final int WORST_CLIMATE = 45;
    private static final int WELL_FED = 40;
    private static final float WELL = 0.7F;
    private static final int BORED_AFTER = 3;

    /** The worst comes first. */
    public static List<Strain> strains(Situation s, Temperament temperament) {
        List<Strain> strains = new ArrayList<>();
        if (s.climate != null) {
            int away = s.temperature - s.climate.temperature();
            add(strains, away < 0 ? Cause.COLD : Cause.HOT, heat(s.climate, s.temperature), temperament);
            add(strains, s.humidity < s.climate.humidity() ? Cause.DRY : Cause.WET, damp(s.climate, s.humidity), temperament);
        }
        add(strains, Cause.HUNGRY, (WELL_FED - s.energy) * 0.7, temperament);
        add(strains, Cause.THIRSTY, (WELL_FED - s.water) * 0.7, temperament);
        add(strains, Cause.HURT, (WELL - s.health) * 40, temperament);
        add(strains, Cause.CROWDED, Math.min(25, (s.crowding * (temperament == Temperament.BOLD ? 1.5 : 1) - 1) * 20), temperament);
        add(strains, Cause.LONELY, s.friends < s.company ? 18 : 0, temperament);
        add(strains, Cause.AFRAID, s.threatened ? 30 : 0, temperament);
        add(strains, Cause.BORED, Math.min(12, (s.idleDays - BORED_AFTER) * 4) * (temperament == Temperament.CURIOUS ? 2 : 1), temperament);
        add(strains, Cause.VISITORS, s.visitors && temperament == Temperament.SHY ? 15 : 0, temperament);
        add(strains, Cause.UPSET, s.upset ? 15 : 0, temperament);
        strains.sort(Comparator.comparingInt(Strain::amount).reversed());
        return List.copyOf(strains);
    }

    private static void add(List<Strain> strains, Cause cause, double amount, Temperament temperament) {
        int felt = (int) Math.round(amount * (temperament == Temperament.EASYGOING ? 0.7 : 1));
        if (felt > 0) {
            strains.add(new Strain(cause, felt));
        }
    }

    private static double heat(ClimatePreset wanted, int temperature) {
        return Mth.clamp((Math.abs(temperature - wanted.temperature()) - TEMPERATURE_TOLERANCE) * 1.7, 0, WORST_CLIMATE);
    }

    private static double damp(ClimatePreset wanted, int humidity) {
        return Mth.clamp((Math.abs(humidity - wanted.humidity()) - HUMIDITY_TOLERANCE) * 0.4, 0, 15);
    }

    /** How badly a climate suits a species. */
    public static double misfit(ClimatePreset wanted, int temperature, int humidity) {
        return heat(wanted, temperature) + damp(wanted, humidity);
    }

    /** The climate in which those who live together feel best. */
    public static ClimatePreset best(List<ClimatePreset> wanted, ClimatePreset now) {
        ClimatePreset best = now;
        for (ClimatePreset preset : ClimatePreset.values()) {
            if (total(wanted, preset) < total(wanted, best) - 0.01) {
                best = preset;
            }
        }
        return best;
    }

    private static double total(List<ClimatePreset> wanted, ClimatePreset preset) {
        // Even inside of what they stand, closer is better.
        return wanted.stream().mapToDouble(w -> misfit(w, preset.temperature(), preset.humidity()) + Math.abs(w.temperature() - preset.temperature()) * 0.05
                + Math.abs(w.humidity() - preset.humidity()) * 0.02).sum();
    }

    /** Degrees Celsius outside, from the number Minecraft has for a biome. */
    public static int celsius(float biome) {
        return Math.round(biome <= 1 ? -10 + 37 * biome : 27 + 15 * (biome - 1));
    }

    /** Square blocks one of this width needs. */
    public static double room(float width) {
        return 40 + 60 * width * width;
    }

    /** What the strains add up to. */
    public static int target(List<Strain> strains) {
        return Math.min(100, strains.stream().mapToInt(Strain::amount).sum());
    }

    /** One step from how it feels to how it should feel here. It calms down a little faster than it gets upset. */
    public static float toward(float stress, int target) {
        return stress < target ? Math.min(target, stress + 1) : Math.max(target, stress - 1.5F);
    }

    private Comfort() {}
}
