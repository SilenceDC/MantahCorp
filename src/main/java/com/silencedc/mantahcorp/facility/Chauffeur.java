package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Elevators.Ride;
import com.silencedc.mantahcorp.route.Route;
import com.silencedc.mantahcorp.route.RouteSearch.State;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Drives vehicles where people want to go, and knows where all of them are. Inside the facility it uses the
 * {@link WayFinder}, with gates and elevators. Out in the wild nobody knows the whole way beforehand, so it goes from
 * one stretch to the next, always toward the goal, and says so if it gets no further.
 */
public final class Chauffeur {
    public enum Answer { GOING, COMING, GONE, IN_USE, OTHER_WORLD, TOO_FAR }

    /** As far as it drives at all. */
    public static final int FARTHEST = 3000;
    /** So far the whole way is planned at once. */
    private static final int PLANNED = 256;
    private static final int[] STRETCHES = {56, 40, 24};
    private static final int[] ASIDE = {0, 25, -25, 50, -50, 80, -80};
    /** Places looked at for one stretch. */
    private static final int STRETCH_LIMIT = 60_000;
    /** Stretches in a row that did not bring it closer. */
    private static final int VAIN_STRETCHES = 5;
    private static final int CLOSE_ENOUGH = 4;
    private static final int LOOK_AHEAD = 14;
    private static final double SAME_FLOOR = 2.5;
    private static final double LOST = 7;
    /** In front of an elevator it lines up this many steps away. */
    private static final int LINE_UP = 4;
    private static final double SLOW = 0.16;
    private static final double INDOORS = 0.34;
    private static final int STILL_FOR = 80;
    private static final int MOST_RETRIES = 6;
    private static final int RIDE_AT_MOST = 2400;
    private static final long FETCHED_FOR = 60_000;
    private static final double MOVED = 2;

    private static final class Trip {
        final UUID vehicle;
        final String dimension;
        final double x;
        final double z;
        /** Unknown for a place on the map that is not loaded yet. */
        @Nullable
        final Double y;
        @Nullable
        final UUID caller;
        final long startedAt = Util.getMillis();
        WayFinder.Search search;
        /** Where this stretch ends, and whether that is the goal. */
        boolean last;
        boolean inStretches;
        int tried;
        double closest = Double.MAX_VALUE;
        int vain;
        Route route;
        int at;
        Ride ride;
        boolean arrived;
        long rideSince;
        Vec3 before;
        long stillSince;
        int retries;

        Trip(UUID vehicle, String dimension, double x, @Nullable Double y, double z, @Nullable UUID caller) {
            this.vehicle = vehicle;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.caller = caller;
        }
    }

    private final Facility facility;
    private final Map<UUID, Trip> trips = new HashMap<>();

    Chauffeur(Facility facility) {
        this.facility = facility;
    }

    // --- Where they are ---

    /** Every loaded vehicle reports now and then. */
    public void seen(VehicleEntity vehicle) {
        FacilityPos now = new FacilityPos(vehicle.level().dimension().location().toString(), vehicle.getX(), vehicle.getY(), vehicle.getZ());
        VehicleRecord known = facility.data().vehicle(vehicle.getUUID());
        String name = vehicle.hasCustomName() ? vehicle.getCustomName().getString() : known != null ? known.name() : freeName(vehicle.model());
        if (known == null || !known.name().equals(name) || known.position().distanceSquared(now) > MOVED * MOVED) {
            facility.data().put(new VehicleRecord(vehicle.getUUID(), vehicle.model(), name, now));
        }
    }

    private String freeName(VehicleModel model) {
        for (int number = 1; ; number++) {
            String name = model.label() + " " + number;
            if (facility.data().vehicles().stream().noneMatch(vehicle -> vehicle.name().equals(name))) {
                return name;
            }
        }
    }

    public void forget(UUID vehicle) {
        trips.remove(vehicle);
        facility.data().removeVehicle(vehicle);
    }

    public Optional<VehicleEntity> live(VehicleRecord record) {
        ServerLevel level = facility.levelOf(record.position().dimension());
        return level != null && level.getEntity(record.id()) instanceof VehicleEntity vehicle && !vehicle.isRemoved() ? Optional.of(vehicle) : Optional.empty();
    }

    public boolean isUnderWay(UUID vehicle) {
        return trips.containsKey(vehicle);
    }

    /** All that are driving by themselves right now. Doors open for them like for robots. */
    List<VehicleEntity> underWay() {
        return trips.keySet().stream().map(id -> facility.data().vehicle(id)).filter(record -> record != null)
                .flatMap(record -> live(record).stream()).toList();
    }

    // --- Orders ---

    /** Drives somewhere, with whoever sits in it. */
    public Answer drive(ServerPlayer player, UUID id, double x, @Nullable Double y, double z) {
        return start(player, id, x, y, z, false);
    }

    /** Has an empty one come to a person. */
    public Answer call(ServerPlayer player, UUID id) {
        return start(player, id, player.getX(), player.getY(), player.getZ(), true);
    }

    private Answer start(ServerPlayer player, UUID id, double x, @Nullable Double y, double z, boolean call) {
        VehicleRecord record = facility.data().vehicle(id);
        if (record == null) {
            return Answer.GONE;
        }
        String dimension = player.level().dimension().location().toString();
        if (!record.position().dimension().equals(dimension)) {
            return Answer.OTHER_WORLD;
        }
        VehicleEntity vehicle = live(record).orElse(null);
        if (vehicle != null && vehicle.isVehicle() && (call || !vehicle.hasPassenger(player))) {
            return Answer.IN_USE;
        }
        if (Math.hypot(x - record.position().x(), z - record.position().z()) > FARTHEST) {
            return Answer.TOO_FAR;
        }
        trips.put(id, new Trip(id, dimension, x, y, z, player.getUUID()));
        if (vehicle != null) {
            vehicle.setGoal(BlockPos.containing(x, y == null ? vehicle.getY() : y, z));
        }
        facility.data().changed(Topic.VEHICLES);
        return call ? Answer.COMING : Answer.GOING;
    }

    public boolean stop(UUID id) {
        Trip trip = trips.get(id);
        if (trip == null) {
            return false;
        }
        finish(trip, null);
        return true;
    }

    /** The driver put the foot down. */
    public void takeOver(VehicleEntity vehicle) {
        Trip trip = trips.get(vehicle.getUUID());
        if (trip != null) {
            finish(trip, "yours");
        } else {
            vehicle.setGoal(null);
        }
    }

    private void finish(Trip trip, @Nullable String message) {
        trips.remove(trip.vehicle);
        facility.data().changed(Topic.VEHICLES);
        VehicleRecord record = facility.data().vehicle(trip.vehicle);
        VehicleEntity vehicle = record == null ? null : live(record).orElse(null);
        if (vehicle != null) {
            vehicle.setGoal(null);
        }
        if (message == null || record == null) {
            return;
        }
        Component text = Component.translatable("message.mantahcorp.vehicle." + message, record.name());
        ServerPlayer caller = trip.caller == null ? null : facility.server().getPlayerList().getPlayer(trip.caller);
        if (caller != null) {
            caller.sendSystemMessage(text);
        }
    }

    // --- Driving ---

    void tick(long now) {
        for (Trip trip : List.copyOf(trips.values())) {
            VehicleRecord record = facility.data().vehicle(trip.vehicle);
            ServerLevel level = facility.levelOf(trip.dimension);
            if (record == null || level == null) {
                finish(trip, "gone");
                continue;
            }
            Entity entity = level.getEntity(trip.vehicle);
            if (entity instanceof VehicleEntity vehicle && level.isPositionEntityTicking(vehicle.blockPosition())) {
                if (vehicle.goal().isEmpty()) {
                    vehicle.setGoal(BlockPos.containing(trip.x, trip.y == null ? vehicle.getY() : trip.y, trip.z));
                }
                if (now % 40 == 0 || vehicle.tickCount < 5) {
                    facility.wayFinder().accompany(vehicle);
                }
                drive(trip, level, vehicle, now);
            } else {
                if (now % 20 == 0) {
                    facility.wayFinder().wake(level, BlockPos.containing(record.position().x(), record.position().y(), record.position().z()));
                }
                if (Util.getMillis() - trip.startedAt > FETCHED_FOR && trip.before == null) {
                    finish(trip, "gone");
                }
            }
        }
    }

    private void drive(Trip trip, ServerLevel level, VehicleEntity vehicle, long now) {
        if (facility.elevators().isCarrying(vehicle)) {
            vehicle.hold();
            trip.stillSince = now;
            return;
        }
        if (trip.before == null || vehicle.position().distanceTo(trip.before) > 0.5) {
            trip.before = vehicle.position();
            trip.stillSince = now;
        }
        if (trip.search != null) {
            vehicle.hold();
            trip.stillSince = now;
            State state = trip.search.state();
            if (state == State.SEARCHING) {
                return;
            }
            if (state == State.FOUND) {
                trip.route = trip.search.route();
                trip.at = 0;
            }
            trip.search = null;
            if (state != State.FOUND) {
                noWay(trip, vehicle, state);
            }
            return;
        }
        if (trip.route == null) {
            vehicle.hold();
            plan(trip, level, vehicle);
            return;
        }
        if (trip.ride != null) {
            if (ride(trip, vehicle, now)) {
                return;
            }
            if (trip.route == null) {
                return;
            }
        }
        follow(trip, vehicle, now);
    }

    private static double left(Trip trip, Vec3 from) {
        return Math.hypot(trip.x - from.x, trip.z - from.z);
    }

    private void plan(Trip trip, ServerLevel level, VehicleEntity vehicle) {
        double left = left(trip, vehicle.position());
        BlockPos there = BlockPos.containing(trip.x, vehicle.getY(), trip.z);
        boolean loaded = level.isLoaded(there);
        Vec3 goal = trip.y != null ? new Vec3(trip.x, trip.y, trip.z) : facility.errands().ground(level, there.getX(), there.getZ()).orElse(null);
        if (!trip.inStretches && (loaded || left <= PLANNED)) {
            trip.last = true;
            trip.search = facility.wayFinder().find(vehicle, goal != null ? goal : new Vec3(trip.x, vehicle.getY(), trip.z), CLOSE_ENOUGH);
            return;
        }
        trip.inStretches = true;
        if (loaded && left <= STRETCHES[0] && goal != null && trip.tried == 0) {
            trip.last = true;
            trip.search = facility.wayFinder().find(vehicle, goal, CLOSE_ENOUGH);
            return;
        }
        trip.last = false;
        if (trip.tried >= ASIDE.length) {
            finish(trip, "stuck");
            return;
        }
        Vec3 way = new Vec3(trip.x - vehicle.getX(), 0, trip.z - vehicle.getZ()).normalize().yRot(ASIDE[trip.tried] * Mth.DEG_TO_RAD);
        for (int length : STRETCHES) {
            Vec3 end = vehicle.position().add(way.scale(Math.min(length, Math.max(12, left))));
            Optional<Vec3> ground = facility.errands().ground(level, Mth.floor(end.x), Mth.floor(end.z));
            if (ground.isPresent()) {
                trip.search = facility.wayFinder().find(vehicle, ground.get(), CLOSE_ENOUGH + 2, STRETCH_LIMIT);
                return;
            }
        }
        trip.tried++;
    }

    private void noWay(Trip trip, VehicleEntity vehicle, State state) {
        if (!trip.last) {
            trip.tried++;
        } else if (!trip.inStretches && state == State.UNKNOWN && left(trip, vehicle.position()) > STRETCHES[2]) {
            trip.inStretches = true;
        } else {
            finish(trip, "no_way");
        }
    }

    /** False once it is out of the elevator, or has to look for another way. */
    private boolean ride(Trip trip, VehicleEntity vehicle, long now) {
        Elevators.Boarding boarding = now - trip.rideSince > RIDE_AT_MOST ? Elevators.Boarding.FAILED : facility.elevators().board(trip.ride, vehicle, trip.arrived);
        trip.arrived |= boarding.arrived();
        if (boarding.next() != null) {
            vehicle.steerTo(boarding.next(), SLOW);
            trip.stillSince = now;
            return true;
        }
        trip.ride = null;
        if (!trip.arrived) {
            again(trip);
        }
        return false;
    }

    private void again(Trip trip) {
        trip.route = null;
        if (++trip.retries > MOST_RETRIES) {
            finish(trip, "stuck");
        }
    }

    private void follow(Trip trip, VehicleEntity vehicle, long now) {
        List<Route.Step> steps = trip.route.steps();
        int stop = steps.size() - 1;
        for (int i = trip.at; i < steps.size(); i++) {
            if (steps.get(i).ride() != null) {
                stop = i;
                break;
            }
        }
        double nearest = Double.MAX_VALUE;
        for (int i = Math.max(0, trip.at - 3); i <= Math.min(stop, trip.at + LOOK_AHEAD); i++) {
            Vec3 off = steps.get(i).place().subtract(vehicle.position());
            double away = off.horizontalDistance() + (Math.abs(off.y) > SAME_FLOOR ? 100 : 0);
            if (away <= nearest && steps.subList(i, Math.max(i, trip.at)).stream().noneMatch(step -> step.ride() != null)) {
                nearest = away;
                trip.at = i;
            }
        }
        if (nearest > LOST || now - trip.stillSince > STILL_FOR) {
            vehicle.hold();
            trip.stillSince = now;
            again(trip);
            return;
        }
        boolean rides = steps.get(stop).ride() != null;
        if (rides && stop - trip.at <= LINE_UP + 1) {
            Route.Ride ride = steps.get(stop).ride();
            int out = stop + 1;
            while (out < Math.min(steps.size() - 1, stop + LINE_UP + 3) && steps.get(out + 1).ride() == null) {
                out++;
            }
            trip.ride = new Ride(ride.elevator(), ride.from() - 1, steps.get(Math.max(0, stop - LINE_UP)).place(), ride.to() - 1, steps.get(out).place());
            trip.rideSince = now;
            trip.arrived = false;
            trip.at = stop + 1;
            return;
        }
        int end = rides ? Math.max(0, stop - LINE_UP) : stop;
        double rest = end - trip.at + vehicle.position().subtract(steps.get(trip.at).place()).horizontalDistance();
        if (!rides && rest < 1.6) {
            arrive(trip, vehicle);
            return;
        }
        int ahead = Math.min(end, trip.at + LOOK_AHEAD);
        while (ahead > trip.at + 1 && !isClear(vehicle, steps, trip.at, ahead)) {
            ahead--;
        }
        Vec3 aim = steps.get(Math.max(ahead, Math.min(end, trip.at + 1))).place();
        double pace = Math.min(vehicle.model().motor().top() * 0.8, 0.12 + 0.05 * aim.subtract(vehicle.position()).horizontalDistance());
        if (!vehicle.level().canSeeSky(vehicle.blockPosition().above())) {
            pace = Math.min(pace, INDOORS);
        }
        vehicle.steerTo(aim, Math.min(pace, trip.last || rides ? 0.08 + 0.06 * rest : pace));
    }

    private void arrive(Trip trip, VehicleEntity vehicle) {
        if (trip.last) {
            finish(trip, "arrived");
            return;
        }
        trip.route = null;
        trip.tried = 0;
        trip.retries = 0;
        double left = left(trip, vehicle.position());
        if (left < trip.closest - 6) {
            trip.closest = left;
            trip.vain = 0;
        } else if (++trip.vain > VAIN_STRETCHES) {
            finish(trip, "stuck");
        }
    }

    /** Whether it can go straight to a later step of its route, with room at the sides and ground below. */
    private static boolean isClear(VehicleEntity vehicle, List<Route.Step> steps, int from, int to) {
        Vec3 start = vehicle.position();
        Vec3 end = steps.get(to).place();
        Vec3 way = end.subtract(start).multiply(1, 0, 1);
        double length = way.length();
        double half = vehicle.getBbWidth() / 2 + 0.1;
        for (double along = 0.5; along < length; along += 0.5) {
            double part = along / length;
            double y = steps.get(Math.min(to, from + (int) Math.round(part * (to - from)))).place().y;
            double x = start.x + way.x * part;
            double z = start.z + way.z * part;
            if (!vehicle.level().noBlockCollision(vehicle, new AABB(x - half, y + 1.1, z - half, x + half, y + 2, z + half))
                    || vehicle.level().noBlockCollision(vehicle, new AABB(x - 0.4, y - 1.5, z - 0.4, x + 0.4, y + 0.9, z + 0.4))) {
                return false;
            }
        }
        return true;
    }

    /** For the tablet: the last part of a translation key. */
    public String status(VehicleRecord record) {
        VehicleEntity vehicle = live(record).orElse(null);
        if (isUnderWay(record.id())) {
            return "under_way";
        }
        return vehicle != null && vehicle.isVehicle() ? "driven" : "parked";
    }

    /** For tests and for looking into a problem. */
    public String describe(UUID id) {
        Trip trip = trips.get(id);
        return trip == null ? "[no trip]" : "[%s, step %d of %d%s%s, tried %d, retries %d]".formatted(trip.search != null ? "searching" : trip.route == null ? "planning" : "driving",
                trip.at, trip.route == null ? 0 : trip.route.steps().size(), trip.ride == null ? "" : ", riding", trip.inStretches ? ", in stretches" : "", trip.tried, trip.retries).toLowerCase(Locale.ROOT);
    }
}
