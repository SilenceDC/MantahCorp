package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** The part of the saved facility that came with version 1.1. The next flight is a game time. */
record OperationsRecord(FacilitySettings settings, long nextFlight) {
    static final OperationsRecord EMPTY = new OperationsRecord(FacilitySettings.DEFAULT, 0);

    static final Codec<OperationsRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            FacilitySettings.CODEC.optionalFieldOf("settings", FacilitySettings.DEFAULT).forGetter(OperationsRecord::settings),
            Codec.LONG.optionalFieldOf("next_flight", 0L).forGetter(OperationsRecord::nextFlight)
    ).apply(i, OperationsRecord::new));
}
