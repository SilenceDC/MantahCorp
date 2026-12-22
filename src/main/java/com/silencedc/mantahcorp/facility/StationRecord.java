package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;
import com.silencedc.mantahcorp.security.UnitType;

import java.util.Optional;
import java.util.UUID;

/** A charging station and the unit that is using it or on its way to it. */
public record StationRecord(UnitType type, String dimension, int x, int y, int z, Optional<UUID> user) {
    public static final Codec<StationRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            UnitType.CODEC.fieldOf("type").forGetter(StationRecord::type),
            Codec.STRING.fieldOf("dimension").forGetter(StationRecord::dimension),
            Codec.INT.fieldOf("x").forGetter(StationRecord::x),
            Codec.INT.fieldOf("y").forGetter(StationRecord::y),
            Codec.INT.fieldOf("z").forGetter(StationRecord::z),
            MoreCodecs.UUID_STRING.optionalFieldOf("user").forGetter(StationRecord::user)
    ).apply(i, StationRecord::new));

    public boolean isAt(String dimension, int x, int y, int z) {
        return this.x == x && this.y == y && this.z == z && this.dimension.equals(dimension);
    }

    public FacilityPos center() {
        return new FacilityPos(dimension, x + 0.5, y, z + 0.5);
    }

    StationRecord usedBy(Optional<UUID> user) {
        return new StationRecord(type, dimension, x, y, z, user);
    }
}
