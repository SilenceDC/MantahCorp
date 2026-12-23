package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.infrastructure.Connection;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.dome.DomeRoute.Traveller;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import com.silencedc.mantahcorp.infrastructure.ElevatorPlanner;
import com.silencedc.mantahcorp.infrastructure.ElevatorPlanner.Leg;
import com.silencedc.mantahcorp.infrastructure.ElevatorPlanner.Shaft;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.network.ElevatorPayloads;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Elevators people build from any blocks on a floor of platform blocks. Floor markers beside the shaft
 * are its stops. Between floors the car is an {@link ElevatorCarEntity}; at a floor it is real blocks
 * again, so everything can simply walk in and out.
 */
public final class Elevators {
    private static final int INTERVAL = 4;
    private static final int DWELL = 70;
    private static final int MAX_SIDE = 16;
    private static final int MAX_HEIGHT = 12;
    /** Markers and landing doors may stand this far from the shaft. */
    private static final int BESIDE = 3;
    private static final double USE_RANGE = 10;
    private static final double RIDE_RANGE = 128;
    /** Room that is left between somebody who waits and the shaft. */
    private static final double CLEAR = 1.2;
    /** From here on the car is called, so nobody has to wait for it. */
    private static final double CALL_FROM = 20;
    private static final double SHORT_OF = 3.2;
    /** Drones hover up to this high above the floor they are on. */
    private static final double HOVER = 12;

    /** How an elevator stands to a door beside its shaft. */
    public enum Landing {
        /** The door has nothing to do with an elevator. */
        NONE,
        /** The car is somewhere else, or about to leave. */
        SHUT,
        HERE,
        /** The car has just arrived. */
        ARRIVED
    }

    /** A trip for a robot. The heights are those of the floor markers, the places are on top of them. */
    public record Ride(UUID elevator, int from, Vec3 board, int to, Vec3 leave) {}

    private static final class Traffic {
        final Set<Integer> calls = new LinkedHashSet<>();
        long stayUntil;
        boolean leaving;
        boolean warned;
    }

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Traffic> traffic = new HashMap<>();

    Elevators(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Collection<ElevatorRecord> all() {
        return data.elevators();
    }

    public Optional<ElevatorRecord> elevator(UUID id) {
        return Optional.ofNullable(data.elevator(id));
    }

    /** The elevator whose standing car contains this block. */
    public Optional<ElevatorRecord> at(Level level, BlockPos pos) {
        return data.elevators().stream().filter(e -> e.moving().isEmpty() && e.car().isIn(level) && e.car().contains(pos)).findFirst();
    }

    /** Its stops from the bottom up, one for each height. */
    public List<DeviceRecord> floors(ElevatorRecord elevator) {
        BlockArea car = elevator.car();
        BlockArea beside = new BlockArea(car.dimension(), car.min().offset(-BESIDE, 0, -BESIDE), car.max().offset(BESIDE, 0, BESIDE));
        List<DeviceRecord> floors = new ArrayList<>();
        facility.devices().floors().stream()
                .filter(marker -> marker.dimension().equals(car.dimension()) && beside.containsColumn(marker.pos()) && !car.containsColumn(marker.pos()))
                .sorted(Comparator.comparingInt(marker -> marker.pos().getY()))
                .forEach(marker -> {
                    if (floors.isEmpty() || floors.getLast().pos().getY() != marker.pos().getY()) {
                        floors.add(marker);
                    }
                });
        return floors;
    }

    private Traffic traffic(UUID id) {
        return traffic.computeIfAbsent(id, key -> new Traffic());
    }

    // --- Building ---

    /** Makes a car of all blocks between two corners. Its lowest layer has to be platform blocks. */
    public Connection connect(ServerLevel level, BlockPos a, BlockPos b) {
        BlockArea area = BlockArea.between(level, a, b);
        if (area.sizeX() > MAX_SIDE || area.sizeZ() > MAX_SIDE || area.sizeY() > MAX_HEIGHT) {
            return Connection.TOO_LARGE;
        }
        for (BlockPos pos : area.blocks()) {
            BlockState state = level.getBlockState(pos);
            if (pos.getY() == area.min().getY() && !state.is(ModBlocks.ELEVATOR_PLATFORM.get())) {
                return Connection.NO_PLATFORM;
            }
            if (state.hasBlockEntity()) {
                return Connection.HAS_CONTENTS;
            }
            if (facility.doors().at(level, pos).isPresent()) {
                return Connection.ALREADY_USED;
            }
        }
        if (data.elevators().stream().anyMatch(e -> e.car().dimension().equals(area.dimension())
                && e.car().atHeight(0).box().intersects(area.atHeight(0).box()))) {
            return Connection.ALREADY_USED;
        }
        ElevatorRecord elevator = new ElevatorRecord(UUID.randomUUID(), freeName(), area, AccessLevel.NONE, Optional.empty());
        data.put(elevator);
        facility.log(Severity.INFO, "elevator_built", elevator.name(), Integer.toString(floors(elevator).size()));
        return Connection.CONNECTED;
    }

    private String freeName() {
        for (int number = 1; ; number++) {
            String name = "Elevator " + number;
            if (data.elevators().stream().noneMatch(e -> e.name().equals(name))) {
                return name;
            }
        }
    }

    public void disconnect(UUID id) {
        ElevatorRecord elevator = data.elevator(id);
        if (elevator != null && elevator.moving().isEmpty()) {
            data.removeElevator(id);
            traffic.remove(id);
            facility.devices().forget(id);
            facility.log(Severity.WARNING, "elevator_removed", elevator.name());
        }
    }

    public void rename(UUID id, String name) {
        elevator(id).ifPresent(e -> data.put(e.named(name)));
    }

    public void setAccess(UUID id, AccessLevel access) {
        elevator(id).ifPresent(e -> {
            data.put(e.with(access));
            facility.log(Severity.INFO, "door_access", e.name(), access.name().toLowerCase(Locale.ROOT));
        });
    }

    // --- People ---

    private boolean mayUse(ServerPlayer player, ElevatorRecord elevator) {
        AccessLevel required = data.lockdown() && !elevator.access().allows(AccessLevel.SECURITY) ? AccessLevel.SECURITY : elevator.access();
        boolean allowed = facility.clearanceOf(player).allows(required);
        if (!allowed) {
            tell(player, "denied", elevator.name());
        }
        return allowed;
    }

    private static void tell(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.elevator." + key, args), true);
    }

    /** Beside the shaft a panel calls the car. Once it is there, and inside the car, it offers the floors. */
    public void press(ServerPlayer player, ElevatorRecord elevator, BlockPos panel) {
        if (!mayUse(player, elevator)) {
            return;
        }
        DeviceRecord here = floors(elevator).stream()
                .min(Comparator.comparingInt(floor -> Math.abs(floor.pos().getY() + 1 - panel.getY()))).orElse(null);
        if (here == null) {
            tell(player, "no_floors", elevator.name());
        } else if (elevator.car().contains(panel) || elevator.moving().isEmpty() && elevator.y() == here.pos().getY()) {
            offer(player, elevator);
        } else {
            call(elevator.id(), here.pos().getY());
            tell(player, facility.power().isOn(elevator) ? "coming" : "no_power", elevator.name());
        }
    }

    /** Shows the player the list of floors. */
    public void offer(ServerPlayer player, ElevatorRecord elevator) {
        if (!mayUse(player, elevator)) {
            return;
        }
        List<ElevatorPayloads.Floor> floors = new ArrayList<>();
        for (DeviceRecord floor : floors(elevator)) {
            floors.add(new ElevatorPayloads.Floor(floor.pos().getY(), floor.name()));
        }
        if (floors.isEmpty()) {
            tell(player, "no_floors", elevator.name());
        } else {
            PacketDistributor.sendToPlayer(player, new ElevatorPayloads.OfferFloors(elevator.id(), elevator.name(),
                    elevator.moving().isPresent() ? Integer.MIN_VALUE : elevator.y(), floors));
        }
    }

    /** The answer to {@link #offer}. The client is not trusted, so everything is checked again. */
    public void choose(ServerPlayer player, UUID id, int y) {
        ElevatorRecord elevator = data.elevator(id);
        if (elevator == null || !elevator.car().isIn(player.level()) || !mayUse(player, elevator)) {
            return;
        }
        Vec3 there = player.position();
        BlockArea shaft = elevator.car().atHeight(player.getBlockY());
        if (shaft.box().distanceToSqr(there) <= USE_RANGE * USE_RANGE) {
            call(id, y);
        }
    }

    /** Sends the car to a floor. False if it has no such floor. */
    public boolean call(UUID id, int y) {
        ElevatorRecord elevator = data.elevator(id);
        if (elevator == null || floors(elevator).stream().noneMatch(floor -> floor.pos().getY() == y)) {
            return false;
        }
        Traffic t = traffic(id);
        if (elevator.moving().isEmpty() && elevator.y() == y && !t.leaving) {
            t.stayUntil = Math.max(t.stayUntil, facility.now() + DWELL);
        } else {
            t.calls.add(y);
        }
        return true;
    }

    // --- Robots ---

    /**
     * Finds the elevator to take first on the way to a place that cannot be reached on foot.
     *
     * @param avoid elevators that led nowhere
     */
    public Optional<Ride> plan(Entity who, Vec3 target, Set<UUID> avoid) {
        if (!(who.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        Traveller size = DomeRoutes.sizeOf(who);
        List<Shaft> shafts = new ArrayList<>();
        for (ElevatorRecord elevator : data.elevators()) {
            if (elevator.car().isIn(level) && fits(size, elevator.car())) {
                shafts.add(new Shaft(elevator.id(), floors(elevator).stream().map(floor -> Vec3.atBottomCenterOf(floor.pos().above())).toList()));
            }
        }
        Vec3 start = who.isNoGravity() ? onFloor(who.position(), shafts) : who.position();
        Vec3 goal = who.isNoGravity() ? onFloor(target, shafts) : target;
        Leg leg = ElevatorPlanner.first(start, goal, shafts, avoid, RIDE_RANGE, place -> facility.routes().distance(who, place, target)).orElse(null);
        if (leg == null) {
            return Optional.empty();
        }
        ElevatorRecord elevator = data.elevator(leg.shaft());
        List<DeviceRecord> floors = floors(elevator);
        DeviceRecord from = floors.get(leg.from());
        DeviceRecord to = floors.get(leg.to());
        return Optional.of(new Ride(elevator.id(), from.pos().getY(), landing(level, elevator, from, size), to.pos().getY(), landing(level, elevator, to, size)));
    }

    /** The floor below somebody who flies. */
    private static Vec3 onFloor(Vec3 place, List<Shaft> shafts) {
        double floor = shafts.stream().flatMap(shaft -> shaft.landings().stream()).mapToDouble(Vec3::y).filter(y -> y <= place.y + 1 && y > place.y - HOVER).max().orElse(place.y);
        return new Vec3(place.x, floor, place.z);
    }

    /** Whether there is an elevator that way, but none large enough. */
    public boolean isTooSmall(Entity who, Vec3 target) {
        return Math.abs(target.y - who.getY()) > ElevatorPlanner.SAME_FLOOR && data.elevators().stream().anyMatch(e -> e.car().isIn(who.level()))
                && data.elevators().stream().noneMatch(e -> e.car().isIn(who.level()) && fits(DomeRoutes.sizeOf(who), e.car()));
    }

    private DeviceRecord closest(ElevatorRecord elevator, double y) {
        return floors(elevator).stream().min(Comparator.comparingDouble(floor -> Math.abs(floor.pos().getY() + 1 - y))).orElse(null);
    }

    static boolean fits(Traveller who, BlockArea car) {
        return Math.min(car.sizeX(), car.sizeZ()) >= who.width() && Math.max(car.sizeX(), car.sizeZ()) >= who.along()
                && (car.sizeY() == 1 || car.sizeY() - 1 >= who.height());
    }

    /**
     * Where to wait for the car, and where to go when leaving it. Often that is on the floor marker. But the marker may
     * touch the shaft, and somebody wide who stood there would be in the way of the car, which then never comes.
     */
    private static Vec3 landing(ServerLevel level, ElevatorRecord elevator, DeviceRecord marker, Traveller who) {
        Vec3 onMarker = Vec3.atBottomCenterOf(marker.pos().above());
        AABB shaft = elevator.car().box();
        double beside = Math.max(Math.max(shaft.minX - onMarker.x, onMarker.x - shaft.maxX), Math.max(shaft.minZ - onMarker.z, onMarker.z - shaft.maxZ));
        if (beside >= who.width() / 2 + 0.3 && who.width() < 2) {
            return onMarker;
        }
        Vec3 middle = shaft.getCenter();
        List<Direction> sides = Direction.Plane.HORIZONTAL.stream().sorted(Comparator.comparingDouble(side -> -beyond(shaft, side, onMarker))).toList();
        for (Direction side : sides) {
            for (double gap : new double[]{who.along() / 2 + CLEAR, who.width() / 2 + CLEAR}) {
                double out = gap + (side.getAxis() == Direction.Axis.X ? shaft.getXsize() : shaft.getZsize()) / 2;
                Vec3 place = new Vec3(middle.x + side.getStepX() * out, onMarker.y, middle.z + side.getStepZ() * out);
                AABB body = AABB.ofSize(place, who.width(), 0, who.width()).setMaxY(place.y + Math.max(1, who.height())).move(0, 0.05, 0);
                if (level.noBlockCollision(null, body) && !level.noBlockCollision(null, AABB.ofSize(place, 0.5, 0.4, 0.5))) {
                    return place;
                }
            }
        }
        return onMarker;
    }

    private static double beyond(AABB shaft, Direction side, Vec3 at) {
        return switch (side) {
            case WEST -> shaft.minX - at.x;
            case EAST -> at.x - shaft.maxX;
            case NORTH -> shaft.minZ - at.z;
            default -> at.z - shaft.maxZ;
        };
    }

    /** In the way of the car: somewhere in the shaft while the car is on another floor. */
    public boolean isInTheWay(UUID id, Entity who) {
        ElevatorRecord elevator = data.elevator(id);
        if (elevator == null || isInside(id, who)) {
            return false;
        }
        AABB shaft = elevator.car().box();
        AABB body = who.getBoundingBox();
        return body.maxX > shaft.minX && body.minX < shaft.maxX && body.maxZ > shaft.minZ && body.minZ < shaft.maxZ;
    }

    /**
     * Where to go for somebody in a shaft whose car is on its way, or is wanted on another floor. Empty if nobody
     * has to move. Whoever cannot fly has no business in an empty shaft at all: its bottom is a pit.
     */
    public Optional<Vec3> wayOut(Entity who) {
        if (!(who.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        for (ElevatorRecord elevator : data.elevators()) {
            Traffic t = traffic.get(elevator.id());
            if (!elevator.car().isIn(level) || who.isNoGravity() && elevator.moving().isEmpty() && (t == null || t.calls.isEmpty()) || !isInTheWay(elevator.id(), who) || isCarrying(who)) {
                continue;
            }
            DeviceRecord here = closest(elevator, who.getY());
            if (here != null && Math.abs(here.pos().getY() + 1 - who.getY()) <= ElevatorPlanner.SAME_FLOOR && here.pos().getY() != elevator.y()) {
                return Optional.of(landing(level, elevator, here, DomeRoutes.sizeOf(who)));
            }
        }
        return Optional.empty();
    }

    /** Neither in a car nor in a shaft. */
    public boolean isClear(Entity who) {
        return !isCarrying(who) && data.elevators().stream().noneMatch(e -> e.car().isIn(who.level()) && (isInside(e.id(), who) || isInTheWay(e.id(), who)));
    }

    /** Calls the car for somebody who is on the way to it, unless that would only make others wait. */
    public void callFor(Ride ride, Entity who) {
        if (who.position().distanceTo(ride.board()) < CALL_FROM && !isInTheWay(ride.elevator(), who)) {
            call(ride.elevator(), ride.from());
        }
    }

    // --- Dinosaurs ---

    /**
     * What a dinosaur that takes an elevator does next.
     *
     * @param next where it should walk, or null if it is out of it, or cannot take it
     */
    record Boarding(Vec3 next, boolean arrived) {
        static final Boarding FAILED = new Boarding(null, false);
    }

    /** One step on the way into, up or down, and out of an elevator. Calls the car, holds it, and sends it off. */
    Boarding board(Ride ride, Entity dinosaur, boolean arrived) {
        ElevatorRecord elevator = data.elevator(ride.elevator());
        if (elevator == null) {
            return Boarding.FAILED;
        }
        if (isInside(ride.elevator(), dinosaur)) {
            if (elevator.y() == ride.to()) {
                call(ride.elevator(), ride.to()); // Holds the doors.
                // From close to the way out it goes on by itself.
                return new Boarding(dinosaur.position().distanceTo(ride.leave()) < SHORT_OF ? null : ride.leave(), true);
            }
            if (isReady(ride.elevator(), ride.from())) {
                call(ride.elevator(), ride.to());
            }
            return new Boarding(farSide(elevator, dinosaur), false);
        }
        if (arrived || Math.abs(dinosaur.getY() - ride.from() - 1) > ElevatorPlanner.SAME_FLOOR) {
            return new Boarding(null, arrived);
        }
        AABB shaft = elevator.car().box();
        double away = new Vec3(dinosaur.getX(), 0, dinosaur.getZ()).distanceTo(new Vec3(Math.clamp(dinosaur.getX(), shaft.minX, shaft.maxX), 0,
                Math.clamp(dinosaur.getZ(), shaft.minZ, shaft.maxZ)));
        if (isReady(ride.elevator(), ride.from()) && away < 6 + dinosaur.getBbWidth()) {
            call(ride.elevator(), ride.from());
            return new Boarding(farSide(elevator, dinosaur), false);
        }
        callFor(ride, dinosaur);
        return new Boarding(ride.board(), false);
    }

    /** Beyond the middle of the car, because dinosaurs stop short of where they are sent. */
    private static Vec3 farSide(ElevatorRecord elevator, Entity dinosaur) {
        AABB car = elevator.car().box();
        Vec3 middle = new Vec3(car.getCenter().x, car.minY + 1, car.getCenter().z);
        Vec3 way = middle.subtract(dinosaur.position()).multiply(1, 0, 1);
        double edge = dinosaur.getBbWidth() / 2 + 0.6;
        double roomX = Math.max(0, car.getXsize() / 2 - edge);
        double roomZ = Math.max(0, car.getZsize() / 2 - edge);
        Vec3 past = way.length() < 1 ? Vec3.ZERO : way.normalize().scale(2);
        return middle.add(Math.clamp(past.x, -roomX, roomX), 0, Math.clamp(past.z, -roomZ, roomZ));
    }

    /** The way leads no closer than this, and that is not where it should lead. */
    public static boolean isDeadEnd(Entity who, Path path) {
        return path != null && !path.canReach() && (path.getEndNode() == null || path.getEndNode().asVec3().distanceTo(who.position()) < 3);
    }

    /** True while the car stands at this floor, its doors can be used, and it is not about to leave. */
    public boolean isReady(UUID id, int y) {
        ElevatorRecord elevator = data.elevator(id);
        return elevator != null && elevator.moving().isEmpty() && elevator.y() == y && !traffic(id).leaving;
    }

    /** True while the car is under way with this passenger. */
    public boolean isCarrying(Entity passenger) {
        for (ElevatorRecord elevator : data.elevators()) {
            if (elevator.moving().isPresent() && elevator.car().isIn(passenger.level())
                    && ((ServerLevel) passenger.level()).getEntity(elevator.moving().get()) instanceof ElevatorCarEntity car
                    && car.cabin().contains(passenger.position())) {
                return true;
            }
        }
        return false;
    }

    /** True if somebody stands on the floor of the standing car. */
    public boolean isInside(UUID id, Entity entity) {
        ElevatorRecord elevator = data.elevator(id);
        if (elevator == null) {
            return false;
        }
        AABB box = elevator.car().box();
        Vec3 at = entity.position();
        return at.x > box.minX && at.x < box.maxX && at.z > box.minZ && at.z < box.maxZ && at.y >= box.minY && at.y < box.minY + 5;
    }

    // --- Doors at the floors ---

    public Landing landing(DoorRecord door) {
        for (ElevatorRecord elevator : data.elevators()) {
            BlockArea car = elevator.car();
            if (!car.dimension().equals(door.area().dimension())
                    || !car.atHeight(door.area().min().getY()).box().inflate(1.01, 0, 1.01).intersects(door.area().box().inflate(-0.01))) {
                continue;
            }
            int floor = door.area().min().getY() - 1;
            if (floors(elevator).stream().noneMatch(marker -> marker.pos().getY() == floor)) {
                continue;
            }
            Traffic t = traffic(elevator.id());
            if (elevator.moving().isPresent() || elevator.y() != floor || t.leaving) {
                return Landing.SHUT;
            }
            return facility.now() < t.stayUntil ? Landing.ARRIVED : Landing.HERE;
        }
        return Landing.NONE;
    }

    // --- Operation ---

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        for (ElevatorRecord elevator : List.copyOf(data.elevators())) {
            Traffic t = traffic.get(elevator.id());
            ServerLevel level = facility.levelOf(elevator.car().dimension());
            if (t == null || elevator.moving().isPresent() || level == null || !level.isLoaded(elevator.car().min()) || !level.isLoaded(elevator.car().max())) {
                continue;
            }
            if (!facility.power().isOn(elevator)) {
                continue; // Whoever called has to wait. A car on its way still arrives.
            }
            if (t.calls.remove(elevator.y())) {
                t.stayUntil = now + DWELL;
            }
            if (t.calls.isEmpty()) {
                t.leaving = false;
            } else if (now >= t.stayUntil) {
                t.leaving = true;
                boolean shut = data.doors().stream().noneMatch(door -> facility.doors().isOpen(door.id()) && landing(door) == Landing.SHUT);
                if (shut) {
                    depart(level, elevator, t);
                }
            }
        }
    }

    private void depart(ServerLevel level, ElevatorRecord elevator, Traffic t) {
        int to = t.calls.iterator().next();
        t.calls.remove(to);
        t.leaving = false;
        BlockArea car = elevator.car();
        for (BlockPos pos : BlockPos.betweenClosed(car.min(), car.max().atY(car.min().getY()))) {
            if (!level.getBlockState(pos).is(ModBlocks.ELEVATOR_PLATFORM.get())) {
                disconnect(elevator.id()); // Somebody took its floor apart.
                return;
            }
        }
        BlockPos obstacle = obstacle(level, car, to);
        if (obstacle != null) {
            if (!t.warned) {
                t.warned = true;
                facility.log(Severity.WARNING, "elevator_blocked", elevator.name(), obstacle.toShortString());
            }
            return;
        }
        t.warned = false;
        ElevatorCarEntity entity = ElevatorCarEntity.of(level, elevator, to);
        data.put(elevator.movingAs(entity.getUUID()));
        level.addFreshEntity(entity);
    }

    /** The first block that is in the way of the car, or null. */
    private static BlockPos obstacle(ServerLevel level, BlockArea car, int to) {
        // People on an open platform need room above their heads.
        int height = Math.max(car.sizeY(), 3);
        int low = Math.min(car.min().getY(), to);
        int high = Math.max(car.min().getY(), to) + height - 1;
        for (BlockPos pos : BlockPos.betweenClosed(car.min().atY(low), car.max().atY(high))) {
            if (!car.contains(pos) && !ElevatorCarEntity.isFree(level, pos)) {
                return pos.immutable();
            }
        }
        return null;
    }

    /** Called by the car when its blocks are back in the world. */
    public void arrived(UUID id, int y) {
        ElevatorRecord elevator = data.elevator(id);
        if (elevator != null) {
            BlockArea from = elevator.car();
            data.put(elevator.dockedAt(y));
            facility.devices().carry(from, from.atHeight(y));
            Traffic t = traffic(id);
            t.stayUntil = facility.now() + DWELL;
            t.calls.remove(y);
        }
    }
}
