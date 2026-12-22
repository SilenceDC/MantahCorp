package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What a transmitter in a dinosaur has sent.
 *
 * @param implant whether it has a transmitter of its own, besides that of a control chip
 * @param signal false after it fell silent although it should be in range
 * @param trail  where the dinosaur has been, oldest first
 */
public record TrackerRecord(UUID dinosaurId, boolean implant, boolean signal, List<FacilityPos> trail) {
    public static final int MAX_TRAIL = 120;
    /** Blocks between two points of a trail. */
    public static final double STEP = 6;

    public static final Codec<TrackerRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(TrackerRecord::dinosaurId),
            Codec.BOOL.fieldOf("implant").forGetter(TrackerRecord::implant),
            Codec.BOOL.fieldOf("signal").forGetter(TrackerRecord::signal),
            FacilityPos.CODEC.listOf().fieldOf("trail").forGetter(TrackerRecord::trail)
    ).apply(i, TrackerRecord::new));

    public static TrackerRecord fresh(UUID dinosaurId, boolean implant, FacilityPos at) {
        return new TrackerRecord(dinosaurId, implant, true, List.of(at));
    }

    public TrackerRecord withImplant(boolean implant) {
        return new TrackerRecord(dinosaurId, implant, signal, trail);
    }

    public TrackerRecord withSignal(boolean signal) {
        return new TrackerRecord(dinosaurId, implant, signal, trail);
    }

    /** The same record if the dinosaur has hardly moved since the last point. */
    public TrackerRecord movedTo(FacilityPos at) {
        if (!trail.isEmpty() && trail.getLast().distanceSquared(at) < STEP * STEP) {
            return this;
        }
        List<FacilityPos> longer = new ArrayList<>(trail.size() < MAX_TRAIL ? trail : trail.subList(trail.size() - MAX_TRAIL + 1, trail.size()));
        longer.add(at);
        return new TrackerRecord(dinosaurId, implant, signal, List.copyOf(longer));
    }
}
