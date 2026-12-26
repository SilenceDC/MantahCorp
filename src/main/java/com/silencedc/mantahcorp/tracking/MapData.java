package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;

import java.util.List;
import java.util.UUID;

/**
 * What the server puts on the tablet's map. The ground itself is drawn from what the client has seen.
 *
 * @param floors heights at which the facility has floors, from the lowest up
 */
public record MapData(String dimension, List<Marker> markers, List<Boundary> areas, List<Integer> floors) {
    public MapData(String dimension, List<Marker> markers, List<Boundary> areas) {
        this(dimension, markers, areas, List.of());
    }

    public enum Kind {
        DINOSAUR, UNIT, VEHICLE;

        static final Codec<Kind> CODEC = MoreCodecs.enumByName(Kind.class);
    }

    /**
     * @param status the last part of a translation key
     * @param live   false if this is only where it was last seen
     */
    public record Marker(UUID id, Kind kind, String name, String detail, String status, int x, int y, int z, Tone tone, boolean live) {
        static final Codec<Marker> CODEC = RecordCodecBuilder.create(i -> i.group(
                MoreCodecs.UUID_STRING.fieldOf("id").forGetter(Marker::id),
                Kind.CODEC.fieldOf("kind").forGetter(Marker::kind),
                Codec.STRING.fieldOf("name").forGetter(Marker::name),
                Codec.STRING.fieldOf("detail").forGetter(Marker::detail),
                Codec.STRING.fieldOf("status").forGetter(Marker::status),
                Codec.INT.fieldOf("x").forGetter(Marker::x),
                Codec.INT.fieldOf("y").forGetter(Marker::y),
                Codec.INT.fieldOf("z").forGetter(Marker::z),
                Boundary.TONE.fieldOf("tone").forGetter(Marker::tone),
                Codec.BOOL.fieldOf("live").forGetter(Marker::live)
        ).apply(i, Marker::new));
    }

    public static final Codec<MapData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dimension").forGetter(MapData::dimension),
            Marker.CODEC.listOf().fieldOf("markers").forGetter(MapData::markers),
            Boundary.CODEC.listOf().fieldOf("areas").forGetter(MapData::areas),
            Codec.INT.listOf().fieldOf("floors").forGetter(MapData::floors)
    ).apply(i, MapData::new));
}
