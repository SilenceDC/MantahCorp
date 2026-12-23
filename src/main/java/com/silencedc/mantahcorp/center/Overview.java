package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;
import com.silencedc.mantahcorp.tracking.Boundary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything the command center shows of one dimension. The server makes it, at most once a second and only
 * while somebody looks. Status texts are the last part of a {@code tablet.mantahcorp.status.*} key.
 */
public record Overview(String dimension, AccessLevel access, boolean automatic, boolean lockdown, long time, Totals totals,
                       List<Unit> units, List<Dinosaur> dinosaurs, List<Area> areas, List<Gate> gates, List<Equipment> equipment,
                       List<Case> incidents, List<IncidentReport> reports, List<Camera> cameras, List<Note> notes) {
    /** Of the whole facility, in every dimension. */
    public record Totals(int dinosaurs, int species, int units, int ready, int domes, int cameras, int online, int patients) {
        static final StreamCodec<RegistryFriendlyByteBuf, Totals> CODEC = StreamCodec.of((buf, t) -> {
            for (int value : new int[]{t.dinosaurs, t.species, t.units, t.ready, t.domes, t.cameras, t.online, t.patients}) {
                buf.writeVarInt(value);
            }
        }, buf -> new Totals(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
    }

    /** @param mission the dinosaur it works on */
    public record Unit(UUID id, String name, UnitType type, int battery, String status, Tone tone, Optional<UUID> mission,
                       BlockPos pos, boolean live, List<BlockPos> route, int missions, int charges) {
        static final StreamCodec<RegistryFriendlyByteBuf, Unit> CODEC = StreamCodec.of((buf, u) -> {
            buf.writeUUID(u.id);
            buf.writeUtf(u.name);
            buf.writeEnum(u.type);
            buf.writeVarInt(u.battery);
            buf.writeUtf(u.status);
            buf.writeEnum(u.tone);
            buf.writeOptional(u.mission, (b, id) -> b.writeUUID(id));
            buf.writeBlockPos(u.pos);
            buf.writeBoolean(u.live);
            buf.writeCollection(u.route, (b, pos) -> b.writeBlockPos(pos));
            buf.writeVarInt(u.missions);
            buf.writeVarInt(u.charges);
        }, buf -> new Unit(buf.readUUID(), buf.readUtf(), buf.readEnum(UnitType.class), buf.readVarInt(), buf.readUtf(), buf.readEnum(Tone.class),
                buf.readOptional(b -> b.readUUID()), buf.readBlockPos(), buf.readBoolean(),
                buf.readList(b -> b.readBlockPos()), buf.readVarInt(), buf.readVarInt()));
    }

    /** @param tracked without a transmitter its place is not on the map */
    public record Dinosaur(UUID id, String name, String tag, String species, int health, String status, Tone tone, Optional<UUID> area, BlockPos pos, boolean live,
                           boolean tracked) {
        static final StreamCodec<RegistryFriendlyByteBuf, Dinosaur> CODEC = StreamCodec.of((buf, d) -> {
            buf.writeUUID(d.id);
            buf.writeUtf(d.name);
            buf.writeUtf(d.tag);
            buf.writeUtf(d.species);
            buf.writeVarInt(d.health);
            buf.writeUtf(d.status);
            buf.writeEnum(d.tone);
            buf.writeOptional(d.area, (b, id) -> b.writeUUID(id));
            buf.writeBlockPos(d.pos);
            buf.writeBoolean(d.live);
            buf.writeBoolean(d.tracked);
        }, buf -> new Dinosaur(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readUtf(), buf.readEnum(Tone.class),
                buf.readOptional(b -> b.readUUID()), buf.readBlockPos(), buf.readBoolean(), buf.readBoolean()));
    }

    /**
     * A containment area, and the dome it belongs to if there is one.
     *
     * @param dome    the dome's own id
     * @param climate its weather and temperature, or empty for ordinary areas
     */
    public record Area(UUID id, Boundary boundary, boolean sealed, int residents, int loose, Optional<UUID> dome, Component climate, Component state) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Boundary> BOUNDARY = ByteBufCodecs.fromCodec(Boundary.CODEC).cast();
        static final StreamCodec<RegistryFriendlyByteBuf, Area> CODEC = StreamCodec.of((buf, a) -> {
            buf.writeUUID(a.id);
            BOUNDARY.encode(buf, a.boundary);
            buf.writeBoolean(a.sealed);
            buf.writeVarInt(a.residents);
            buf.writeVarInt(a.loose);
            buf.writeOptional(a.dome, (b, id) -> b.writeUUID(id));
            ComponentSerialization.STREAM_CODEC.encode(buf, a.climate);
            ComponentSerialization.STREAM_CODEC.encode(buf, a.state);
        }, buf -> new Area(buf.readUUID(), BOUNDARY.decode(buf), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readOptional(b -> b.readUUID()),
                ComponentSerialization.STREAM_CODEC.decode(buf), ComponentSerialization.STREAM_CODEC.decode(buf)));
    }

    public record Gate(UUID id, String name, boolean large, boolean open, boolean locked, BlockPos pos) {
        static final StreamCodec<RegistryFriendlyByteBuf, Gate> CODEC = StreamCodec.of((buf, g) -> {
            buf.writeUUID(g.id);
            buf.writeUtf(g.name);
            buf.writeBoolean(g.large);
            buf.writeBoolean(g.open);
            buf.writeBoolean(g.locked);
            buf.writeBlockPos(g.pos);
        }, buf -> new Gate(buf.readUUID(), buf.readUtf(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBlockPos()));
    }

    /** @param kind station, bay or elevator */
    public record Equipment(String kind, String name, BlockPos pos, boolean busy) {
        static final StreamCodec<RegistryFriendlyByteBuf, Equipment> CODEC = StreamCodec.of((buf, e) -> {
            buf.writeUtf(e.kind);
            buf.writeUtf(e.name);
            buf.writeBlockPos(e.pos);
            buf.writeBoolean(e.busy);
        }, buf -> new Equipment(buf.readUtf(), buf.readUtf(), buf.readBlockPos(), buf.readBoolean()));
    }

    /** An incident that is still open. */
    public record Case(UUID dinosaur, String name, String kind, String state, Tone tone, boolean alarming, long openedAt, int needed, List<UUID> crew,
                       Optional<UUID> area, BlockPos pos) {
        static final StreamCodec<RegistryFriendlyByteBuf, Case> CODEC = StreamCodec.of((buf, c) -> {
            buf.writeUUID(c.dinosaur);
            buf.writeUtf(c.name);
            buf.writeUtf(c.kind);
            buf.writeUtf(c.state);
            buf.writeEnum(c.tone);
            buf.writeBoolean(c.alarming);
            buf.writeLong(c.openedAt);
            buf.writeVarInt(c.needed);
            buf.writeCollection(c.crew, (b, id) -> b.writeUUID(id));
            buf.writeOptional(c.area, (b, id) -> b.writeUUID(id));
            buf.writeBlockPos(c.pos);
        }, buf -> new Case(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readEnum(Tone.class), buf.readBoolean(), buf.readLong(), buf.readVarInt(),
                buf.readList(b -> b.readUUID()), buf.readOptional(b -> b.readUUID()), buf.readBlockPos()));
    }

    public record Camera(CameraRecord record, boolean online, List<Contact> contacts) {
        private static final StreamCodec<RegistryFriendlyByteBuf, CameraRecord> RECORD = ByteBufCodecs.fromCodec(CameraRecord.CODEC).cast();
        static final StreamCodec<RegistryFriendlyByteBuf, Camera> CODEC = StreamCodec.of((buf, c) -> {
            RECORD.encode(buf, c.record);
            buf.writeBoolean(c.online);
            buf.writeCollection(c.contacts, (b, contact) -> {
                b.writeUUID(contact.id());
                b.writeEnum(contact.kind());
                b.writeUtf(contact.name());
                b.writeDouble(contact.x());
                b.writeDouble(contact.y());
                b.writeDouble(contact.z());
                b.writeBoolean(contact.alarming());
            });
        }, buf -> new Camera(RECORD.decode(buf), buf.readBoolean(), buf.readList(b -> new Contact(b.readUUID(), b.readEnum(Contact.Kind.class), b.readUtf(),
                b.readDouble(), b.readDouble(), b.readDouble(), b.readBoolean()))));
    }

    /** A line of the log that somebody should know about. */
    public record Note(long time, Tone tone, Component text) {
        static final StreamCodec<RegistryFriendlyByteBuf, Note> CODEC = StreamCodec.of((buf, n) -> {
            buf.writeLong(n.time);
            buf.writeEnum(n.tone);
            ComponentSerialization.STREAM_CODEC.encode(buf, n.text);
        }, buf -> new Note(buf.readLong(), buf.readEnum(Tone.class), ComponentSerialization.STREAM_CODEC.decode(buf)));
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, IncidentReport> REPORT = ByteBufCodecs.fromCodec(IncidentReport.CODEC).cast();

    private static <T> void write(RegistryFriendlyByteBuf buf, StreamCodec<RegistryFriendlyByteBuf, T> codec, List<T> list) {
        codec.apply(ByteBufCodecs.list()).encode(buf, list);
    }

    private static <T> List<T> read(RegistryFriendlyByteBuf buf, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        return codec.apply(ByteBufCodecs.<RegistryFriendlyByteBuf, T>list()).decode(buf);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, Overview> STREAM_CODEC = StreamCodec.of((buf, o) -> {
        buf.writeUtf(o.dimension);
        buf.writeEnum(o.access);
        buf.writeBoolean(o.automatic);
        buf.writeBoolean(o.lockdown);
        buf.writeLong(o.time);
        Totals.CODEC.encode(buf, o.totals);
        write(buf, Unit.CODEC, o.units);
        write(buf, Dinosaur.CODEC, o.dinosaurs);
        write(buf, Area.CODEC, o.areas);
        write(buf, Gate.CODEC, o.gates);
        write(buf, Equipment.CODEC, o.equipment);
        write(buf, Case.CODEC, o.incidents);
        write(buf, REPORT, o.reports);
        write(buf, Camera.CODEC, o.cameras);
        write(buf, Note.CODEC, o.notes);
    }, buf -> new Overview(buf.readUtf(), buf.readEnum(AccessLevel.class), buf.readBoolean(), buf.readBoolean(), buf.readLong(), Totals.CODEC.decode(buf),
            read(buf, Unit.CODEC), read(buf, Dinosaur.CODEC), read(buf, Area.CODEC), read(buf, Gate.CODEC), read(buf, Equipment.CODEC), read(buf, Case.CODEC),
            read(buf, REPORT), read(buf, Camera.CODEC), read(buf, Note.CODEC)));

    public Overview seenBy(AccessLevel access) {
        return new Overview(dimension, access, automatic, lockdown, time, totals, units, dinosaurs, areas, gates, equipment, incidents, reports, cameras, notes);
    }
}
