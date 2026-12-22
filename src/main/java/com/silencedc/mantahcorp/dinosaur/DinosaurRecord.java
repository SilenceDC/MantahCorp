package com.silencedc.mantahcorp.dinosaur;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Optional;
import java.util.UUID;

/**
 * A dinosaur registered with the facility. Keeps the last known facts while it is unloaded.
 *
 * @param away whether it was brought out of its area on purpose, which is no escape until it has been back
 */
public record DinosaurRecord(UUID id, int number, String name, String speciesId, String speciesName,
                             Optional<UUID> areaId, FacilityPos lastPosition, long lastSeen,
                             float health, float maxHealth, int growthPercent, boolean asleep, boolean alive,
                             boolean away) {
    public static final Codec<DinosaurRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(DinosaurRecord::id),
            Codec.INT.fieldOf("number").forGetter(DinosaurRecord::number),
            Codec.STRING.fieldOf("name").forGetter(DinosaurRecord::name),
            Codec.STRING.fieldOf("species").forGetter(DinosaurRecord::speciesId),
            Codec.STRING.fieldOf("species_name").forGetter(DinosaurRecord::speciesName),
            MoreCodecs.UUID_STRING.optionalFieldOf("area").forGetter(DinosaurRecord::areaId),
            FacilityPos.CODEC.fieldOf("last_position").forGetter(DinosaurRecord::lastPosition),
            Codec.LONG.fieldOf("last_seen").forGetter(DinosaurRecord::lastSeen),
            Codec.FLOAT.fieldOf("health").forGetter(DinosaurRecord::health),
            Codec.FLOAT.fieldOf("max_health").forGetter(DinosaurRecord::maxHealth),
            Codec.INT.fieldOf("growth").forGetter(DinosaurRecord::growthPercent),
            Codec.BOOL.fieldOf("asleep").forGetter(DinosaurRecord::asleep),
            Codec.BOOL.fieldOf("alive").forGetter(DinosaurRecord::alive),
            // Added in 0.10.1.
            Codec.BOOL.optionalFieldOf("away", false).forGetter(DinosaurRecord::away)
    ).apply(i, DinosaurRecord::new));

    public static DinosaurRecord register(UUID id, int number, String name, DinosaurReading r, long now) {
        return new DinosaurRecord(id, number, name, r.speciesId(), r.speciesName(), Optional.empty(), r.position(),
                now, r.health(), r.maxHealth(), r.growthPercent(), r.asleep(), !r.carcass(), false);
    }

    public DinosaurRecord observed(DinosaurReading r, long now) {
        return new DinosaurRecord(id, number, name, r.speciesId(), r.speciesName(), areaId, r.position(),
                now, r.health(), r.maxHealth(), r.growthPercent(), r.asleep(), !r.carcass(), away);
    }

    public DinosaurRecord withArea(Optional<UUID> areaId) {
        return new DinosaurRecord(id, number, name, speciesId, speciesName, areaId, lastPosition,
                lastSeen, health, maxHealth, growthPercent, asleep, alive, false);
    }

    public DinosaurRecord withName(String name) {
        return new DinosaurRecord(id, number, name, speciesId, speciesName, areaId, lastPosition,
                lastSeen, health, maxHealth, growthPercent, asleep, alive, away);
    }

    public DinosaurRecord withAway(boolean away) {
        return new DinosaurRecord(id, number, name, speciesId, speciesName, areaId, lastPosition,
                lastSeen, health, maxHealth, growthPercent, asleep, alive, away);
    }

    public DinosaurRecord deceased() {
        return new DinosaurRecord(id, number, name, speciesId, speciesName, areaId, lastPosition,
                lastSeen, 0, maxHealth, growthPercent, false, false, false);
    }

    public String tag() {
        return "D-%03d".formatted(number);
    }
}
