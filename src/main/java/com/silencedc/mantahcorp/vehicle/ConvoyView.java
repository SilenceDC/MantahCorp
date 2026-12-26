package com.silencedc.mantahcorp.vehicle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.List;
import java.util.UUID;

/**
 * What the tablet shows about a convoy.
 *
 * @param state the last part of a translation key
 */
public record ConvoyView(List<Entry> members, List<Entry> others, String state) {
    /**
     * @param kind the whole translation key of what it is
     * @param away how many blocks from the person who looks
     */
    public record Entry(UUID id, String name, String kind, boolean vehicle, int away) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                MoreCodecs.UUID_STRING.fieldOf("id").forGetter(Entry::id),
                Codec.STRING.fieldOf("name").forGetter(Entry::name),
                Codec.STRING.fieldOf("kind").forGetter(Entry::kind),
                Codec.BOOL.fieldOf("vehicle").forGetter(Entry::vehicle),
                Codec.INT.fieldOf("away").forGetter(Entry::away)
        ).apply(i, Entry::new));
    }

    public static final Codec<ConvoyView> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().fieldOf("members").forGetter(ConvoyView::members),
            Entry.CODEC.listOf().fieldOf("others").forGetter(ConvoyView::others),
            Codec.STRING.fieldOf("state").forGetter(ConvoyView::state)
    ).apply(i, ConvoyView::new));

    public boolean isUnderWay() {
        return !state.equals("ready");
    }
}
