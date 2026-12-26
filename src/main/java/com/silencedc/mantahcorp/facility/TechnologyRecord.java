package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.behavior.Mood;
import com.silencedc.mantahcorp.core.MoreCodecs;
import com.silencedc.mantahcorp.lab.LabRecord;
import com.silencedc.mantahcorp.lab.MachineRecord;
import com.silencedc.mantahcorp.sea.SeaWall;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import com.silencedc.mantahcorp.vehicle.ConvoyRecord;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;

import java.util.List;
import java.util.UUID;

/**
 * The part of the saved facility that came with version 1.2: what the laboratory knows, and how the robots are.
 *
 * @param vehicles   where the cars are
 * @param moods      how the dinosaurs feel
 * @param convoys    what each person put together
 * @param collars    which dinosaurs wear one, and how far they may go
 * @param seaWalls   energy walls between buoys
 * @param endedWalls barriers that were switched off. Drones that were not loaded then hear of it when they are back
 */
record TechnologyRecord(LabRecord lab, List<MachineRecord> machines, List<UUID> endedWalls, List<VehicleRecord> vehicles, List<Mood> moods, List<ConvoyRecord> convoys, List<CollarRecord> collars, List<SeaWall> seaWalls) {
    static final TechnologyRecord EMPTY = new TechnologyRecord(LabRecord.EMPTY, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

    static final Codec<TechnologyRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            LabRecord.CODEC.optionalFieldOf("lab", LabRecord.EMPTY).forGetter(TechnologyRecord::lab),
            MachineRecord.CODEC.listOf().optionalFieldOf("machines", List.of()).forGetter(TechnologyRecord::machines),
            MoreCodecs.UUID_STRING.listOf().optionalFieldOf("ended_walls", List.of()).forGetter(TechnologyRecord::endedWalls),
            // Added in 1.3.0.
            VehicleRecord.CODEC.listOf().optionalFieldOf("vehicles", List.of()).forGetter(TechnologyRecord::vehicles),
            // Added in 1.4.0.
            Mood.CODEC.listOf().optionalFieldOf("moods", List.of()).forGetter(TechnologyRecord::moods),
            // Added in 1.5.0.
            ConvoyRecord.CODEC.listOf().optionalFieldOf("convoys", List.of()).forGetter(TechnologyRecord::convoys),
            // Added in 1.6.0.
            CollarRecord.CODEC.listOf().optionalFieldOf("collars", List.of()).forGetter(TechnologyRecord::collars),
            // Added in 1.7.0.
            SeaWall.CODEC.listOf().optionalFieldOf("sea_walls", List.of()).forGetter(TechnologyRecord::seaWalls)
    ).apply(i, TechnologyRecord::new));
}
