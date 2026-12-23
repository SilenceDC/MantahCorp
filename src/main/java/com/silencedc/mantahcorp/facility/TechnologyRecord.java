package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.lab.LabRecord;
import com.silencedc.mantahcorp.lab.MachineRecord;

import java.util.List;

/** The part of the saved facility that came with version 1.2: what the laboratory knows, and how the robots are. */
record TechnologyRecord(LabRecord lab, List<MachineRecord> machines) {
    static final TechnologyRecord EMPTY = new TechnologyRecord(LabRecord.EMPTY, List.of());

    static final Codec<TechnologyRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            LabRecord.CODEC.optionalFieldOf("lab", LabRecord.EMPTY).forGetter(TechnologyRecord::lab),
            MachineRecord.CODEC.listOf().optionalFieldOf("machines", List.of()).forGetter(TechnologyRecord::machines)
    ).apply(i, TechnologyRecord::new));
}
