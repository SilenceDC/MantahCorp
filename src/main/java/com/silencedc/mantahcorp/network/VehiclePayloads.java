package com.silencedc.mantahcorp.network;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class VehiclePayloads {
    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Horn.TYPE, Horn.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player && player.getVehicle() instanceof VehicleEntity vehicle) {
                vehicle.horn(player);
            }
        });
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
