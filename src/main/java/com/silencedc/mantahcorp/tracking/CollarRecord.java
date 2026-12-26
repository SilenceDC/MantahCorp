package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/**
 * A shock collar.
 *
 * @param home    the middle of where it may go
 * @param radius  how far from there, in blocks
 * @param hurting whether the last shock has not healed yet. Until then there is no other
 */
public record CollarRecord(UUID dinosaur, FacilityPos home, int radius, boolean on, boolean hurting) {
    public static final int LEAST = 16;
    public static final int MOST = 512;
    public static final int USUAL = 64;

    public static final Codec<CollarRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(CollarRecord::dinosaur),
            FacilityPos.CODEC.fieldOf("home").forGetter(CollarRecord::home),
            Codec.INT.fieldOf("radius").forGetter(CollarRecord::radius),
            Codec.BOOL.fieldOf("on").forGetter(CollarRecord::on),
            Codec.BOOL.fieldOf("hurting").forGetter(CollarRecord::hurting)
    ).apply(i, CollarRecord::new));

    public CollarRecord hurting(boolean hurting) {
        return new CollarRecord(dinosaur, home, radius, on, hurting);
    }

    /** From home, on the map. Endless in another dimension. */
    public double away(FacilityPos place) {
        return place.dimension().equals(home.dimension()) ? Math.hypot(place.x() - home.x(), place.z() - home.z()) : Double.MAX_VALUE;
    }

    /** The health a shock takes away. It never brings a dinosaur below six tenths. */
    public static float shock(float health, float most) {
        return Math.max(0, Math.min(most * 0.1F, health - most * 0.6F));
    }

    /** From here on it is turned back. While it is still hurt that is earlier, so it does not even get to the border. */
    public double border() {
        // Fast ones need some blocks to turn around, also in a small circle.
        return hurting ? Math.max(radius * 0.7, Math.min(radius * 0.85, radius - 8)) : radius;
    }
}
