package com.silencedc.mantahcorp.security;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** How many units of each type an incident calls for. */
public record ResponsePlan(int brads, int bradXs, int drones, int waterDrones) {
    public ResponsePlan(int brads, int bradXs, int drones) {
        this(brads, bradXs, drones, 0);
    }

    /** For one that swims. */
    public static ResponsePlan inWater(int waterDrones) {
        return new ResponsePlan(0, 0, 0, waterDrones);
    }

    /** A containment formation always needs exactly four drones. */
    public static final int FORMATION_SIZE = 4;

    public static final Codec<ResponsePlan> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 64).fieldOf("brads").forGetter(ResponsePlan::brads),
            Codec.intRange(0, 64).fieldOf("brad_xs").forGetter(ResponsePlan::bradXs),
            Codec.intRange(0, 64).fieldOf("drones").forGetter(ResponsePlan::drones),
            // Added in 1.7.0.
            Codec.intRange(0, 64).optionalFieldOf("water_drones", 0).forGetter(ResponsePlan::waterDrones)
    ).apply(i, ResponsePlan::new));

    public static ResponsePlan forSize(float width, float height) {
        float size = Math.max(width, height);
        if (size < 1.5F) {
            return new ResponsePlan(1, 1, FORMATION_SIZE);
        }
        if (size < 3.5F) {
            return new ResponsePlan(2, 1, FORMATION_SIZE);
        }
        return new ResponsePlan(2, 2, FORMATION_SIZE);
    }

    public int required(UnitType type) {
        return switch (type) {
            case BRAD -> brads;
            case BRAD_X -> bradXs;
            case DRONE -> drones;
            case WATER_DRONE -> waterDrones;
            case TRANSPORTER -> 0; // Called separately, once the dinosaur sleeps.
        };
    }

    public int total() {
        return brads + bradXs + drones + waterDrones;
    }
}
