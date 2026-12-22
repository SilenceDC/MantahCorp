package com.silencedc.mantahcorp.access;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

public record PersonnelRecord(UUID playerId, String name, AccessLevel level) {
    public static final Codec<PersonnelRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("player").forGetter(PersonnelRecord::playerId),
            Codec.STRING.fieldOf("name").forGetter(PersonnelRecord::name),
            AccessLevel.CODEC.fieldOf("level").forGetter(PersonnelRecord::level)
    ).apply(i, PersonnelRecord::new));
}
