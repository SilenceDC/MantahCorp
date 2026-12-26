package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

/**
 * The settings for how dinosaurs feel.
 *
 * @param moods     whether they have moods at all
 * @param outbreaks how often one that feels terrible tries to break through a gate
 */
public record LivingSettings(boolean moods, Outbreaks outbreaks) {
    public enum Outbreaks {
        NEVER(0), RARE(0.03), NORMAL(0.1), OFTEN(0.3);

        /** In each minute. */
        public final double chance;

        Outbreaks(double chance) {
            this.chance = chance;
        }
    }

    public static final LivingSettings DEFAULT = new LivingSettings(true, Outbreaks.NEVER);

    static final Codec<LivingSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("moods", DEFAULT.moods).forGetter(LivingSettings::moods),
            MoreCodecs.enumByName(Outbreaks.class).optionalFieldOf("outbreaks", DEFAULT.outbreaks).forGetter(LivingSettings::outbreaks)
    ).apply(i, LivingSettings::new));

    LivingSettings withMoods(boolean moods) {
        return new LivingSettings(moods, outbreaks);
    }

    LivingSettings with(Outbreaks outbreaks) {
        return new LivingSettings(moods, outbreaks);
    }
}
