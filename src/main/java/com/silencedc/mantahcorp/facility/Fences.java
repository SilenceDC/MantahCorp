package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.robot.BarrierLine;
import com.silencedc.mantahcorp.robot.BarrierLine.Shape;
import com.silencedc.mantahcorp.robot.BarrierLine.Side;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Walls of drones in any shape. People and robots walk through them, dinosaurs do not.
 *
 * <p>Every drone saves the whole shape, so nothing else has to be stored. The ones on duty share the line.
 * If one leaves to charge or is lost, the others move apart, and make room again when it is back.
 */
public final class Fences {
    public enum Result { RAISED, TOO_SHORT, TOO_FEW, TOO_LONG }

    /**
     * @param drones how many come, or how many it would take
     * @param limit  how many there are, or how many one barrier can have
     */
    public record Answer(Result result, int drones, int limit) {
        public Component message() {
            return Component.translatable("message.mantahcorp.barrier." + result.name().toLowerCase(Locale.ROOT), drones, limit);
        }
    }

    private static final int INTERVAL = 5;
    private static final double COMFORTABLE_GAP = 6;
    /** While some are away to charge, the others stretch their barrier this far. */
    private static final double STRETCHED = 28;
    /** So close, more drones come than it takes. From farther away only as many as are missing. */
    private static final double SEARCH = 96;
    private static final float READY = 0.35F;
    /** Farther than this in one tick is no step but a teleport or a ride. */
    private static final double STEP = 4;
    private static final double WIDEST = 1.6;
    private static final double BELOW = 3;
    private static final double HEIGHT = 4.5;

    private final Facility facility;
    private final Map<Level, List<Side>> sides = new HashMap<>();
    private final Map<Level, Integer> links = new HashMap<>();
    /** Walls in which everybody has reached their place once. */
    private final Set<UUID> complete = new HashSet<>();
    private final Map<UUID, Vec3> before = new HashMap<>();

    Fences(Facility facility) {
        this.facility = facility;
    }

    /**
     * Sends drones to form a wall.
     *
     * @param marked places on the ground. If the last is back at the first, the shape is closed
     * @param chosen who has to do it. If empty or not enough, free drones come, as many as it takes
     */
    public Answer raise(ServerLevel level, List<Vec3> marked, List<DroneEntity> chosen, Vec3 near) {
        Shape shape = BarrierLine.shape(marked);
        if (shape.corners().size() < 2) {
            return new Answer(Result.TOO_SHORT, 0, 0);
        }
        int needed = BarrierLine.needed(shape, BarrierLine.LONGEST_GAP);
        if (needed > BarrierLine.MOST_DRONES) {
            return new Answer(Result.TOO_LONG, needed, BarrierLine.MOST_DRONES);
        }
        Vec3 first = shape.corners().getFirst();
        List<DroneEntity> drones = new ArrayList<>(chosen);
        drones.removeIf(drone -> drone.level() != level || !drone.hasPower());
        drones.sort(Comparator.comparingDouble(drone -> drone.distanceToSqr(first)));
        drones = new ArrayList<>(drones.subList(0, Math.min(drones.size(), BarrierLine.MOST_DRONES)));
        int comfortable = chosen.isEmpty() ? Math.min(BarrierLine.MOST_DRONES, Math.max(needed, BarrierLine.needed(shape, COMFORTABLE_GAP))) : needed;
        List<DroneEntity> free = free(level);
        free.removeAll(drones);
        free.sort(Comparator.comparingDouble(drone -> drone.distanceToSqr(first)));
        for (DroneEntity drone : free) {
            if (drones.size() < needed || drones.size() < comfortable && drone.position().distanceTo(near) < SEARCH) {
                drones.add(drone);
            }
        }
        if (drones.size() < needed) {
            // Those in storage bays are the last to be called.
            List<UUID> stored = facility.data().units().stream().filter(unit -> unit.type() == UnitType.DRONE && unit.battery() > READY
                    && isIn(level, unit) && facility.storage().isStored(unit.id())).map(UnitRecord::id).toList();
            if (drones.size() + stored.size() >= needed) {
                for (UUID unit : stored) {
                    if (drones.size() < needed && facility.storage().deploy(unit) && level.getEntity(unit) instanceof DroneEntity drone) {
                        drones.add(drone);
                    }
                }
            }
        }
        if (drones.size() < needed) {
            return new Answer(Result.TOO_FEW, needed, drones.size());
        }
        UUID wall = UUID.randomUUID();
        List<BlockPos> corners = shape.corners().stream().map(BlockPos::containing).toList();
        List<Vec3> places = BarrierLine.places(shape, drones.size());
        for (int i = 0; i < places.size(); i++) {
            Vec3 place = places.get(i);
            DroneEntity drone = drones.stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(place))).orElseThrow();
            drones.remove(drone);
            facility.security().recall(drone.unitId(), facility.now());
            drone.joinWall(wall, corners, shape.closed(), i);
        }
        return new Answer(Result.RAISED, places.size(), BarrierLine.MOST_DRONES);
    }

    /** Drones that nobody can ask, because the land around them sleeps, although they are needed. */
    public List<UnitRecord> missing(ServerLevel level, List<Vec3> marked, int chosen) {
        Shape shape = BarrierLine.shape(marked);
        int needed = shape.corners().size() < 2 ? 0 : BarrierLine.needed(shape, BarrierLine.LONGEST_GAP);
        if (needed > BarrierLine.MOST_DRONES || Math.max(chosen, free(level).size()) >= needed) {
            return List.of();
        }
        Set<UUID> awake = new HashSet<>();
        facility.security().units().forEach(unit -> awake.add(unit.unitId()));
        return facility.data().units().stream().filter(unit -> unit.type() == UnitType.DRONE && unit.battery() > READY && isIn(level, unit)
                && !awake.contains(unit.id()) && !facility.storage().isStored(unit.id())).toList();
    }

    private static boolean isIn(ServerLevel level, UnitRecord unit) {
        return unit.lastPosition().dimension().equals(level.dimension().location().toString());
    }

    /** Whoever has nothing better to do, also if it sits in standby or charges and has enough by now. Patrols go on. */
    private static boolean isFree(UnitOrder order) {
        return order == UnitOrder.STAY || order == UnitOrder.ROUNDS || order == UnitOrder.STANDBY || order == UnitOrder.CHARGE;
    }

    private List<DroneEntity> free(ServerLevel level) {
        List<DroneEntity> free = new ArrayList<>();
        for (SecurityUnit unit : facility.security().units()) {
            if (unit instanceof DroneEntity drone && drone.level() == level && isFree(drone.order())
                    && drone.batteryLevel() > READY && facility.security().assignmentOf(drone.unitId()).isEmpty()) {
                free.add(drone);
            }
        }
        return free;
    }

    void tick(long now) {
        if (now % INTERVAL == 0) {
            end();
            organize();
        }
        if (sides.isEmpty()) {
            before.clear();
        } else {
            hold();
        }
    }

    // --- Switching barriers off ---

    /** @param length in blocks */
    public record Wall(UUID id, int drones, int length, Vec3 middle, boolean stands) {}

    private List<DroneEntity> drones() {
        List<DroneEntity> drones = new ArrayList<>();
        for (SecurityUnit unit : facility.security().units()) {
            if (unit instanceof DroneEntity drone && !drone.isRemoved()) {
                drones.add(drone);
            }
        }
        return drones;
    }

    /** Every wall of drones, in the order they appear on the tablet. */
    public List<Wall> walls() {
        Map<UUID, List<DroneEntity>> all = new TreeMap<>();
        drones().forEach(drone -> drone.wallId().ifPresent(wall -> all.computeIfAbsent(wall, id -> new ArrayList<>()).add(drone)));
        List<Wall> walls = new ArrayList<>();
        all.forEach((id, drones) -> {
            DroneEntity any = drones.getFirst();
            Shape shape = new Shape(any.wallCorners().stream().map(Vec3::atBottomCenterOf).toList(), any.isWallClosed());
            Vec3 sum = shape.corners().stream().reduce(Vec3.ZERO, Vec3::add);
            walls.add(new Wall(id, drones.size(), (int) Math.round(shape.length()), sum.scale(1.0 / Math.max(1, shape.corners().size())), complete.contains(id)));
        });
        return walls;
    }

    /** Dinosaurs with drones around them. The network replaces every drone that is taken away, so only calling all of it off helps. */
    public List<Incident> rings() {
        return facility.security().incidents().stream().filter(incident -> incident.state() == Incident.State.RESPONDING && incident.crewCount(UnitType.DRONE) > 0).toList();
    }

    /** Switches off a wall, or the ring around a dinosaur. Everybody goes back to what they did before. False if there is no such barrier. */
    public boolean disable(UUID id) {
        if (walls().stream().anyMatch(wall -> wall.id().equals(id))) {
            facility.data().endWall(id);
            end();
            organize();
            return true;
        }
        return rings().stream().anyMatch(incident -> incident.dinosaurId().equals(id)) && facility.security().standDown(id);
    }

    /** Returns how many there were. */
    public int disableAll() {
        List<UUID> all = new ArrayList<>(walls().stream().map(Wall::id).toList());
        rings().forEach(incident -> all.add(incident.dinosaurId()));
        return (int) all.stream().filter(this::disable).count();
    }

    private void end() {
        for (DroneEntity drone : drones()) {
            if (drone.wallId().filter(facility.data().endedWalls()::contains).isPresent()) {
                drone.leaveWall();
            }
        }
    }

    private void organize() {
        Map<UUID, List<DroneEntity>> walls = new HashMap<>();
        for (SecurityUnit unit : facility.security().units()) {
            if (unit instanceof DroneEntity drone && !drone.isRemoved()) {
                drone.wall().ifPresent(wall -> walls.computeIfAbsent(wall, id -> new ArrayList<>()).add(drone));
            }
        }
        sides.clear();
        links.clear();
        complete.retainAll(walls.keySet());
        for (List<DroneEntity> drones : walls.values()) {
            drones.sort(Comparator.comparingInt(DroneEntity::wallIndex));
            DroneEntity any = drones.getFirst();
            ServerLevel level = (ServerLevel) any.level();
            Shape shape = new Shape(any.wallCorners().stream().map(Vec3::atBottomCenterOf).toList(), any.isWallClosed());
            List<Vec3> places = BarrierLine.places(shape, drones.size());
            for (int i = 0; i < places.size(); i++) {
                drones.get(i).sendToWall(ground(level, places.get(i)));
            }
            if (drones.stream().allMatch(DroneEntity::holdsWall)) {
                complete.add(any.wall().orElseThrow());
            }
            // Once it stands, the whole shape holds, also while the others move up for one that is gone. Otherwise
            // the barrier would cut a corner, and whoever stands in that corner would suddenly be outside.
            boolean whole = complete.contains(any.wall().orElseThrow()) && drones.size() >= BarrierLine.needed(shape, STRETCHED);
            if (whole) {
                for (int i = 0; i < shape.corners().size() - (shape.closed() ? 0 : 1); i++) {
                    addSide(level, shape.corners().get(i), shape.corners().get((i + 1) % shape.corners().size()));
                }
            }
            connect(level, drones.stream().filter(DroneEntity::holdsWall).toList(), shape.closed(), !whole);
            drones.stream().filter(drone -> !drone.holdsWall()).forEach(DroneEntity::unlink);
        }
    }

    private void connect(ServerLevel level, List<DroneEntity> drones, boolean closed, boolean holds) {
        for (int i = 0; i < drones.size(); i++) {
            DroneEntity drone = drones.get(i);
            boolean last = i == drones.size() - 1;
            DroneEntity next = last && !(closed && drones.size() > 2) ? null : drones.get((i + 1) % drones.size());
            if (next != null && next.distanceTo(drone) <= STRETCHED && next.position().subtract(drone.position()).horizontalDistance() > 0.5) {
                double bottom = lowest(level, drone.position(), next.position());
                drone.linkTo(next, (float) (Math.max(drone.getY(), next.getY()) - bottom));
                links.merge(level, 1, Integer::sum);
                if (holds) {
                    sides.computeIfAbsent(level, any -> new ArrayList<>())
                            .add(new Side(drone.position(), next.position(), bottom - BELOW, Math.max(drone.getY(), next.getY()) + 0.5));
                }
            } else if (next == null && drones.size() > 1) {
                drone.linkTo(drone, 0); // The other end. It has no neighbour, but shines like the others.
            } else {
                drone.unlink();
            }
        }
    }

    /** Between two corners of the shape, as high above the ground as the drones are. */
    private void addSide(ServerLevel level, Vec3 from, Vec3 to) {
        double lowest = Math.min(from.y, to.y);
        double highest = Math.max(from.y, to.y);
        int steps = Math.max(1, (int) (from.distanceTo(to) / 2));
        for (int i = 0; i <= steps; i++) {
            double ground = ground(level, from.lerp(to, (double) i / steps)).y;
            lowest = Math.min(lowest, ground);
            highest = Math.max(highest, ground);
        }
        sides.computeIfAbsent(level, any -> new ArrayList<>()).add(new Side(from, to, lowest - BELOW, highest + HEIGHT));
    }

    /** The lowest ground under the barrier, so that no gap is left in a dip. */
    private static double lowest(ServerLevel level, Vec3 from, Vec3 to) {
        double lowest = Math.min(from.y, to.y) - 1;
        int steps = Math.max(1, (int) (from.distanceTo(to) / 2));
        for (int i = 0; i <= steps; i++) {
            lowest = Math.min(lowest, ground(level, from.lerp(to, (double) i / steps).subtract(0, 4, 0)).y);
        }
        return lowest;
    }

    /** The floor nearest to a place, up to eight blocks above or below it. */
    private static Vec3 ground(ServerLevel level, Vec3 place) {
        BlockPos at = BlockPos.containing(place.add(0, 0.1, 0));
        if (level.isLoaded(at)) {
            for (int away = 0; away <= 8; away++) {
                for (BlockPos pos : new BlockPos[]{at.below(away), at.above(away)}) {
                    // The surface of water counts as well, so nobody hovers below it.
                    boolean open = level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
                    boolean floor = !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty() || !level.getFluidState(pos.below()).isEmpty();
                    if (open && floor) {
                        return new Vec3(place.x, pos.getY(), place.z);
                    }
                }
            }
        }
        return place;
    }

    // --- Dinosaurs ---

    /** Runs after everything has moved, and puts back whoever went through. Those on a truck may pass. */
    private void hold() {
        Map<UUID, Vec3> now = new HashMap<>();
        for (Entity dinosaur : List.copyOf(facility.liveDinosaurs().all())) {
            List<Side> near = sides.get(dinosaur.level());
            if (near == null || dinosaur.isRemoved()) {
                continue;
            }
            Vec3 from = before.get(dinosaur.getUUID());
            Vec3 at = dinosaur.position();
            if (from != null && !dinosaur.isPassenger() && from.distanceToSqr(at) < STEP * STEP) {
                Vec3 allowed = BarrierLine.hold(from, at, Math.min(dinosaur.getBbWidth() / 2, WIDEST), near);
                if (allowed != at) {
                    if (!dinosaur.level().noBlockCollision(dinosaur, dinosaur.getBoundingBox().move(allowed.subtract(at)).deflate(0.05))) {
                        allowed = new Vec3(from.x, at.y, from.z);
                    }
                    dinosaur.setPos(allowed);
                    dinosaur.setDeltaMovement(0, dinosaur.getDeltaMovement().y, 0);
                    if (dinosaur instanceof Mob mob) {
                        mob.getNavigation().stop();
                    }
                    at = allowed;
                }
            }
            now.put(dinosaur.getUUID(), at);
        }
        before.clear();
        before.putAll(now);
    }

    /** Whether a barrier stands between a dinosaur and its victim. */
    public boolean protects(Entity dinosaur, Entity victim) {
        return dinosaur.level() == victim.level() && sides.getOrDefault(dinosaur.level(), List.of()).stream().anyMatch(side -> side.separates(dinosaur.position(), victim.position()));
    }

    /** For tests: between how many pairs of drones the barrier can be seen. */
    public int links(Level level) {
        return links.getOrDefault(level, 0);
    }
}
