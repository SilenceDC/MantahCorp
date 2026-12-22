package com.silencedc.mantahcorp.infrastructure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** Everything built into the facility, as it is saved. */
public record InfrastructureRecord(boolean lockdown, List<DoorRecord> doors, List<ElevatorRecord> elevators, List<DeviceRecord> devices) {
    public static final InfrastructureRecord EMPTY = new InfrastructureRecord(false, List.of(), List.of(), List.of());

    public static final Codec<InfrastructureRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("lockdown").forGetter(InfrastructureRecord::lockdown),
            DoorRecord.CODEC.listOf().fieldOf("doors").forGetter(InfrastructureRecord::doors),
            ElevatorRecord.CODEC.listOf().fieldOf("elevators").forGetter(InfrastructureRecord::elevators),
            DeviceRecord.CODEC.listOf().fieldOf("devices").forGetter(InfrastructureRecord::devices)
    ).apply(i, InfrastructureRecord::new));
}
