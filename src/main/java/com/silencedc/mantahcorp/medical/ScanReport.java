package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/**
 * What a scanner says about a dinosaur.
 *
 * @param tag        the number in the facility's register, or empty if it is not registered
 * @param stage      how grown up it is, as Jurassic Reborn calls it
 * @param chip       what its control chip does, as the last part of a translation key, or "none"
 * @param advice     what to do, as the last part of a translation key
 * @param care       the stage of its medical care, as the last part of a translation key, or empty
 */
public record ScanReport(UUID id, String name, String tag, String species, String speciesName, int growth, String stage, Vitals vitals,
                         boolean tracked, String chip, String advice, String care) {
    public static final Codec<ScanReport> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(ScanReport::id),
            Codec.STRING.fieldOf("name").forGetter(ScanReport::name),
            Codec.STRING.fieldOf("tag").forGetter(ScanReport::tag),
            Codec.STRING.fieldOf("species").forGetter(ScanReport::species),
            Codec.STRING.fieldOf("species_name").forGetter(ScanReport::speciesName),
            Codec.INT.fieldOf("growth").forGetter(ScanReport::growth),
            Codec.STRING.fieldOf("stage").forGetter(ScanReport::stage),
            Vitals.CODEC.fieldOf("vitals").forGetter(ScanReport::vitals),
            Codec.BOOL.fieldOf("tracked").forGetter(ScanReport::tracked),
            Codec.STRING.fieldOf("chip").forGetter(ScanReport::chip),
            Codec.STRING.fieldOf("advice").forGetter(ScanReport::advice),
            Codec.STRING.fieldOf("care").forGetter(ScanReport::care)
    ).apply(i, ScanReport::new));

    public boolean registered() {
        return !tag.isEmpty();
    }

    public boolean needsAttention() {
        return vitals.triage().needsCare();
    }
}
