package com.silencedc.mantahcorp.security;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/** What the facility remembers about a unit, including while its chunk is unloaded. */
public record UnitRecord(UUID id, UnitType type, int number, String name, float battery, FacilityPos lastPosition) {
    public static final Codec<UnitRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(UnitRecord::id),
            UnitType.CODEC.fieldOf("type").forGetter(UnitRecord::type),
            Codec.INT.fieldOf("number").forGetter(UnitRecord::number),
            Codec.STRING.fieldOf("name").forGetter(UnitRecord::name),
            Codec.FLOAT.fieldOf("battery").forGetter(UnitRecord::battery),
            FacilityPos.CODEC.fieldOf("last_position").forGetter(UnitRecord::lastPosition)
    ).apply(i, UnitRecord::new));

    public UnitRecord named(String name) {
        return new UnitRecord(id, type, number, name, battery, lastPosition);
    }

    public UnitRecord observed(float battery, FacilityPos position) {
        return new UnitRecord(id, type, number, name, battery, position);
    }
}
