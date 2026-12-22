package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.MoreCodecs;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;

/** The border of a containment area, as clients draw it. Round for domes. Both corners are inclusive. */
public record Boundary(String name, boolean round, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Tone tone) {
    static final Codec<Tone> TONE = MoreCodecs.enumByName(Tone.class);

    public static final Codec<Boundary> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Boundary::name),
            Codec.BOOL.fieldOf("round").forGetter(Boundary::round),
            Codec.INT.fieldOf("min_x").forGetter(Boundary::minX),
            Codec.INT.fieldOf("min_y").forGetter(Boundary::minY),
            Codec.INT.fieldOf("min_z").forGetter(Boundary::minZ),
            Codec.INT.fieldOf("max_x").forGetter(Boundary::maxX),
            Codec.INT.fieldOf("max_y").forGetter(Boundary::maxY),
            Codec.INT.fieldOf("max_z").forGetter(Boundary::maxZ),
            TONE.fieldOf("tone").forGetter(Boundary::tone)
    ).apply(i, Boundary::new));

    public static Boundary of(ContainmentArea area, boolean round, Tone tone) {
        return new Boundary(area.name(), round, area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ(), tone);
    }
}
