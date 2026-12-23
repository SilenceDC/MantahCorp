package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.power.GridRecord;

import java.util.List;

/** The part of the saved facility that came with version 1.1. The next flight is a game time. */
record OperationsRecord(FacilitySettings settings, long nextFlight, List<GridRecord> grids) {
    static final OperationsRecord EMPTY = new OperationsRecord(FacilitySettings.DEFAULT, 0, List.of());

    static final Codec<OperationsRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            FacilitySettings.CODEC.optionalFieldOf("settings", FacilitySettings.DEFAULT).forGetter(OperationsRecord::settings),
            Codec.LONG.optionalFieldOf("next_flight", 0L).forGetter(OperationsRecord::nextFlight),
            GridRecord.CODEC.listOf().optionalFieldOf("grids", List.of()).forGetter(OperationsRecord::grids)
    ).apply(i, OperationsRecord::new));
}
