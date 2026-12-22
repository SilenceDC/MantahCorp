package com.silencedc.mantahcorp.tablet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;
import java.util.UUID;

/**
 * One line of a tablet list. The server decides what it says; the client decides how it looks. The
 * id is what an action applies to, and is absent for lines that cannot be acted on.
 */
public record TabletRow(Optional<UUID> id, Component title, Component detail, Component status, Tone tone) {
    public enum Tone { NORMAL, GOOD, WARNING, ALERT, MUTED }

    public static final StreamCodec<RegistryFriendlyByteBuf, TabletRow> STREAM_CODEC = StreamCodec.of(
            (buf, row) -> {
                buf.writeOptional(row.id, (b, id) -> b.writeUUID(id));
                ComponentSerialization.STREAM_CODEC.encode(buf, row.title);
                ComponentSerialization.STREAM_CODEC.encode(buf, row.detail);
                ComponentSerialization.STREAM_CODEC.encode(buf, row.status);
                buf.writeEnum(row.tone);
            },
            buf -> new TabletRow(
                    buf.readOptional(b -> b.readUUID()),
                    ComponentSerialization.STREAM_CODEC.decode(buf),
                    ComponentSerialization.STREAM_CODEC.decode(buf),
                    ComponentSerialization.STREAM_CODEC.decode(buf),
                    buf.readEnum(Tone.class)));
}
