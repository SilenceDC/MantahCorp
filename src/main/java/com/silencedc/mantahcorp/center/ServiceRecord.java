package com.silencedc.mantahcorp.center;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/** The maintenance record of one robot: what it has done, and when it was last serviced at a station. */
public record ServiceRecord(UUID unit, int missions, int charges, long lastCharge, long commissioned) {
    public static final Codec<ServiceRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("unit").forGetter(ServiceRecord::unit),
            Codec.INT.fieldOf("missions").forGetter(ServiceRecord::missions),
            Codec.INT.fieldOf("charges").forGetter(ServiceRecord::charges),
            Codec.LONG.fieldOf("last_charge").forGetter(ServiceRecord::lastCharge),
            Codec.LONG.fieldOf("commissioned").forGetter(ServiceRecord::commissioned)
    ).apply(i, ServiceRecord::new));

    public ServiceRecord sent() {
        return new ServiceRecord(unit, missions + 1, charges, lastCharge, commissioned);
    }

    public ServiceRecord charged(long now) {
        return new ServiceRecord(unit, missions, charges + 1, now, commissioned);
    }
}
