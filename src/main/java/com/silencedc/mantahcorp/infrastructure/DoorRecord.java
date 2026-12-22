package com.silencedc.mantahcorp.infrastructure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Optional;
import java.util.UUID;

/** A door or gate made of connected blocks. The airlock is the other door, which is never open at the same time. */
public record DoorRecord(UUID id, String name, DoorKind kind, BlockArea area, AccessLevel access, DoorMode mode, Optional<UUID> airlock) {
    public static final Codec<DoorRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(DoorRecord::id),
            Codec.STRING.fieldOf("name").forGetter(DoorRecord::name),
            DoorKind.CODEC.fieldOf("kind").forGetter(DoorRecord::kind),
            BlockArea.CODEC.fieldOf("area").forGetter(DoorRecord::area),
            AccessLevel.CODEC.fieldOf("access").forGetter(DoorRecord::access),
            DoorMode.CODEC.fieldOf("mode").forGetter(DoorRecord::mode),
            MoreCodecs.UUID_STRING.optionalFieldOf("airlock").forGetter(DoorRecord::airlock)
    ).apply(i, DoorRecord::new));

    public DoorRecord named(String name) {
        return new DoorRecord(id, name, kind, area, access, mode, airlock);
    }

    public DoorRecord with(AccessLevel access) {
        return new DoorRecord(id, name, kind, area, access, mode, airlock);
    }

    public DoorRecord with(DoorMode mode) {
        return new DoorRecord(id, name, kind, area, access, mode, airlock);
    }

    public DoorRecord withAirlock(Optional<UUID> airlock) {
        return new DoorRecord(id, name, kind, area, access, mode, airlock);
    }

    /** Blocks across, seen from the front. */
    public int width() {
        return Math.max(area.sizeX(), area.sizeZ());
    }
}
