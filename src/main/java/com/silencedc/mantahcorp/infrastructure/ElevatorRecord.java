package com.silencedc.mantahcorp.infrastructure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Optional;
import java.util.UUID;

/**
 * An elevator car. The area is where its blocks are, or were when it last left. While it moves, the
 * blocks live in the entity named by {@code moving}.
 */
public record ElevatorRecord(UUID id, String name, BlockArea car, AccessLevel access, Optional<UUID> moving) {
    public static final Codec<ElevatorRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(ElevatorRecord::id),
            Codec.STRING.fieldOf("name").forGetter(ElevatorRecord::name),
            BlockArea.CODEC.fieldOf("car").forGetter(ElevatorRecord::car),
            AccessLevel.CODEC.fieldOf("access").forGetter(ElevatorRecord::access),
            MoreCodecs.UUID_STRING.optionalFieldOf("moving").forGetter(ElevatorRecord::moving)
    ).apply(i, ElevatorRecord::new));

    public ElevatorRecord named(String name) {
        return new ElevatorRecord(id, name, car, access, moving);
    }

    public ElevatorRecord with(AccessLevel access) {
        return new ElevatorRecord(id, name, car, access, moving);
    }

    public ElevatorRecord movingAs(UUID entity) {
        return new ElevatorRecord(id, name, car, access, Optional.of(entity));
    }

    public ElevatorRecord dockedAt(int y) {
        return new ElevatorRecord(id, name, car.atHeight(y), access, Optional.empty());
    }

    /** The height of its floor. The same as that of the marker of the floor it stands at. */
    public int y() {
        return car.min().getY();
    }

    /** Large enough for dinosaurs, and slower for it. */
    public boolean industrial() {
        return car.sizeX() * car.sizeZ() > 16;
    }
}
