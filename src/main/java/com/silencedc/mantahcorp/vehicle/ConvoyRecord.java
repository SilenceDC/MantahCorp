package com.silencedc.mantahcorp.vehicle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.List;
import java.util.UUID;

/**
 * The convoy a person put together.
 *
 * @param members cars and robots, from the one in front to the last
 */
public record ConvoyRecord(UUID owner, List<UUID> members) {
    public static final int MOST = 24;

    public static final Codec<ConvoyRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("owner").forGetter(ConvoyRecord::owner),
            MoreCodecs.UUID_STRING.listOf().fieldOf("members").forGetter(ConvoyRecord::members)
    ).apply(i, ConvoyRecord::new));
}
