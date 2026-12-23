package com.silencedc.mantahcorp.center;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;

/**
 * What the facility has learned about one species. Every dinosaur it registers or scans adds to it.
 *
 * @param habitat the last part of a translation key
 * @param width   of the largest one seen, in blocks
 * @param health  the most of any one seen
 */
public record SpeciesRecord(String species, String name, String habitat, long firstSeen, int registered, int scans, float width, float height, float health) {
    public static final Codec<SpeciesRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("species").forGetter(SpeciesRecord::species),
            Codec.STRING.fieldOf("name").forGetter(SpeciesRecord::name),
            Codec.STRING.fieldOf("habitat").forGetter(SpeciesRecord::habitat),
            Codec.LONG.fieldOf("first_seen").forGetter(SpeciesRecord::firstSeen),
            Codec.INT.fieldOf("registered").forGetter(SpeciesRecord::registered),
            Codec.INT.fieldOf("scans").forGetter(SpeciesRecord::scans),
            Codec.FLOAT.fieldOf("width").forGetter(SpeciesRecord::width),
            Codec.FLOAT.fieldOf("height").forGetter(SpeciesRecord::height),
            Codec.FLOAT.fieldOf("health").forGetter(SpeciesRecord::health)
    ).apply(i, SpeciesRecord::new));

    public static SpeciesRecord first(DinosaurReading reading, long now) {
        return new SpeciesRecord(reading.speciesId(), reading.speciesName(), reading.marine() ? "water" : reading.flying() ? "air" : "land", now, 0, 0, 0, 0, 0);
    }

    public SpeciesRecord learned(DinosaurReading reading, boolean scan) {
        return new SpeciesRecord(species, name, habitat, firstSeen, registered + (scan ? 0 : 1), scans + (scan ? 1 : 0),
                Math.max(width, reading.width()), Math.max(height, reading.height()), Math.max(health, reading.maxHealth()));
    }
}
