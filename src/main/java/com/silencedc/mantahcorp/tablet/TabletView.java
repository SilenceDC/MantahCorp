package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/** Everything needed to draw one tablet page. */
public record TabletView(TabletSection section, AccessLevel access, boolean automaticResponse, boolean lockdown,
                         int dinosaurs, int units, int areas, int openIncidents, List<TabletRow> rows) {
    private static final StreamCodec<RegistryFriendlyByteBuf, List<TabletRow>> ROWS =
            TabletRow.STREAM_CODEC.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, TabletView> STREAM_CODEC = StreamCodec.of(
            (buf, view) -> {
                buf.writeEnum(view.section);
                buf.writeEnum(view.access);
                buf.writeBoolean(view.automaticResponse);
                buf.writeBoolean(view.lockdown);
                buf.writeVarInt(view.dinosaurs);
                buf.writeVarInt(view.units);
                buf.writeVarInt(view.areas);
                buf.writeVarInt(view.openIncidents);
                ROWS.encode(buf, view.rows);
            },
            buf -> new TabletView(buf.readEnum(TabletSection.class), buf.readEnum(AccessLevel.class), buf.readBoolean(), buf.readBoolean(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), ROWS.decode(buf)));
}
