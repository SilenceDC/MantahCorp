package com.silencedc.mantahcorp.network;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.medical.MedicalClient;
import com.silencedc.mantahcorp.medical.ScanReport;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registered together with the tablet's payloads. Orders for medical care go through the tablet's buttons. */
public final class MedicalPayloads {
    static void register(PayloadRegistrar registrar) {
        // The lambda keeps client classes from loading on a dedicated server.
        registrar.playToClient(ShowScan.TYPE, ShowScan.STREAM_CODEC, (p, context) -> MedicalClient.showScan(p.report()));
    }

    /** The result of a scan. */
    public record ShowScan(ScanReport report) implements CustomPacketPayload {
        public static final Type<ShowScan> TYPE = new Type<>(MantahCorp.id("show_scan"));
        private static final StreamCodec<RegistryFriendlyByteBuf, ScanReport> REPORT = ByteBufCodecs.fromCodec(ScanReport.CODEC).cast();
        static final StreamCodec<RegistryFriendlyByteBuf, ShowScan> STREAM_CODEC = REPORT.map(ShowScan::new, ShowScan::report);

        @Override
        public Type<ShowScan> type() {
            return TYPE;
        }
    }

    private MedicalPayloads() {}
}
