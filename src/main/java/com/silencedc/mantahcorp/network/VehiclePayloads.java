package com.silencedc.mantahcorp.network;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.vehicle.ConvoyRecord;
import com.silencedc.mantahcorp.vehicle.ConvoyView;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class VehiclePayloads {
    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(ShowConvoy.TYPE, ShowConvoy.STREAM_CODEC, (p, context) -> TrackingClient.showConvoy(p.view()));
        registrar.playToServer(ArrangeConvoy.TYPE, ArrangeConvoy.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().filter(facility -> facility.accessOf(player).allows(AccessLevel.STAFF)).ifPresent(facility -> facility.convoys().arrange(player.getUUID(), p.members()));
            }
        });
        registrar.playToServer(DriveTo.TYPE, DriveTo.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.tablets().drive(player, p.vehicle(), p.x(), p.y(), p.z(), p.heading(), p.abreast()));
            }
        });
        registrar.playToServer(Horn.TYPE, Horn.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getVehicle() instanceof VehicleEntity vehicle) {
                vehicle.horn(player);
            }
        });
    }

    public record ShowConvoy(ConvoyView view) implements CustomPacketPayload {
        public static final Type<ShowConvoy> TYPE = new Type<>(MantahCorp.id("show_convoy"));
        static final StreamCodec<RegistryFriendlyByteBuf, ShowConvoy> STREAM_CODEC =
                ByteBufCodecs.fromCodec(ConvoyView.CODEC).<RegistryFriendlyByteBuf>cast().map(ShowConvoy::new, ShowConvoy::view);

        @Override
        public Type<ShowConvoy> type() {
            return TYPE;
        }
    }

    /** From the front to the back. */
    public record ArrangeConvoy(List<UUID> members) implements CustomPacketPayload {
        public static final Type<ArrangeConvoy> TYPE = new Type<>(MantahCorp.id("arrange_convoy"));
        static final StreamCodec<RegistryFriendlyByteBuf, ArrangeConvoy> STREAM_CODEC = UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(ConvoyRecord.MOST))
                .<RegistryFriendlyByteBuf>cast().map(ArrangeConvoy::new, ArrangeConvoy::members);

        @Override
        public Type<ArrangeConvoy> type() {
            return TYPE;
        }
    }

    /**
     * To a place somebody chose on the map.
     *
     * @param vehicle or nobody for the whole convoy
     * @param y       the height of a floor, or empty for the ground
     * @param heading in degrees, or less than 0 if it does not matter
     * @param abreast whether a convoy parks side by side
     */
    public record DriveTo(Optional<UUID> vehicle, int x, Optional<Integer> y, int z, int heading, boolean abreast) implements CustomPacketPayload {
        public static final Type<DriveTo> TYPE = new Type<>(MantahCorp.id("drive_to"));
        static final StreamCodec<RegistryFriendlyByteBuf, DriveTo> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeOptional(p.vehicle, (b, id) -> b.writeUUID(id));
                    buf.writeInt(p.x);
                    buf.writeOptional(p.y, FriendlyByteBuf::writeInt);
                    buf.writeInt(p.z);
                    buf.writeVarInt(p.heading + 1);
                    buf.writeBoolean(p.abreast);
                },
                buf -> new DriveTo(buf.readOptional(b -> b.readUUID()), buf.readInt(), buf.readOptional(FriendlyByteBuf::readInt), buf.readInt(), buf.readVarInt() - 1, buf.readBoolean()));

        @Override
        public Type<DriveTo> type() {
            return TYPE;
        }
    }

    public record Horn() implements CustomPacketPayload {
        public static final Horn INSTANCE = new Horn();
        public static final Type<Horn> TYPE = new Type<>(MantahCorp.id("horn"));
        static final StreamCodec<RegistryFriendlyByteBuf, Horn> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Horn> type() {
            return TYPE;
        }
    }

    private VehiclePayloads() {}
}
