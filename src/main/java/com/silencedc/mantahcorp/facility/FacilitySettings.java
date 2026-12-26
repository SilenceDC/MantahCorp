package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * What this world wants from the facility. Whatever can cause trouble is off until somebody switches it on,
 * so a facility from an older version goes on as it was.
 *
 * @param supplyDays Minecraft days from one supply flight to the next
 */
public record FacilitySettings(boolean feeding, FoodUse foodUse, boolean supplyFlights, int supplyDays, boolean power, LabSettings lab,
                               LivingSettings living) {
    /** How much a meal takes out of the feeding station. */
    public enum FoodUse {
        LOW(0.5), NORMAL(1), HIGH(2);

        public final double factor;

        FoodUse(double factor) {
            this.factor = factor;
        }
    }

    private static final List<Integer> DAYS = List.of(1, 2, 3, 5, 7, 14);

    public static final FacilitySettings DEFAULT = new FacilitySettings(true, FoodUse.NORMAL, true, 3, false, LabSettings.DEFAULT, LivingSettings.DEFAULT);

    public static final Codec<FacilitySettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("feeding", DEFAULT.feeding).forGetter(FacilitySettings::feeding),
            MoreCodecs.enumByName(FoodUse.class).optionalFieldOf("food_use", DEFAULT.foodUse).forGetter(FacilitySettings::foodUse),
            Codec.BOOL.optionalFieldOf("supply_flights", DEFAULT.supplyFlights).forGetter(FacilitySettings::supplyFlights),
            Codec.intRange(1, 1000).optionalFieldOf("supply_days", DEFAULT.supplyDays).forGetter(FacilitySettings::supplyDays),
            Codec.BOOL.optionalFieldOf("power", DEFAULT.power).forGetter(FacilitySettings::power),
            LabSettings.CODEC.optionalFieldOf("lab", LabSettings.DEFAULT).forGetter(FacilitySettings::lab),
            LivingSettings.CODEC.optionalFieldOf("living", LivingSettings.DEFAULT).forGetter(FacilitySettings::living)
    ).apply(i, FacilitySettings::new));

    /** One line on the settings page. */
    public enum Setting {
        FEEDING, FOOD_USE, SUPPLY_FLIGHTS, SUPPLY_DAYS, POWER, RESEARCH, RESEARCH_SPEED, ROBOT_WEAR, BUILDING_COSTS, MOODS, OUTBREAKS;

        /** The tablet selects rows by such a number. */
        public UUID id() {
            return UUID.nameUUIDFromBytes(("mantahcorp:setting/" + key()).getBytes(StandardCharsets.UTF_8));
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Optional<Setting> of(UUID id) {
            for (Setting setting : values()) {
                if (setting.id().equals(id)) {
                    return Optional.of(setting);
                }
            }
            return Optional.empty();
        }
    }

    /** The next value of one setting, or the one before. */
    public FacilitySettings turned(Setting setting, boolean forward) {
        int step = forward ? 1 : -1;
        return switch (setting) {
            case FEEDING -> new FacilitySettings(!feeding, foodUse, supplyFlights, supplyDays, power, lab, living);
            case FOOD_USE -> new FacilitySettings(feeding, FoodUse.values()[Math.floorMod(foodUse.ordinal() + step, FoodUse.values().length)], supplyFlights, supplyDays, power, lab, living);
            case SUPPLY_FLIGHTS -> new FacilitySettings(feeding, foodUse, !supplyFlights, supplyDays, power, lab, living);
            case SUPPLY_DAYS -> new FacilitySettings(feeding, foodUse, supplyFlights, DAYS.get(Math.floorMod(Math.max(0, DAYS.indexOf(supplyDays)) + step, DAYS.size())), power, lab, living);
            case POWER -> new FacilitySettings(feeding, foodUse, supplyFlights, supplyDays, !power, lab, living);
            case RESEARCH -> with(lab.withResearch(!lab.research()));
            case RESEARCH_SPEED -> with(lab.with(next(LabSettings.Speed.values(), lab.speed(), step)));
            case ROBOT_WEAR -> with(lab.with(next(LabSettings.Wear.values(), lab.wear(), step)));
            case BUILDING_COSTS -> with(lab.withCosts(!lab.costs()));
            case MOODS -> with(living.withMoods(!living.moods()));
            case OUTBREAKS -> with(living.with(next(LivingSettings.Outbreaks.values(), living.outbreaks(), step)));
        };
    }

    /** The value in one word or number, for a translation key and for the log. */
    public String value(Setting setting) {
        return switch (setting) {
            case FEEDING -> onOff(feeding);
            case FOOD_USE -> foodUse.name().toLowerCase(Locale.ROOT);
            case SUPPLY_FLIGHTS -> onOff(supplyFlights);
            case SUPPLY_DAYS -> Integer.toString(supplyDays);
            case POWER -> onOff(power);
            case RESEARCH -> onOff(lab.research());
            case RESEARCH_SPEED -> lab.speed().name().toLowerCase(Locale.ROOT);
            case ROBOT_WEAR -> lab.wear().name().toLowerCase(Locale.ROOT);
            case BUILDING_COSTS -> onOff(lab.costs());
            case MOODS -> onOff(living.moods());
            case OUTBREAKS -> living.outbreaks().name().toLowerCase(Locale.ROOT);
        };
    }

    private FacilitySettings with(LabSettings lab) {
        return new FacilitySettings(feeding, foodUse, supplyFlights, supplyDays, power, lab, living);
    }

    private FacilitySettings with(LivingSettings living) {
        return new FacilitySettings(feeding, foodUse, supplyFlights, supplyDays, power, lab, living);
    }

    private static <T extends Enum<T>> T next(T[] all, T now, int step) {
        return all[Math.floorMod(now.ordinal() + step, all.length)];
    }

    private static String onOff(boolean on) {
        return on ? "on" : "off";
    }
}
