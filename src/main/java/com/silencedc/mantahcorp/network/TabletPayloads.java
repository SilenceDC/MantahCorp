package com.silencedc.mantahcorp.network;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.tablet.TabletClient;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tablet.TabletView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Optional;
import java.util.UUID;

/** All tablet traffic. Handlers run on the main thread of the receiving side. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID)
public final class TabletPayloads {
    /** Raise when any payload changes, so mismatched clients are refused instead of crashing. */
    private static final String PROTOCOL = "18";

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL);
        ElevatorPayloads.register(registrar);
        DomePayloads.register(registrar);
        TrackingPayloads.register(registrar);
        MedicalPayloads.register(registrar);
        CenterPayloads.register(registrar);
        VehiclePayloads.register(registrar);
        // The lambdas keep TabletClient from loading on a dedicated server.
        registrar.playToClient(OpenTablet.TYPE, OpenTablet.STREAM_CODEC, (p, context) -> TabletClient.open(p.section()));
        registrar.playToClient(CloseTablet.TYPE, CloseTablet.STREAM_CODEC, (p, context) -> TabletClient.close());
        registrar.playToClient(ShowView.TYPE, ShowView.STREAM_CODEC, (p, context) -> TabletClient.show(p.view()));
        registrar.playToServer(ViewSection.TYPE, ViewSection.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> p.section().ifPresentOrElse(
                        section -> facility.tablets().view(player, section, p.subject().orElse(null)),
                        () -> facility.tablets().close(player.getUUID())));
            }
        });
        registrar.playToServer(Perform.TYPE, Perform.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.tablets().perform(player, p.action(), p.target()));
            }
        });
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(MantahCorp.id(name));
    }

    public record OpenTablet(TabletSection section) implements CustomPacketPayload {
        public static final Type<OpenTablet> TYPE = TabletPayloads.type("open_tablet");
        static final StreamCodec<RegistryFriendlyByteBuf, OpenTablet> STREAM_CODEC = StreamCodec.of((buf, p) -> buf.writeEnum(p.section), buf -> new OpenTablet(buf.readEnum(TabletSection.class)));

        @Override
        public Type<OpenTablet> type() {
            return TYPE;
        }
    }

    public record CloseTablet() implements CustomPacketPayload {
        public static final CloseTablet INSTANCE = new CloseTablet();
        public static final Type<CloseTablet> TYPE = TabletPayloads.type("close_tablet");
        static final StreamCodec<RegistryFriendlyByteBuf, CloseTablet> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<CloseTablet> type() {
            return TYPE;
        }
    }

    public record ShowView(TabletView view) implements CustomPacketPayload {
        public static final Type<ShowView> TYPE = TabletPayloads.type("show_view");
        static final StreamCodec<RegistryFriendlyByteBuf, ShowView> STREAM_CODEC =
                TabletView.STREAM_CODEC.map(ShowView::new, ShowView::view);

        @Override
        public Type<ShowView> type() {
            return TYPE;
        }
    }

    /**
     * The page the player is looking at, or empty when the tablet was closed. With a subject it is the
     * profile of that dinosaur or area.
     */
    public record ViewSection(Optional<TabletSection> section, Optional<UUID> subject) implements CustomPacketPayload {
        public static final Type<ViewSection> TYPE = TabletPayloads.type("view_section");
        static final StreamCodec<RegistryFriendlyByteBuf, ViewSection> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeOptional(p.section, (b, s) -> b.writeEnum(s));
                    buf.writeOptional(p.subject, (b, id) -> b.writeUUID(id));
                },
                buf -> new ViewSection(buf.readOptional(b -> b.readEnum(TabletSection.class)), buf.readOptional(b -> b.readUUID())));

        public ViewSection(Optional<TabletSection> section) {
            this(section, Optional.empty());
        }

        @Override
        public Type<ViewSection> type() {
            return TYPE;
        }
    }

    public record Perform(TabletAction action, UUID target) implements CustomPacketPayload {
        public static final Type<Perform> TYPE = TabletPayloads.type("perform");
        static final StreamCodec<RegistryFriendlyByteBuf, Perform> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeEnum(p.action);
                    buf.writeUUID(p.target);
                },
                buf -> new Perform(buf.readEnum(TabletAction.class), buf.readUUID()));

        @Override
        public Type<Perform> type() {
            return TYPE;
        }
    }

    private TabletPayloads() {}
}
