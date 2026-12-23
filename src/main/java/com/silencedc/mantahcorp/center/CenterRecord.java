package com.silencedc.mantahcorp.center;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** The part of the saved facility that came with the command center. */
public record CenterRecord(List<CameraRecord> cameras, List<IncidentReport> reports, List<SpeciesRecord> species, List<ServiceRecord> service) {
    public static final CenterRecord EMPTY = new CenterRecord(List.of(), List.of(), List.of(), List.of());

    public static final Codec<CenterRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            CameraRecord.CODEC.listOf().optionalFieldOf("cameras", List.of()).forGetter(CenterRecord::cameras),
            IncidentReport.CODEC.listOf().optionalFieldOf("reports", List.of()).forGetter(CenterRecord::reports),
            SpeciesRecord.CODEC.listOf().optionalFieldOf("species", List.of()).forGetter(CenterRecord::species),
            ServiceRecord.CODEC.listOf().optionalFieldOf("service", List.of()).forGetter(CenterRecord::service)
    ).apply(i, CenterRecord::new));
}
