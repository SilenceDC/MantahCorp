package com.silencedc.mantahcorp.network;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.CenterOrder;
import com.silencedc.mantahcorp.center.FeedPicture;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.client.center.CenterClient;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.UUID;

/** Everything between the command center and its screens. Registered together with the tablet's payloads. */
public final class CenterPayloads {
    static void register(PayloadRegistrar registrar) {
        // The lambdas keep client classes from loading on a dedicated server.
        registrar.playToClient(OpenCenter.TYPE, OpenCenter.STREAM_CODEC, (p, context) -> CenterClient.open(p.console(), p.screen(), p.width(), p.height(), p.state(), p.window()));
        registrar.playToClient(ShowOverview.TYPE, ShowOverview.STREAM_CODEC, (p, context) -> CenterClient.show(p.overview()));
        registrar.playToClient(ShowFeed.TYPE, ShowFeed.STREAM_CODEC, (p, context) -> CenterClient.feed(p.camera(), p.dots()));
        registrar.playToServer(Working.TYPE, Working.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.center().working(player, p.console(), p.state()));
            }
        });
        registrar.playToServer(Touch.TYPE, Touch.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.center().touch(player, p.screen(), p.state()));
            }
        });
        registrar.playToServer(Leave.TYPE, Leave.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.center().leave(player.getUUID()));
            }
        });
        registrar.playToServer(Order.TYPE, Order.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> facility.center().order(player, p.order()));
            }
        });
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(MantahCorp.id(name));
    }

    /** Somebody sat down at a console. Width and height of the screen are in blocks. */
    public record OpenCenter(BlockPos console, BlockPos screen, int width, int height, ScreenState state, boolean window) implements CustomPacketPayload {
        public static final Type<OpenCenter> TYPE = CenterPayloads.type("open_center");
        static final StreamCodec<RegistryFriendlyByteBuf, OpenCenter> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.console);
            buf.writeBlockPos(p.screen);
            buf.writeVarInt(p.width);
            buf.writeVarInt(p.height);
            p.state.write(buf);
            buf.writeBoolean(p.window);
        }, buf -> new OpenCenter(buf.readBlockPos(), buf.readBlockPos(), buf.readVarInt(), buf.readVarInt(), ScreenState.read(buf), buf.readBoolean()));

        @Override
        public Type<OpenCenter> type() {
            return TYPE;
        }
    }

    public record ShowOverview(Overview overview) implements CustomPacketPayload {
        public static final Type<ShowOverview> TYPE = CenterPayloads.type("show_overview");
        static final StreamCodec<RegistryFriendlyByteBuf, ShowOverview> STREAM_CODEC = Overview.STREAM_CODEC.map(ShowOverview::new, ShowOverview::overview);

        @Override
        public Type<ShowOverview> type() {
            return TYPE;
        }
    }

    /** One picture of a camera. */
    public record ShowFeed(UUID camera, byte[] dots) implements CustomPacketPayload {
        public static final Type<ShowFeed> TYPE = CenterPayloads.type("show_feed");
        static final StreamCodec<RegistryFriendlyByteBuf, ShowFeed> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.camera);
            buf.writeByteArray(p.dots);
        }, buf -> new ShowFeed(buf.readUUID(), buf.readByteArray(FeedPicture.WIDTH * FeedPicture.HEIGHT)));

        @Override
        public Type<ShowFeed> type() {
            return TYPE;
        }
    }

    /** Sent once a second, and when something changed, by whoever sits at a console. */
    public record Working(BlockPos console, ScreenState state) implements CustomPacketPayload {
        public static final Type<Working> TYPE = CenterPayloads.type("center_working");
        static final StreamCodec<RegistryFriendlyByteBuf, Working> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.console);
            p.state.write(buf);
        }, buf -> new Working(buf.readBlockPos(), ScreenState.read(buf)));

        @Override
        public Type<Working> type() {
            return TYPE;
        }
    }

    /** Somebody changed a screen without a console, by pointing at it. */
    public record Touch(BlockPos screen, ScreenState state) implements CustomPacketPayload {
        public static final Type<Touch> TYPE = CenterPayloads.type("center_touch");
        static final StreamCodec<RegistryFriendlyByteBuf, Touch> STREAM_CODEC = StreamCodec.of((buf, p) -> {
            buf.writeBlockPos(p.screen);
            p.state.write(buf);
        }, buf -> new Touch(buf.readBlockPos(), ScreenState.read(buf)));

        @Override
        public Type<Touch> type() {
            return TYPE;
        }
    }

    public record Leave() implements CustomPacketPayload {
        public static final Leave INSTANCE = new Leave();
        public static final Type<Leave> TYPE = CenterPayloads.type("center_leave");
        static final StreamCodec<RegistryFriendlyByteBuf, Leave> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Leave> type() {
            return TYPE;
        }
    }

    public record Order(CenterOrder order) implements CustomPacketPayload {
        public static final Type<Order> TYPE = CenterPayloads.type("center_order");
        static final StreamCodec<RegistryFriendlyByteBuf, Order> STREAM_CODEC = CenterOrder.STREAM_CODEC.map(Order::new, Order::order);

        @Override
        public Type<Order> type() {
            return TYPE;
        }
    }

    private CenterPayloads() {}
}
