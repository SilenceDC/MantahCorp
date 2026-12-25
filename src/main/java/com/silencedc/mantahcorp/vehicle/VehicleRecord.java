package com.silencedc.mantahcorp.vehicle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/** A vehicle, and where it was last. It can be called even while its land is not loaded. */
public record VehicleRecord(UUID id, VehicleModel model, String name, FacilityPos position) {
    public static final Codec<VehicleRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(VehicleRecord::id),
            MoreCodecs.enumByName(VehicleModel.class).fieldOf("model").forGetter(VehicleRecord::model),
            Codec.STRING.fieldOf("name").forGetter(VehicleRecord::name),
            FacilityPos.CODEC.fieldOf("position").forGetter(VehicleRecord::position)
    ).apply(i, VehicleRecord::new));
}
