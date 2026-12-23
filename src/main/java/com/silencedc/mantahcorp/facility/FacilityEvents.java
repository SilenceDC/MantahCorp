package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.command.MantahCommand;
import com.silencedc.mantahcorp.dinosaur.DinosaurEvents;
import com.silencedc.mantahcorp.dinosaur.DinosaurGateway;
import com.silencedc.mantahcorp.dinosaur.JurassicRebornGateway;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.network.DomePayloads;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Optional;

/** Starts, ticks and stops the facility together with the server. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID)
public final class FacilityEvents {
    public static final DinosaurGateway GATEWAY = new JurassicRebornGateway();

    private static Facility facility;

    /** The running facility. Server thread only; throws when no world is running. */
    public static Facility facility() {
        if (facility == null) {
            throw new IllegalStateException("No facility: the server is not running");
        }
        return facility;
    }

    /** For callers that can run while the server is still starting or already stopping. */
    public static Optional<Facility> running() {
        return Optional.ofNullable(facility);
    }

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        facility = new Facility(server, GATEWAY, DinosaurEvents.LIVE);
        MantahCorp.LOGGER.info("Facility online: {} dinosaurs, {} units, {} areas, {} open incidents, {} stations, {} chips, {} doors, {} elevators, {} domes, {} trackers",
                facility.data().dinosaurs().size(), facility.data().units().size(),
                facility.data().areas().size(), facility.security().incidents().size(), facility.stations().all().size(),
                facility.mindControl().chips().size(), facility.doors().all().size(), facility.elevators().all().size(), facility.domes().all().size(),
                facility.data().trackers().size());
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        facility = null;
        DinosaurEvents.clear();
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        if (facility != null) {
            facility.tick();
        }
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            running().ifPresent(f -> DomePayloads.send(player, f.domes().shown()));
        }
    }

    /** Domes are kept free of the monsters that would come at night. */
    @SubscribeEvent
    static void onSpawn(MobSpawnEvent.PositionCheck event) {
        if (event.getSpawnType() == MobSpawnType.NATURAL && event.getEntity().getType().getCategory() == MobCategory.MONSTER) {
            Vec3 place = new Vec3(event.getX(), event.getY(), event.getZ());
            running().ifPresent(f -> {
                if (f.domes().all().stream().anyMatch(dome -> dome.isIn(event.getEntity().level()) && dome.stands()
                        && dome.shape().contains(dome.inward(place).x, Math.max(0, dome.inward(place).y), dome.inward(place).z, DomeShape.GAP)
                        && dome.inward(place).y >= -1)) {
                    event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
                }
            });
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        running().ifPresent(f -> {
            f.tablets().close(event.getEntity().getUUID());
            f.displays().forget(event.getEntity().getUUID());
            f.center().leave(event.getEntity().getUUID());
        });
    }

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        MantahCommand.register(event.getDispatcher());
    }

    private FacilityEvents() {}
}
