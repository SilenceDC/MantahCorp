package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything the tablet shows about one dinosaur.
 *
 * @param status the last part of a translation key, the same as on the Dinosaurs page
 * @param chip   what its control chip does, as the last part of a translation key, or "none"
 * @param areas  where it could be moved
 * @param access what the person looking at it may do
 */
public record DinosaurProfile(UUID id, String name, String tag, String species, String speciesName, Body body, String status,
                              boolean tracked, String chip, Optional<UUID> area, FacilityPos position, long lastSeen,
                              List<FacilityPos> trail, List<AreaChoice> areas, AccessLevel access) {
    /** {@code stage} is empty while it is not loaded. */
    public record Body(float health, float maxHealth, int growth, boolean asleep, boolean alive, String stage) {
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("health").forGetter(Body::health),
                Codec.FLOAT.fieldOf("max_health").forGetter(Body::maxHealth),
                Codec.INT.fieldOf("growth").forGetter(Body::growth),
                Codec.BOOL.fieldOf("asleep").forGetter(Body::asleep),
                Codec.BOOL.fieldOf("alive").forGetter(Body::alive),
                Codec.STRING.fieldOf("stage").forGetter(Body::stage)
        ).apply(i, Body::new));
    }

    public record AreaChoice(UUID id, String name, int population) {
        static final Codec<AreaChoice> CODEC = RecordCodecBuilder.create(i -> i.group(
                MoreCodecs.UUID_STRING.fieldOf("id").forGetter(AreaChoice::id),
                Codec.STRING.fieldOf("name").forGetter(AreaChoice::name),
                Codec.INT.fieldOf("population").forGetter(AreaChoice::population)
        ).apply(i, AreaChoice::new));
    }

    public static final Codec<DinosaurProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(DinosaurProfile::id),
            Codec.STRING.fieldOf("name").forGetter(DinosaurProfile::name),
            Codec.STRING.fieldOf("tag").forGetter(DinosaurProfile::tag),
            Codec.STRING.fieldOf("species").forGetter(DinosaurProfile::species),
            Codec.STRING.fieldOf("species_name").forGetter(DinosaurProfile::speciesName),
            Body.CODEC.fieldOf("body").forGetter(DinosaurProfile::body),
            Codec.STRING.fieldOf("status").forGetter(DinosaurProfile::status),
            Codec.BOOL.fieldOf("tracked").forGetter(DinosaurProfile::tracked),
            Codec.STRING.fieldOf("chip").forGetter(DinosaurProfile::chip),
            MoreCodecs.UUID_STRING.optionalFieldOf("area").forGetter(DinosaurProfile::area),
            FacilityPos.CODEC.fieldOf("position").forGetter(DinosaurProfile::position),
            Codec.LONG.fieldOf("last_seen").forGetter(DinosaurProfile::lastSeen),
            FacilityPos.CODEC.listOf().fieldOf("trail").forGetter(DinosaurProfile::trail),
            AreaChoice.CODEC.listOf().fieldOf("areas").forGetter(DinosaurProfile::areas),
            AccessLevel.CODEC.fieldOf("access").forGetter(DinosaurProfile::access)
    ).apply(i, DinosaurProfile::new));

    public Optional<String> areaName() {
        return area.flatMap(id -> areas.stream().filter(choice -> choice.id().equals(id)).findFirst()).map(AreaChoice::name);
    }
}
