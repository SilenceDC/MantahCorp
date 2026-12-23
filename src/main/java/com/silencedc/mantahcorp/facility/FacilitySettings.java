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
public record FacilitySettings(boolean feeding, FoodUse foodUse, boolean supplyFlights, int supplyDays, boolean power) {
    /** How much a meal takes out of the feeding station. */
    public enum FoodUse {
        LOW(0.5), NORMAL(1), HIGH(2);

        public final double factor;

        FoodUse(double factor) {
            this.factor = factor;
        }
    }

    private static final List<Integer> DAYS = List.of(1, 2, 3, 5, 7, 14);

    public static final FacilitySettings DEFAULT = new FacilitySettings(true, FoodUse.NORMAL, true, 3, false);

    public static final Codec<FacilitySettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("feeding", DEFAULT.feeding).forGetter(FacilitySettings::feeding),
            MoreCodecs.enumByName(FoodUse.class).optionalFieldOf("food_use", DEFAULT.foodUse).forGetter(FacilitySettings::foodUse),
            Codec.BOOL.optionalFieldOf("supply_flights", DEFAULT.supplyFlights).forGetter(FacilitySettings::supplyFlights),
            Codec.intRange(1, 1000).optionalFieldOf("supply_days", DEFAULT.supplyDays).forGetter(FacilitySettings::supplyDays),
            Codec.BOOL.optionalFieldOf("power", DEFAULT.power).forGetter(FacilitySettings::power)
    ).apply(i, FacilitySettings::new));

    /** One line on the settings page. */
    public enum Setting {
        FEEDING, FOOD_USE, SUPPLY_FLIGHTS, SUPPLY_DAYS, POWER;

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
            case FEEDING -> new FacilitySettings(!feeding, foodUse, supplyFlights, supplyDays, power);
            case FOOD_USE -> new FacilitySettings(feeding, FoodUse.values()[Math.floorMod(foodUse.ordinal() + step, FoodUse.values().length)], supplyFlights, supplyDays, power);
            case SUPPLY_FLIGHTS -> new FacilitySettings(feeding, foodUse, !supplyFlights, supplyDays, power);
            case SUPPLY_DAYS -> new FacilitySettings(feeding, foodUse, supplyFlights, DAYS.get(Math.floorMod(Math.max(0, DAYS.indexOf(supplyDays)) + step, DAYS.size())), power);
            case POWER -> new FacilitySettings(feeding, foodUse, supplyFlights, supplyDays, !power);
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
        };
    }

    private static String onOff(boolean on) {
        return on ? "on" : "off";
    }
}
