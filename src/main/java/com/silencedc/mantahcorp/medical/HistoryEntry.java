package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.List;
import java.util.UUID;

/** One line of a dinosaur's medical history. The event is the last part of a translation key. */
public record HistoryEntry(long gameTime, UUID dinosaurId, String name, String event, List<String> args) {
    public static final Codec<HistoryEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("time").forGetter(HistoryEntry::gameTime),
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(HistoryEntry::dinosaurId),
            Codec.STRING.fieldOf("name").forGetter(HistoryEntry::name),
            Codec.STRING.fieldOf("event").forGetter(HistoryEntry::event),
            Codec.STRING.listOf().fieldOf("args").forGetter(HistoryEntry::args)
    ).apply(i, HistoryEntry::new));
}
