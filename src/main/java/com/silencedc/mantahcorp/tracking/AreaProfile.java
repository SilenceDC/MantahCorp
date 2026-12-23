package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.AreaResponse;
import com.silencedc.mantahcorp.core.MoreCodecs;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;

import java.util.List;
import java.util.UUID;

/**
 * Everything the tablet shows about one containment area.
 *
 * @param doors  those that belong to it, and others near it that could
 * @param patrols how many units walk around in it
 * @param access what the person looking at it may do
 */
public record AreaProfile(UUID id, Boundary boundary, AreaResponse response, boolean sealed, AreaPurpose purpose, List<Resident> residents, List<DoorChoice> doors,
                          int patrols, AccessLevel access) {
    public record Resident(UUID id, String name, String species, String status, Tone tone) {
        static final Codec<Resident> CODEC = RecordCodecBuilder.create(i -> i.group(
                MoreCodecs.UUID_STRING.fieldOf("id").forGetter(Resident::id),
                Codec.STRING.fieldOf("name").forGetter(Resident::name),
                Codec.STRING.fieldOf("species").forGetter(Resident::species),
                Codec.STRING.fieldOf("status").forGetter(Resident::status),
                Boundary.TONE.fieldOf("tone").forGetter(Resident::tone)
        ).apply(i, Resident::new));
    }

    public record DoorChoice(UUID id, String name, int distance, boolean linked) {
        static final Codec<DoorChoice> CODEC = RecordCodecBuilder.create(i -> i.group(
                MoreCodecs.UUID_STRING.fieldOf("id").forGetter(DoorChoice::id),
                Codec.STRING.fieldOf("name").forGetter(DoorChoice::name),
                Codec.INT.fieldOf("distance").forGetter(DoorChoice::distance),
                Codec.BOOL.fieldOf("linked").forGetter(DoorChoice::linked)
        ).apply(i, DoorChoice::new));
    }

    public static final Codec<AreaProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(AreaProfile::id),
            Boundary.CODEC.fieldOf("boundary").forGetter(AreaProfile::boundary),
            AreaResponse.CODEC.fieldOf("response").forGetter(AreaProfile::response),
            Codec.BOOL.fieldOf("sealed").forGetter(AreaProfile::sealed),
            AreaPurpose.CODEC.fieldOf("purpose").forGetter(AreaProfile::purpose),
            Resident.CODEC.listOf().fieldOf("residents").forGetter(AreaProfile::residents),
            DoorChoice.CODEC.listOf().fieldOf("doors").forGetter(AreaProfile::doors),
            Codec.INT.fieldOf("patrols").forGetter(AreaProfile::patrols),
            AccessLevel.CODEC.fieldOf("access").forGetter(AreaProfile::access)
    ).apply(i, AreaProfile::new));
}
