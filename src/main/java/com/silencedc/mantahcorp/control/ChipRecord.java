package com.silencedc.mantahcorp.control;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Optional;
import java.util.UUID;

/**
 * A control chip inside a dinosaur. The subject is whom it follows or attacks. An inactive chip takes
 * no orders until it is switched on again.
 */
public record ChipRecord(UUID dinosaurId, boolean active, ControlOrder order, Optional<UUID> subject, Optional<FacilityPos> destination) {
    public static final Codec<ChipRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(ChipRecord::dinosaurId),
            Codec.BOOL.fieldOf("active").forGetter(ChipRecord::active),
            ControlOrder.CODEC.fieldOf("order").forGetter(ChipRecord::order),
            MoreCodecs.UUID_STRING.optionalFieldOf("subject").forGetter(ChipRecord::subject),
            FacilityPos.CODEC.optionalFieldOf("destination").forGetter(ChipRecord::destination)
    ).apply(i, ChipRecord::new));

    public static ChipRecord implanted(UUID dinosaurId) {
        return new ChipRecord(dinosaurId, true, ControlOrder.NONE, Optional.empty(), Optional.empty());
    }

    public ChipRecord with(ControlOrder order) {
        return new ChipRecord(dinosaurId, active, order, Optional.empty(), Optional.empty());
    }

    public ChipRecord with(ControlOrder order, UUID subject) {
        return new ChipRecord(dinosaurId, active, order, Optional.of(subject), Optional.empty());
    }

    public ChipRecord to(FacilityPos destination) {
        return new ChipRecord(dinosaurId, active, ControlOrder.MOVE, Optional.empty(), Optional.of(destination));
    }

    /** Switching a chip either way clears its order. */
    public ChipRecord switched(boolean active) {
        return new ChipRecord(dinosaurId, active, ControlOrder.NONE, Optional.empty(), Optional.empty());
    }

    /** True while the dinosaur acts on an order and not on its own will. */
    public boolean commanded() {
        return active && order != ControlOrder.NONE;
    }
}
