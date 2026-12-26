package com.silencedc.mantahcorp.network;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.dome.ClientDomes;
import com.silencedc.mantahcorp.client.dome.DomeScreens;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomePrice;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Domes;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Everything about domes. Registered together with the tablet's payloads. */
public final class DomePayloads {
    /** One may step back from a planned dome to look at it before it is built, but not leave. */
    private static final double PLANNING_REACH = 80;

    static void register(PayloadRegistrar registrar) {
        // The lambdas keep client classes from loading on a dedicated server.
        registrar.playToClient(ShowDomes.TYPE, ShowDomes.STREAM_CODEC, (p, context) -> ClientDomes.show(p.domes()));
        registrar.playToClient(OpenClimate.TYPE, OpenClimate.STREAM_CODEC, (p, context) -> DomeScreens.climate(p.dome()));
        registrar.playToClient(OpenPlanner.TYPE, OpenPlanner.STREAM_CODEC, (p, context) -> DomeScreens.planner(p.center(), p.name(), p.facing()));
        registrar.playToServer(BuildDome.TYPE, BuildDome.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> build(facility, player, p));
            }
        });
        registrar.playToServer(SetClimate.TYPE, SetClimate.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().filter(facility -> facility.accessOf(player).allows(AccessLevel.STAFF))
                        .ifPresent(facility -> facility.domes().setClimate(p.dome(), p.climate(), player.getGameProfile().getName()));
            }
        });
        registrar.playToServer(ChangeDome.TYPE, ChangeDome.STREAM_CODEC, (p, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                FacilityEvents.running().ifPresent(facility -> change(facility, player, p));
            }
        });
    }

    private static void build(Facility facility, ServerPlayer player, BuildDome p) {
        if (!facility.accessOf(player).allows(AccessLevel.ADMIN) || !p.center.closerToCenterThan(player.position(), PLANNING_REACH + p.radius)) {
            tell(player, "denied");
            return;
        }
        String name = p.name.length() > 32 ? p.name.substring(0, 32) : p.name;
        DomeShape shape = new DomeShape(p.radius, p.height);
        if (facility.data().settings().lab().costs() && !player.isCreative() && facility.domes().check(player.serverLevel(), p.center, name, shape, p.entrances, p.dig) == Domes.Plan.STARTED) {
            DomePrice price = DomePrice.of(shape);
            if (!facility.supplies().pay(price, player.getInventory(), player.serverLevel(), p.center)) {
                player.displayClientMessage(Component.translatable("message.mantahcorp.dome.costs", price.glass(), price.parts()), false);
                return;
            }
        }
        Domes.Plan plan = facility.domes().build(player.serverLevel(), p.center, name, shape, p.facing, p.entrances, p.dig, p.supports, p.net);
        tell(player, plan.name().toLowerCase(Locale.ROOT));
    }

    private static void change(Facility facility, ServerPlayer player, ChangeDome p) {
        AccessLevel needed = switch (p.change) {
            case SKY_ON, SKY_OFF, HOLOGRAMS_ON, HOLOGRAMS_OFF -> AccessLevel.STAFF;
            case SUPPORTS_ON, SUPPORTS_OFF, REMOVE -> AccessLevel.ADMIN;
        };
        if (!facility.accessOf(player).allows(needed)) {
            tell(player, "denied");
            return;
        }
        switch (p.change) {
            case SKY_ON -> facility.domes().setSky(p.dome, true);
            case SKY_OFF -> facility.domes().setSky(p.dome, false);
            case SUPPORTS_ON -> facility.domes().setSupports(p.dome, true);
            case SUPPORTS_OFF -> facility.domes().setSupports(p.dome, false);
            case HOLOGRAMS_ON -> facility.domes().setHolograms(p.dome, true);
            case HOLOGRAMS_OFF -> facility.domes().setHolograms(p.dome, false);
            case REMOVE -> facility.domes().remove(p.dome);
        }
    }

    public static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.dome." + key)
                .withStyle(key.equals("started") ? ChatFormatting.AQUA : ChatFormatting.RED), true);
    }

    public static void sendToAll(MinecraftServer server, Collection<DomeRecord> domes) {
        ShowDomes payload = new ShowDomes(List.copyOf(domes));
        server.getPlayerList().getPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    public static void send(ServerPlayer player, Collection<DomeRecord> domes) {
        PacketDistributor.sendToPlayer(player, new ShowDomes(List.copyOf(domes)));
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(MantahCorp.id(name));
    }

    public record ShowDomes(List<DomeRecord> domes) implements CustomPacketPayload {
        public static final Type<ShowDomes> TYPE = DomePayloads.type("show_domes");
        static final StreamCodec<RegistryFriendlyByteBuf, ShowDomes> STREAM_CODEC =
                ByteBufCodecs.fromCodec(DomeRecord.CODEC.listOf()).<RegistryFriendlyByteBuf>cast().map(ShowDomes::new, ShowDomes::domes);

        @Override
        public Type<ShowDomes> type() {
            return TYPE;
        }
    }

    public record OpenClimate(UUID dome) implements CustomPacketPayload {
        public static final Type<OpenClimate> TYPE = DomePayloads.type("open_climate");
        static final StreamCodec<RegistryFriendlyByteBuf, OpenClimate> STREAM_CODEC =
                StreamCodec.of((buf, p) -> buf.writeUUID(p.dome), buf -> new OpenClimate(buf.readUUID()));

        @Override
        public Type<OpenClimate> type() {
            return TYPE;
        }
    }

    public record OpenPlanner(BlockPos center, String name, Direction facing) implements CustomPacketPayload {
        public static final Type<OpenPlanner> TYPE = DomePayloads.type("open_dome_planner");
        static final StreamCodec<RegistryFriendlyByteBuf, OpenPlanner> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.center);
                    buf.writeUtf(p.name);
                    buf.writeEnum(p.facing);
                },
                buf -> new OpenPlanner(buf.readBlockPos(), buf.readUtf(), buf.readEnum(Direction.class)));

        @Override
        public Type<OpenPlanner> type() {
            return TYPE;
        }
    }

    public record BuildDome(BlockPos center, String name, int radius, int height, Direction facing, DomeEntrances entrances, boolean dig, boolean supports, boolean net) implements CustomPacketPayload {
        public static final Type<BuildDome> TYPE = DomePayloads.type("build_dome");
        static final StreamCodec<RegistryFriendlyByteBuf, BuildDome> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.center);
                    buf.writeUtf(p.name, 64);
                    buf.writeVarInt(p.radius);
                    buf.writeVarInt(p.height);
                    buf.writeEnum(p.facing);
                    buf.writeEnum(p.entrances);
                    buf.writeBoolean(p.dig);
                    buf.writeBoolean(p.supports);
                    buf.writeBoolean(p.net);
                },
                buf -> new BuildDome(buf.readBlockPos(), buf.readUtf(64), buf.readVarInt(), buf.readVarInt(),
                        buf.readEnum(Direction.class), buf.readEnum(DomeEntrances.class), buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<BuildDome> type() {
            return TYPE;
        }
    }

    public record SetClimate(UUID dome, Climate climate) implements CustomPacketPayload {
        public static final Type<SetClimate> TYPE = DomePayloads.type("set_climate");
        private static final StreamCodec<RegistryFriendlyByteBuf, Climate> CLIMATE = ByteBufCodecs.fromCodec(Climate.CODEC).cast();
        static final StreamCodec<RegistryFriendlyByteBuf, SetClimate> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.dome);
                    CLIMATE.encode(buf, p.climate);
                },
                buf -> new SetClimate(buf.readUUID(), CLIMATE.decode(buf)));

        @Override
        public Type<SetClimate> type() {
            return TYPE;
        }
    }

    public enum Change { SKY_ON, SKY_OFF, SUPPORTS_ON, SUPPORTS_OFF, HOLOGRAMS_ON, HOLOGRAMS_OFF, REMOVE }

    public record ChangeDome(UUID dome, Change change) implements CustomPacketPayload {
        public static final Type<ChangeDome> TYPE = DomePayloads.type("change_dome");
        static final StreamCodec<RegistryFriendlyByteBuf, ChangeDome> STREAM_CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUUID(p.dome);
                    buf.writeEnum(p.change);
                },
                buf -> new ChangeDome(buf.readUUID(), buf.readEnum(Change.class)));

        @Override
        public Type<ChangeDome> type() {
            return TYPE;
        }
    }

    /** Opens the climate controls of the dome at this place, or reports why not. False if there is no dome. */
    public static boolean offerClimate(ServerPlayer player, Vec3 place, double reach) {
        Facility facility = FacilityEvents.facility();
        Optional<DomeRecord> dome = facility.domes().near(player.level(), place, reach);
        if (dome.isEmpty()) {
            return false;
        }
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            tell(player, "denied");
        } else if (dome.get().stage() == DomeRecord.Stage.REMOVING) {
            tell(player, "removing");
        } else {
            PacketDistributor.sendToPlayer(player, new OpenClimate(dome.get().id()));
        }
        return true;
    }

    private DomePayloads() {}
}
