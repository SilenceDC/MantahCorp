package com.silencedc.mantahcorp.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A position in a specific dimension. Distances across dimensions are infinite. */
public record FacilityPos(String dimension, double x, double y, double z) {
    public static final Codec<FacilityPos> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dimension").forGetter(FacilityPos::dimension),
            Codec.DOUBLE.fieldOf("x").forGetter(FacilityPos::x),
            Codec.DOUBLE.fieldOf("y").forGetter(FacilityPos::y),
            Codec.DOUBLE.fieldOf("z").forGetter(FacilityPos::z)
    ).apply(i, FacilityPos::new));

    public double distanceSquared(FacilityPos other) {
        if (!dimension.equals(other.dimension)) {
            return Double.POSITIVE_INFINITY;
        }
        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }
}
