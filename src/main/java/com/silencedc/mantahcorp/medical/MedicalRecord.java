package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** Everything about medical care, as it is saved. */
public record MedicalRecord(boolean automatic, List<MedicalCase> cases, List<BayRecord> bays, List<HistoryEntry> history) {
    public static final MedicalRecord EMPTY = new MedicalRecord(true, List.of(), List.of(), List.of());

    public static final Codec<MedicalRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("automatic").forGetter(MedicalRecord::automatic),
            MedicalCase.CODEC.listOf().fieldOf("cases").forGetter(MedicalRecord::cases),
            BayRecord.CODEC.listOf().fieldOf("bays").forGetter(MedicalRecord::bays),
            HistoryEntry.CODEC.listOf().fieldOf("history").forGetter(MedicalRecord::history)
    ).apply(i, MedicalRecord::new));
}
