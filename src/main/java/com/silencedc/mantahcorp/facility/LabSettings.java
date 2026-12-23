package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

/**
 * The settings for the laboratory and the workshop.
 *
 * @param research without it, everything there is to find out is known already
 * @param wear     how fast robots wear out
 * @param costs    whether a new dome takes glass and parts
 */
public record LabSettings(boolean research, Speed speed, Wear wear, boolean costs) {
    public enum Speed {
        SLOW(0.5), NORMAL(1), FAST(4);

        public final double factor;

        Speed(double factor) {
            this.factor = factor;
        }
    }

    public enum Wear {
        OFF(0), LOW(1 / 15F), NORMAL(1 / 5F);

        /** How much of a robot a full battery of work wears away. */
        public final float perCharge;

        Wear(float perCharge) {
            this.perCharge = perCharge;
        }
    }

    public static final LabSettings DEFAULT = new LabSettings(true, Speed.NORMAL, Wear.OFF, false);

    static final Codec<LabSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("research", DEFAULT.research).forGetter(LabSettings::research),
            MoreCodecs.enumByName(Speed.class).optionalFieldOf("speed", DEFAULT.speed).forGetter(LabSettings::speed),
            MoreCodecs.enumByName(Wear.class).optionalFieldOf("wear", DEFAULT.wear).forGetter(LabSettings::wear),
            Codec.BOOL.optionalFieldOf("costs", DEFAULT.costs).forGetter(LabSettings::costs)
    ).apply(i, LabSettings::new));

    LabSettings withResearch(boolean research) {
        return new LabSettings(research, speed, wear, costs);
    }

    LabSettings with(Speed speed) {
        return new LabSettings(research, speed, wear, costs);
    }

    LabSettings with(Wear wear) {
        return new LabSettings(research, speed, wear, costs);
    }

    LabSettings withCosts(boolean costs) {
        return new LabSettings(research, speed, wear, costs);
    }
}
