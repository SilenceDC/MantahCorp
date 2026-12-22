package com.silencedc.mantahcorp.network;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.infrastructure.FloorScreen;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;
import java.util.UUID;

/** Choosing a floor. Registered together with the tablet's payloads. */
public final class ElevatorPayloads {
    static void register(PayloadRegistrar registrar) {
        // The lambda keeps the screen from loading on a dedicated server.
        registrar.playToClient(OfferFloors.TYPE, OfferFloors.STREAM_CODEC, (p, context) -> FloorScreen.open(p));
        registrar.playToServer(ChooseFloor.TYPE, ChooseFloor.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.elevators().choose(player, p.elevator(), p.y()));
            }
        });
    }

    /** The name is empty if nobody gave the floor one. */
    public record Floor(int y, String name) {}

    /** Here is the floor the car stands at, or a number that is no floor while it moves. */
    public record OfferFloors(UUID elevator, String name, int here, List<Floor> floors) implements CustomPacketPayload {
        public static final Type<OfferFloors> TYPE = new Type<>(MantahCorp.id("offer_floors"));
        static final StreamCodec<RegistryFriendlyByteBuf, OfferFloors> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.elevator);
                    buf.writeUtf(p.name);
                    buf.writeInt(p.here);
                    buf.writeCollection(p.floors, (b, floor) -> {
                        b.writeInt(floor.y);
                        b.writeUtf(floor.name);
                    });
                },
                buf -> new OfferFloors(buf.readUUID(), buf.readUtf(), buf.readInt(), buf.readList(b -> new Floor(b.readInt(), b.readUtf()))));

        @Override
        public Type<OfferFloors> type() {
            return TYPE;
        }
    }

    public record ChooseFloor(UUID elevator, int y) implements CustomPacketPayload {
        public static final Type<ChooseFloor> TYPE = new Type<>(MantahCorp.id("choose_floor"));
        static final StreamCodec<RegistryFriendlyByteBuf, ChooseFloor> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.elevator);
                    buf.writeInt(p.y);
                },
                buf -> new ChooseFloor(buf.readUUID(), buf.readInt()));

        @Override
        public Type<ChooseFloor> type() {
            return TYPE;
        }
    }

    private ElevatorPayloads() {}
}
