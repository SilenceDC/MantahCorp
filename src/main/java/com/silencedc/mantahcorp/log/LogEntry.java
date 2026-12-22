package com.silencedc.mantahcorp.log;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.List;

/** Stored as a translation key and arguments, so each player reads the log in their own language. */
public record LogEntry(long gameTime, Severity severity, String key, List<String> args) {
    public enum Severity {
        INFO, WARNING, ALERT;

        public static final Codec<Severity> CODEC = MoreCodecs.enumByName(Severity.class);
    }

    public static final Codec<LogEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("time").forGetter(LogEntry::gameTime),
            Severity.CODEC.fieldOf("severity").forGetter(LogEntry::severity),
            Codec.STRING.fieldOf("key").forGetter(LogEntry::key),
            Codec.STRING.listOf().fieldOf("args").forGetter(LogEntry::args)
    ).apply(i, LogEntry::new));
}
