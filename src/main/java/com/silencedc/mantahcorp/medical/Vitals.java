package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * What a scan shows about the body of one dinosaur, straight from Jurassic Reborn and Minecraft.
 *
 * @param days     how many days it has lived
 * @param energy   how well fed it is, in percent
 * @param water    how much it has drunk, in percent
 * @param ailments translation keys of the harmful effects on it, such as poison
 */
public record Vitals(float health, float maxHealth, boolean asleep, int days, boolean male, boolean pregnant, int energy, int water,
                     boolean starving, boolean dehydrated, List<String> ailments) {
    public static final Codec<Vitals> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("health").forGetter(Vitals::health),
            Codec.FLOAT.fieldOf("max_health").forGetter(Vitals::maxHealth),
            Codec.BOOL.fieldOf("asleep").forGetter(Vitals::asleep),
            Codec.INT.fieldOf("days").forGetter(Vitals::days),
            Codec.BOOL.fieldOf("male").forGetter(Vitals::male),
            Codec.BOOL.fieldOf("pregnant").forGetter(Vitals::pregnant),
            Codec.INT.fieldOf("energy").forGetter(Vitals::energy),
            Codec.INT.fieldOf("water").forGetter(Vitals::water),
            Codec.BOOL.fieldOf("starving").forGetter(Vitals::starving),
            Codec.BOOL.fieldOf("dehydrated").forGetter(Vitals::dehydrated),
            Codec.STRING.listOf().fieldOf("ailments").forGetter(Vitals::ailments)
    ).apply(i, Vitals::new));

    public float fraction() {
        return maxHealth <= 0 ? 0 : Math.clamp(health / maxHealth, 0, 1);
    }

    /** Whether something other than wounds is wrong with it. */
    public boolean ill() {
        return starving || dehydrated || !ailments.isEmpty();
    }

    public Triage triage() {
        return Triage.of(fraction(), ill());
    }
}
