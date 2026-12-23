package com.silencedc.mantahcorp.center;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/**
 * An incident that is over.
 *
 * @param kind    the last part of a translation key
 * @param outcome the last part of a translation key
 * @param units   how many different units took part
 * @param cleared whether somebody took it off the list of new ones
 */
public record IncidentReport(UUID dinosaurId, String name, String kind, String outcome, long openedAt, long closedAt, int units, int x, int y, int z, boolean cleared) {
    public static final Codec<IncidentReport> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(IncidentReport::dinosaurId),
            Codec.STRING.fieldOf("name").forGetter(IncidentReport::name),
            Codec.STRING.fieldOf("kind").forGetter(IncidentReport::kind),
            Codec.STRING.fieldOf("outcome").forGetter(IncidentReport::outcome),
            Codec.LONG.fieldOf("opened_at").forGetter(IncidentReport::openedAt),
            Codec.LONG.fieldOf("closed_at").forGetter(IncidentReport::closedAt),
            Codec.INT.fieldOf("units").forGetter(IncidentReport::units),
            Codec.INT.fieldOf("x").forGetter(IncidentReport::x),
            Codec.INT.fieldOf("y").forGetter(IncidentReport::y),
            Codec.INT.fieldOf("z").forGetter(IncidentReport::z),
            Codec.BOOL.fieldOf("cleared").forGetter(IncidentReport::cleared)
    ).apply(i, IncidentReport::new));

    public IncidentReport seen() {
        return new IncidentReport(dinosaurId, name, kind, outcome, openedAt, closedAt, units, x, y, z, true);
    }

    public long seconds() {
        return Math.max(0, closedAt - openedAt) / 20;
    }
}
