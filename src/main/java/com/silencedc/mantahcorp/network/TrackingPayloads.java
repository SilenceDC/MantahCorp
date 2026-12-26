package com.silencedc.mantahcorp.network;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import com.silencedc.mantahcorp.facility.Areas;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.tracking.AreaProfile;
import com.silencedc.mantahcorp.tracking.Boundary;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import com.silencedc.mantahcorp.tracking.DinosaurProfile;
import com.silencedc.mantahcorp.tracking.Hologram;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Dinosaur profiles, containment areas and the panels in domes. Registered together with the tablet's payloads. */
public final class TrackingPayloads {
    static void register(PayloadRegistrar registrar) {
        // The lambdas keep client classes from loading on a dedicated server.
        registrar.playToClient(ShowDinosaur.TYPE, ShowDinosaur.STREAM_CODEC, (p, context) -> TrackingClient.show(p.profile()));
        registrar.playToClient(ShowArea.TYPE, ShowArea.STREAM_CODEC, (p, context) -> TrackingClient.showArea(p.profile()));
        registrar.playToClient(ShowHolograms.TYPE, ShowHolograms.STREAM_CODEC, (p, context) -> TrackingClient.holograms(p.dome(), p.holograms()));
        registrar.playToClient(ShowBoundaries.TYPE, ShowBoundaries.STREAM_CODEC, (p, context) -> TrackingClient.boundaries(p.boundaries()));
        registrar.playToClient(OpenArea.TYPE, OpenArea.STREAM_CODEC, (p, context) -> TrackingClient.openArea(p.area()));
        registrar.playToClient(OpenDinosaur.TYPE, OpenDinosaur.STREAM_CODEC, (p, context) -> TrackingClient.openDinosaur(p.dinosaur()));
        registrar.playToClient(PlanArea.TYPE, PlanArea.STREAM_CODEC, (p, context) -> TrackingClient.plan(p.from(), p.to(), p.name()));
        registrar.playToClient(ShowCollar.TYPE, ShowCollar.STREAM_CODEC, (p, context) -> TrackingClient.collar(p));
        registrar.playToServer(ChangeCollar.TYPE, ChangeCollar.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.tablets().changeCollar(player, p));
            }
        });
        registrar.playToServer(CreateArea.TYPE, CreateArea.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> create(facility, player, p));
            }
        });
        registrar.playToServer(Rename.TYPE, Rename.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> rename(facility, player, p));
            }
        });
        registrar.playToServer(Transfer.TYPE, Transfer.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> transfer(facility, player, p));
            }
        });
        registrar.playToServer(Bring.TYPE, Bring.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.tablets().bring(player, p.dinosaur(), p.x(), p.y(), p.z()));
            }
        });
        registrar.playToServer(LinkDoor.TYPE, LinkDoor.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().filter(facility -> facility.accessOf(player).allows(AccessLevel.SECURITY))
                        .ifPresent(facility -> facility.areas().link(p.area(), p.door(), p.linked()));
            }
        });
    }

    private static void create(Facility facility, ServerPlayer player, CreateArea p) {
        if (!facility.accessOf(player).allows(AccessLevel.ADMIN)) {
            tell(player, "denied");
            return;
        }
        Areas.Plan plan = facility.areas().create(player.serverLevel(), p.from, p.to, p.name);
        tell(player, plan.name().toLowerCase(Locale.ROOT));
    }

    public static void rename(Facility facility, ServerPlayer player, Rename p) {
        if (p.isArea) {
            if (facility.accessOf(player).allows(AccessLevel.ADMIN) && !facility.areas().rename(p.id, p.name)) {
                tell(player, "name_taken");
            }
        } else if (facility.accessOf(player).allows(AccessLevel.STAFF)) {
            facility.rename(p.id, Areas.cleanName(p.name));
        }
    }

    public static void transfer(Facility facility, ServerPlayer player, Transfer p) {
        if (facility.accessOf(player).allows(AccessLevel.SECURITY)) {
            p.area.ifPresentOrElse(area -> facility.transfer(p.dinosaur, area), () -> facility.assign(p.dinosaur, Optional.empty()));
        }
    }

    public static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.area." + key)
                .withStyle(switch (key) {
                    case "created", "marked", "cleared" -> ChatFormatting.AQUA;
                    default -> ChatFormatting.RED;
                }), true);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(MantahCorp.id(name));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(Codec<T> codec) {
        return ByteBufCodecs.fromCodec(codec).cast();
    }

    /** Empty if the dinosaur is no longer registered. */
    public record ShowDinosaur(Optional<DinosaurProfile> profile) implements CustomPacketPayload {
        public static final Type<ShowDinosaur> TYPE = TrackingPayloads.type("show_dinosaur");
        private static final StreamCodec<RegistryFriendlyByteBuf, DinosaurProfile> PROFILE = TrackingPayloads.codec(DinosaurProfile.CODEC);
        static final StreamCodec<RegistryFriendlyByteBuf, ShowDinosaur> STREAM_CODEC =
                PROFILE.apply(ByteBufCodecs::optional).map(ShowDinosaur::new, ShowDinosaur::profile);

        @Override
        public Type<ShowDinosaur> type() {
            return TYPE;
        }
    }

    /** Empty if the area is gone. */
    public record ShowArea(Optional<AreaProfile> profile) implements CustomPacketPayload {
        public static final Type<ShowArea> TYPE = TrackingPayloads.type("show_area");
        private static final StreamCodec<RegistryFriendlyByteBuf, AreaProfile> PROFILE = TrackingPayloads.codec(AreaProfile.CODEC);
        static final StreamCodec<RegistryFriendlyByteBuf, ShowArea> STREAM_CODEC =
                PROFILE.apply(ByteBufCodecs::optional).map(ShowArea::new, ShowArea::profile);

        @Override
        public Type<ShowArea> type() {
            return TYPE;
        }
    }

    /** Sent to players in the dome. */
    public record ShowHolograms(UUID dome, List<Hologram> holograms) implements CustomPacketPayload {
        public static final Type<ShowHolograms> TYPE = TrackingPayloads.type("show_holograms");
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Hologram>> LIST = TrackingPayloads.codec(Hologram.CODEC.listOf());
        static final StreamCodec<RegistryFriendlyByteBuf, ShowHolograms> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.dome);
                    LIST.encode(buf, p.holograms);
                },
                buf -> new ShowHolograms(buf.readUUID(), LIST.decode(buf)));

        @Override
        public Type<ShowHolograms> type() {
            return TYPE;
        }
    }

    /** Sent to players who hold a boundary tool. */
    public record ShowBoundaries(List<Boundary> boundaries) implements CustomPacketPayload {
        public static final Type<ShowBoundaries> TYPE = TrackingPayloads.type("show_boundaries");
        static final StreamCodec<RegistryFriendlyByteBuf, ShowBoundaries> STREAM_CODEC =
                TrackingPayloads.codec(Boundary.CODEC.listOf()).map(ShowBoundaries::new, ShowBoundaries::boundaries);

        @Override
        public Type<ShowBoundaries> type() {
            return TYPE;
        }
    }

    public record OpenArea(UUID area) implements CustomPacketPayload {
        public static final Type<OpenArea> TYPE = TrackingPayloads.type("open_area");
        static final StreamCodec<RegistryFriendlyByteBuf, OpenArea> STREAM_CODEC =
                StreamCodec.of((buf, p) -> buf.writeUUID(p.area), buf -> new OpenArea(buf.readUUID()));

        @Override
        public Type<OpenArea> type() {
            return TYPE;
        }
    }

    public record OpenDinosaur(UUID dinosaur) implements CustomPacketPayload {
        public static final Type<OpenDinosaur> TYPE = TrackingPayloads.type("open_dinosaur");
        static final StreamCodec<RegistryFriendlyByteBuf, OpenDinosaur> STREAM_CODEC =
                StreamCodec.of((buf, p) -> buf.writeUUID(p.dinosaur), buf -> new OpenDinosaur(buf.readUUID()));

        @Override
        public Type<OpenDinosaur> type() {
            return TYPE;
        }
    }

    /** To a place somebody clicked on the map. */
    public record Bring(UUID dinosaur, int x, Optional<Integer> y, int z) implements CustomPacketPayload {
        public static final Type<Bring> TYPE = TrackingPayloads.type("bring");
        static final StreamCodec<RegistryFriendlyByteBuf, Bring> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.dinosaur);
                    buf.writeInt(p.x);
                    buf.writeOptional(p.y, FriendlyByteBuf::writeInt);
                    buf.writeInt(p.z);
                },
                buf -> new Bring(buf.readUUID(), buf.readInt(), buf.readOptional(FriendlyByteBuf::readInt), buf.readInt()));

        @Override
        public Type<Bring> type() {
            return TYPE;
        }
    }

    /** @param away how far it is from home right now */
    public record ShowCollar(CollarRecord collar, String name, int away, boolean returning) implements CustomPacketPayload {
        public static final Type<ShowCollar> TYPE = TrackingPayloads.type("show_collar");
        private static final StreamCodec<RegistryFriendlyByteBuf, CollarRecord> COLLAR = ByteBufCodecs.fromCodec(CollarRecord.CODEC).cast();
        static final StreamCodec<RegistryFriendlyByteBuf, ShowCollar> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    COLLAR.encode(buf, p.collar);
                    buf.writeUtf(p.name);
                    buf.writeVarInt(p.away);
                    buf.writeBoolean(p.returning);
                },
                buf -> new ShowCollar(COLLAR.decode(buf), buf.readUtf(), buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<ShowCollar> type() {
            return TYPE;
        }
    }

    public record ChangeCollar(UUID dinosaur, Change change, int radius, boolean on) implements CustomPacketPayload {
        public enum Change { SETTINGS, HOME_HERE, HOME_AREA, CALL }

        public static final Type<ChangeCollar> TYPE = TrackingPayloads.type("change_collar");
        static final StreamCodec<RegistryFriendlyByteBuf, ChangeCollar> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.dinosaur);
                    buf.writeEnum(p.change);
                    buf.writeVarInt(p.radius);
                    buf.writeBoolean(p.on);
                },
                buf -> new ChangeCollar(buf.readUUID(), buf.readEnum(Change.class), buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<ChangeCollar> type() {
            return TYPE;
        }
    }

    /** Two corners are marked, and the rest is decided on a screen. */
    public record PlanArea(BlockPos from, BlockPos to, String name) implements CustomPacketPayload {
        public static final Type<PlanArea> TYPE = TrackingPayloads.type("plan_area");
        static final StreamCodec<RegistryFriendlyByteBuf, PlanArea> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.from);
                    buf.writeBlockPos(p.to);
                    buf.writeUtf(p.name);
                },
                buf -> new PlanArea(buf.readBlockPos(), buf.readBlockPos(), buf.readUtf()));

        @Override
        public Type<PlanArea> type() {
            return TYPE;
        }
    }

    public record CreateArea(BlockPos from, BlockPos to, String name) implements CustomPacketPayload {
        public static final Type<CreateArea> TYPE = TrackingPayloads.type("create_area");
        static final StreamCodec<RegistryFriendlyByteBuf, CreateArea> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.from);
                    buf.writeBlockPos(p.to);
                    buf.writeUtf(p.name, 64);
                },
                buf -> new CreateArea(buf.readBlockPos(), buf.readBlockPos(), buf.readUtf(64)));

        @Override
        public Type<CreateArea> type() {
            return TYPE;
        }
    }

    public record Rename(boolean isArea, UUID id, String name) implements CustomPacketPayload {
        public static final Type<Rename> TYPE = TrackingPayloads.type("rename");
        static final StreamCodec<RegistryFriendlyByteBuf, Rename> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBoolean(p.isArea);
                    buf.writeUUID(p.id);
                    buf.writeUtf(p.name, 64);
                },
                buf -> new Rename(buf.readBoolean(), buf.readUUID(), buf.readUtf(64)));

        @Override
        public Type<Rename> type() {
            return TYPE;
        }
    }

    /** Without an area the dinosaur belongs nowhere and is not watched. */
    public record Transfer(UUID dinosaur, Optional<UUID> area) implements CustomPacketPayload {
        public static final Type<Transfer> TYPE = TrackingPayloads.type("transfer");
        static final StreamCodec<RegistryFriendlyByteBuf, Transfer> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.dinosaur);
                    buf.writeOptional(p.area, (b, id) -> b.writeUUID(id));
                },
                buf -> new Transfer(buf.readUUID(), buf.readOptional(b -> b.readUUID())));

        @Override
        public Type<Transfer> type() {
            return TYPE;
        }
    }

    public record LinkDoor(UUID area, UUID door, boolean linked) implements CustomPacketPayload {
        public static final Type<LinkDoor> TYPE = TrackingPayloads.type("link_door");
        static final StreamCodec<RegistryFriendlyByteBuf, LinkDoor> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.area);
                    buf.writeUUID(p.door);
                    buf.writeBoolean(p.linked);
                },
                buf -> new LinkDoor(buf.readUUID(), buf.readUUID(), buf.readBoolean()));

        @Override
        public Type<LinkDoor> type() {
            return TYPE;
        }
    }

    private TrackingPayloads() {}
}
