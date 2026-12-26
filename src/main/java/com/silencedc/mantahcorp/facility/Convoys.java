package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.vehicle.Column;
import com.silencedc.mantahcorp.vehicle.ConvoyRecord;
import com.silencedc.mantahcorp.vehicle.ConvoyView;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Cars and robots that travel together. The first car drives to a place by itself, or a person drives it. The others
 * roll exactly where it rolled, so they get through wherever it did. In the end each parks on its own spot.
 */
public final class Convoys {
    public enum Answer { STARTED, EMPTY, NO_VEHICLE, NOT_HERE, TOO_FAR, NO_DRIVER }

    private enum State { GATHERING, ROLLING, PARKING }

    /** Points of the trail are this far apart. */
    private static final double STEP = 0.5;
    private static final int LONGEST_TRAIL = 800;
    private static final int GATHER_AT_MOST = 900;
    private static final int PARK_AT_MOST = 6000;
    private static final int CATCH_UP = 120;
    /** Farther from the trail than this a car looks for its own way back to it. */
    private static final double OFF_TRAIL = 5;
    private static final double LOOK_AHEAD = 4.5;
    private static final double OTHER_FLOOR = 3;
    /** A convoy that drives by itself leaves the robots something to catch up with. */
    private static final double PACE_OF_ROBOTS = 0.75;
    private static final double PATIENCE = 7;
    private static final double LONGEST = 24;
    private static final int LEFT_ALONE = 100;
    private static final int WAKE_INTERVAL = 40;

    private static final class Run {
        final UUID owner;
        final List<UUID> members;
        final UUID lead;
        final String dimension;
        /** Where it goes, or null if somebody drives the first car. */
        @Nullable
        Vec3 goal;
        boolean heightKnown;
        @Nullable
        final Float heading;
        final boolean abreast;
        State state = State.GATHERING;
        long since;
        /** The latest point comes first. */
        final List<Vec3> trail = new ArrayList<>();
        final Map<UUID, Long> askedAt = new HashMap<>();
        List<Column.Place> places = List.of();
        Map<UUID, Vec3> spots = new HashMap<>();
        Map<UUID, Vec3> headings = new HashMap<>();
        Vec3 before;
        double speed;
        int alone;
        boolean started;
        boolean arrived;

        Run(UUID owner, List<UUID> members, UUID lead, String dimension, @Nullable Vec3 goal, @Nullable Float heading, boolean abreast, long now) {
            this.owner = owner;
            this.members = members;
            this.lead = lead;
            this.dimension = dimension;
            this.goal = goal;
            this.heading = heading;
            this.abreast = abreast;
            this.since = now;
        }

        int index(UUID member) {
            return members.indexOf(member);
        }
    }

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Run> runs = new HashMap<>();

    Convoys(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    // --- Putting one together ---

    public List<UUID> members(UUID owner) {
        ConvoyRecord record = data.convoy(owner);
        return record == null ? List.of() : record.members().stream().filter(id -> data.vehicle(id) != null || data.unit(id) != null).toList();
    }

    /** From the front to the back. While it is under way nothing changes. */
    public void arrange(UUID owner, List<UUID> members) {
        if (!runs.containsKey(owner)) {
            data.put(new ConvoyRecord(owner, new LinkedHashSet<>(members).stream().filter(id -> data.vehicle(id) != null || data.unit(id) != null).limit(ConvoyRecord.MOST).toList()));
        }
    }

    public ConvoyView view(ServerPlayer player) {
        List<UUID> members = members(player.getUUID());
        List<ConvoyView.Entry> chosen = members.stream().map(id -> entry(id, player)).toList();
        String dimension = player.level().dimension().location().toString();
        List<ConvoyView.Entry> others = new ArrayList<>();
        data.vehicles().stream().filter(v -> !members.contains(v.id()) && v.position().dimension().equals(dimension)).forEach(v -> others.add(entry(v.id(), player)));
        data.units().stream().filter(u -> !members.contains(u.id()) && u.lastPosition().dimension().equals(dimension)).forEach(u -> others.add(entry(u.id(), player)));
        others.sort(Comparator.comparing((ConvoyView.Entry e) -> !e.vehicle()).thenComparing(ConvoyView.Entry::away));
        Run run = runs.get(player.getUUID());
        return new ConvoyView(chosen, others.subList(0, Math.min(100, others.size())), run == null ? "ready" : run.state.name().toLowerCase(Locale.ROOT));
    }

    private ConvoyView.Entry entry(UUID id, ServerPlayer player) {
        VehicleRecord vehicle = data.vehicle(id);
        if (vehicle != null) {
            return new ConvoyView.Entry(id, vehicle.name(), vehicle.model().translationKey(), true, (int) Math.hypot(vehicle.position().x() - player.getX(), vehicle.position().z() - player.getZ()));
        }
        UnitRecord unit = data.unit(id);
        return new ConvoyView.Entry(id, unit.name(), "entity.mantahcorp." + unit.type().name().toLowerCase(Locale.ROOT), false,
                (int) Math.hypot(unit.lastPosition().x() - player.getX(), unit.lastPosition().z() - player.getZ()));
    }

    // --- Orders ---

    /** Everybody drives there and parks. The heading is where they look then, or null if that does not matter. */
    public Answer drive(ServerPlayer player, double x, @Nullable Double y, double z, @Nullable Float heading, boolean abreast) {
        return start(player, new Vec3(x, y == null ? 0 : y, z), y != null, heading, abreast);
    }

    /** Everybody follows the first car, which a person drives. */
    public Answer follow(ServerPlayer player) {
        return start(player, null, false, null, false);
    }

    private Answer start(ServerPlayer player, @Nullable Vec3 goal, boolean heightKnown, @Nullable Float heading, boolean abreast) {
        UUID owner = player.getUUID();
        List<UUID> members = members(owner);
        if (members.isEmpty()) {
            return Answer.EMPTY;
        }
        UUID lead = members.stream().filter(id -> data.vehicle(id) != null).findFirst().orElse(null);
        if (lead == null) {
            return Answer.NO_VEHICLE;
        }
        String dimension = player.level().dimension().location().toString();
        VehicleRecord record = data.vehicle(lead);
        VehicleEntity car = facility.chauffeur().live(record).orElse(null);
        if (!record.position().dimension().equals(dimension) || car == null && goal == null) {
            return Answer.NOT_HERE;
        }
        if (goal == null && !car.isVehicle()) {
            return Answer.NO_DRIVER;
        }
        if (goal != null && Math.hypot(goal.x - record.position().x(), goal.z - record.position().z()) > Chauffeur.FARTHEST) {
            return Answer.TOO_FAR;
        }
        end(owner, null);
        // Nobody can be in two at once.
        runs.values().stream().filter(run -> run.members.stream().anyMatch(members::contains)).map(run -> run.owner).toList().forEach(other -> end(other, "stopped"));
        members.stream().filter(id -> data.vehicle(id) != null).forEach(id -> facility.chauffeur().halt(id));
        Run run = new Run(owner, List.copyOf(members), lead, dimension, goal, heading, abreast, facility.now());
        run.heightKnown = heightKnown;
        run.places = Column.places(column(run), run.index(lead));
        runs.put(owner, run);
        data.changed(Topic.VEHICLES);
        return Answer.STARTED;
    }

    public boolean stop(UUID owner) {
        return end(owner, "stopped");
    }

    private boolean end(UUID owner, @Nullable String message) {
        Run run = runs.remove(owner);
        if (run == null) {
            return false;
        }
        for (UUID id : run.members) {
            if (data.vehicle(id) != null) {
                facility.chauffeur().halt(id);
                facility.chauffeur().live(data.vehicle(id)).ifPresent(car -> car.setGoal(null));
            }
        }
        robots(run).forEach(robot -> {
            Vec3 spot = run.spots.get(robot.unitId());
            robot.guard(spot == null ? robot.blockPosition() : BlockPos.containing(spot));
        });
        data.changed(Topic.VEHICLES);
        ServerPlayer player = facility.server().getPlayerList().getPlayer(owner);
        if (message != null && player != null) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.convoy." + message));
        }
        return true;
    }

    public Optional<String> state(UUID owner) {
        return Optional.ofNullable(runs.get(owner)).map(run -> run.state.name().toLowerCase(Locale.ROOT));
    }

    /** Somebody took the wheel. In the first car that means: follow me. Any other car is on its own from then on. */
    boolean tookOver(VehicleEntity car) {
        Run run = runOf(car.getUUID());
        if (run == null) {
            return false;
        }
        if (run.lead.equals(car.getUUID())) {
            run.goal = null;
            run.state = State.ROLLING;
            tell(run, "you_lead");
        } else {
            leave(run, car.getUUID());
        }
        car.setGoal(null);
        return true;
    }

    /** Destroyed, packed up, or driven away. */
    void left(UUID member) {
        Run run = runOf(member);
        if (run != null) {
            if (run.lead.equals(member)) {
                end(run.owner, "stopped");
            } else {
                leave(run, member);
            }
        }
    }

    private void leave(Run run, UUID member) {
        List<UUID> rest = new ArrayList<>(run.members);
        rest.remove(member);
        Run smaller = new Run(run.owner, List.copyOf(rest), run.lead, run.dimension, run.goal, run.heading, run.abreast, run.since);
        smaller.heightKnown = run.heightKnown;
        smaller.state = run.state;
        smaller.trail.addAll(run.trail);
        smaller.before = run.before;
        smaller.started = run.started;
        smaller.arrived = run.arrived;
        smaller.spots = run.spots;
        smaller.headings = run.headings;
        smaller.places = Column.places(column(smaller), smaller.index(run.lead));
        runs.put(run.owner, smaller);
        if (run.started && run.goal != null && run.state == State.ROLLING) {
            facility.chauffeur().listen(run.lead, message -> leadStopped(run.owner, message));
        }
    }

    @Nullable
    private Run runOf(UUID member) {
        return runs.values().stream().filter(run -> run.members.contains(member)).findFirst().orElse(null);
    }

    public boolean isMember(UUID unit) {
        return !runs.isEmpty() && runOf(unit) != null;
    }

    private void tell(Run run, String key) {
        ServerPlayer player = facility.server().getPlayerList().getPlayer(run.owner);
        if (player != null) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.convoy." + key));
        }
    }

    // --- Where everybody belongs ---

    private List<Column.Member> column(Run run) {
        return run.members.stream().map(id -> {
            VehicleRecord vehicle = data.vehicle(id);
            UnitRecord unit = data.unit(id);
            if (vehicle != null) {
                return new Column.Member(vehicle.model().length(), false);
            }
            UnitType type = unit == null ? UnitType.BRAD : unit.type();
            return new Column.Member(type == UnitType.TRANSPORTER ? 6 : 1, type != UnitType.TRANSPORTER);
        }).toList();
    }

    private List<SecurityRobot> robots(Run run) {
        return facility.security().units().stream().filter(unit -> unit instanceof SecurityRobot && run.members.contains(unit.unitId())).map(SecurityRobot.class::cast).toList();
    }

    /**
     * What a robot has to keep up with.
     *
     * @param spot  where it has to be right now, on the ground
     * @param ahead where the convoy goes there
     * @param speed of the convoy in blocks a tick, or 0 while it lines up or parks
     */
    public record Escort(Vec3 spot, Vec3 ahead, double speed) {}

    public Optional<Escort> escort(SecurityRobot robot) {
        return spotFor(robot).map(spot -> {
            Run run = runOf(robot.unitId());
            Vec3 ahead = run.headings.getOrDefault(robot.unitId(), Vec3.ZERO);
            return new Escort(spot, ahead, run.state == State.ROLLING && ahead != Vec3.ZERO ? run.speed : 0);
        });
    }

    /** Where a robot has to be right now, on the ground. */
    public Optional<Vec3> spotFor(SecurityRobot robot) {
        Run run = runs.isEmpty() ? null : runOf(robot.unitId());
        if (run == null || !robot.level().dimension().location().toString().equals(run.dimension)) {
            return Optional.empty();
        }
        return Optional.ofNullable(run.spots.get(robot.unitId()));
    }

    /** On the trail, so far behind the first car. In front of it, straight ahead. */
    @Nullable
    private static Vec3 on(Run run, VehicleEntity lead, Column.Place place) {
        Vec3 at;
        Vec3 ahead;
        if (place.behind() < 0) {
            ahead = Column.ahead(lead.getYRot());
            at = lead.position().add(ahead.scale(-place.behind()));
        } else {
            if (run.trail.isEmpty()) {
                return null;
            }
            int index = Math.min(run.trail.size() - 1, (int) Math.round(place.behind() / STEP));
            at = run.trail.get(index);
            Vec3 next = run.trail.get(Math.max(0, index - 2));
            ahead = next.distanceTo(at) < 0.1 ? Column.ahead(lead.getYRot()) : next.subtract(at).multiply(1, 0, 1).normalize();
        }
        return at.add(new Vec3(ahead.z, 0, -ahead.x).scale(place.side()));
    }

    /** Beside its vehicle if there is room, or else between that and the next. */
    @Nullable
    private static Vec3 beside(Run run, ServerLevel level, VehicleEntity lead, Column.Place place) {
        if (place.side() == 0) {
            return on(run, lead, place);
        }
        Vec3 spot = on(run, lead, place);
        if (spot == null) {
            return null;
        }
        Vec3 line = on(run, lead, new Column.Place(place.behind(), 0, 0));
        Vec3 floor = floor(level, spot);
        if (line != null && floor != null && Math.abs(floor.y - line.y) < 2 && level.clip(new ClipContext(line.add(0, 1.3, 0), floor.add(0, 1.3, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS) {
            return floor;
        }
        return on(run, lead, new Column.Place(place.narrow(), Math.signum(place.side()) * 0.6, 0));
    }

    /** The floor closest to a height, with room above. */
    @Nullable
    private static Vec3 floor(ServerLevel level, Vec3 near) {
        for (int step = 0; step <= 8; step++) {
            BlockPos pos = BlockPos.containing(near.x, near.y + (step % 2 == 0 ? -step / 2 : (step + 1) / 2) + 0.1, near.z);
            if (level.isLoaded(pos) && level.getFluidState(pos).isEmpty() && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                    && level.noBlockCollision(null, new AABB(near.x - 0.9, pos.getY() + 0.05, near.z - 0.9, near.x + 0.9, pos.getY() + 1.9, near.z + 0.9))) {
                return new Vec3(near.x, pos.getY(), near.z);
            }
        }
        return null;
    }

    // --- Rolling ---

    void tick(long now) {
        for (Run run : List.copyOf(runs.values())) {
            ServerLevel level = facility.levelOf(run.dimension);
            VehicleRecord record = data.vehicle(run.lead);
            if (level == null || record == null) {
                end(run.owner, "stopped");
                continue;
            }
            VehicleEntity lead = facility.chauffeur().live(record).orElse(null);
            if (lead == null) {
                if (now % 20 == 0) {
                    facility.wayFinder().wake(level, BlockPos.containing(record.position().x(), record.position().y(), record.position().z()));
                }
                if (now - run.since > PARK_AT_MOST) {
                    end(run.owner, "stopped");
                }
                continue;
            }
            if (now % WAKE_INTERVAL == 0) {
                // Nobody may stay behind because no person is near.
                facility.wayFinder().accompany(lead);
                robots(run).forEach(facility.wayFinder()::accompany);
            }
            follow(run, level, lead);
            switch (run.state) {
                case GATHERING -> gather(run, level, lead, now);
                case ROLLING -> roll(run, level, lead, now);
                case PARKING -> park(run, now);
            }
        }
    }

    /** Remembers where the first car was. */
    private void follow(Run run, ServerLevel level, VehicleEntity lead) {
        if (run.trail.isEmpty()) {
            seed(run, level, lead);
        }
        double moved = run.before == null ? 0 : lead.position().subtract(run.before).horizontalDistance();
        run.speed = Mth.lerp(0.3, run.speed, moved);
        run.before = lead.position();
        Vec3 last = run.trail.getFirst();
        double away = lead.position().subtract(last).horizontalDistance();
        for (int i = 1; i * STEP <= away && i < 20; i++) {
            run.trail.addFirst(last.lerp(lead.position(), i * STEP / away));
        }
        while (run.trail.size() > LONGEST_TRAIL) {
            run.trail.removeLast();
        }
    }

    /** At first they line up straight behind it, as far as there is room. */
    private static void seed(Run run, ServerLevel level, VehicleEntity lead) {
        run.trail.add(lead.position());
        Vec3 back = Column.ahead(lead.getYRot()).scale(-STEP);
        double longest = run.places.stream().mapToDouble(Column.Place::behind).max().orElse(0) + 6;
        Vec3 at = lead.position();
        for (double far = 0; far < longest; far += STEP) {
            Vec3 floor = floor(level, at.add(back));
            if (floor == null || Math.abs(floor.y - at.y) > 1.1) {
                break;
            }
            at = floor;
            run.trail.add(at);
        }
    }

    private void gather(Run run, ServerLevel level, VehicleEntity lead, long now) {
        lead.hold();
        double worst = others(run, level, lead, now, false);
        if (worst > PATIENCE && now - run.since < GATHER_AT_MOST) {
            return;
        }
        run.state = State.ROLLING;
        run.since = now;
        data.changed(Topic.VEHICLES);
        if (run.goal != null) {
            run.started = true;
            Vec3 goal = run.goal;
            facility.chauffeur().send(run.lead, run.dimension, goal.x, run.heightKnown ? goal.y : null, goal.z, run.heading, message -> leadStopped(run.owner, message));
        }
    }

    private void leadStopped(UUID owner, String message) {
        Run run = runs.get(owner);
        if (run == null || run.goal == null || run.state != State.ROLLING) {
            return;
        }
        if (message.equals("arrived")) {
            run.arrived = true;
        } else {
            end(owner, message.equals("no_way") ? "no_way" : "stuck");
        }
    }

    private void roll(Run run, ServerLevel level, VehicleEntity lead, long now) {
        if (run.goal != null && (run.arrived || facility.chauffeur().isRiding(run.lead) || facility.elevators().isCarrying(lead))) {
            // At the goal, or into an elevator, which takes them one after the other. From here each finds its own spot.
            startParking(run, level, lead, now);
            return;
        }
        if (run.goal == null) {
            run.alone = lead.isVehicle() ? 0 : run.alone + 1;
            if (run.alone > LEFT_ALONE) {
                end(run.owner, "parked");
                return;
            }
        }
        double worst = others(run, level, lead, now, true);
        if (run.goal != null) {
            double most = robots(run).stream().mapToDouble(SecurityRobot::sprintPace).min().orElse(9) * PACE_OF_ROBOTS;
            facility.chauffeur().limit(run.lead, most, Mth.clamp(1.3 - Math.max(0, worst - PATIENCE) / (LONGEST - PATIENCE) * 1.3, 0, 1));
        }
    }

    /** Leads the others along the trail. Returns how far the last one is from where it should be. */
    private double others(Run run, ServerLevel level, VehicleEntity lead, long now, boolean rolling) {
        double worst = 0;
        for (int i = 0; i < run.members.size(); i++) {
            UUID id = run.members.get(i);
            if (id.equals(run.lead)) {
                continue;
            }
            Column.Place place = run.places.get(i);
            Vec3 spot = beside(run, level, lead, place);
            if (spot == null) {
                continue;
            }
            VehicleRecord record = data.vehicle(id);
            if (record == null) {
                run.spots.put(id, spot);
                Vec3 next = on(run, lead, new Column.Place(place.behind() - 1, 0, 0));
                Vec3 here = on(run, lead, new Column.Place(place.behind(), 0, 0));
                Vec3 way = next == null || here == null ? Vec3.ZERO : next.subtract(here).multiply(1, 0, 1);
                run.headings.put(id, way.lengthSqr() < 0.01 ? Column.ahead(lead.getYRot()) : way.normalize());
                SecurityRobot robot = robots(run).stream().filter(r -> r.unitId().equals(id)).findFirst().orElse(null);
                if (robot != null) {
                    if (robot.order() == UnitOrder.STANDBY || robot.order() == UnitOrder.CHARGE && robot.batteryLevel() > 0.5F) {
                        robot.guard(robot.blockPosition());
                    }
                    // Whoever has to charge comes later. The others wait, but not for ever.
                    if (robot.level() == level && robot.batteryLevel() > 0.15F) {
                        worst = Math.max(worst, Math.max(0, robot.position().subtract(spot).horizontalDistance() - (robot instanceof DroneEntity ? 6 : 2)));
                    }
                }
                continue;
            }
            worst = Math.max(worst, car(run, id, record, spot, place.behind(), now, rolling));
        }
        return worst;
    }

    private double car(Run run, UUID id, VehicleRecord record, Vec3 spot, double behind, long now, boolean rolling) {
        VehicleEntity car = facility.chauffeur().live(record).orElse(null);
        boolean onItsOwn = facility.chauffeur().isUnderWay(id);
        int nearest = 0;
        double away = Double.MAX_VALUE;
        for (int i = 0; car != null && i < run.trail.size(); i++) {
            double distance = run.trail.get(i).distanceTo(car.position());
            if (distance < away) {
                away = distance;
                nearest = i;
            }
        }
        if (car == null || away > (onItsOwn ? 2 : OFF_TRAIL)) {
            if (!onItsOwn && now - run.askedAt.getOrDefault(id, -(long) CATCH_UP) >= CATCH_UP) {
                run.askedAt.put(id, now);
                facility.chauffeur().send(id, run.dimension, spot.x, spot.y, spot.z, null, message -> { });
            }
            return car == null ? LONGEST : car.position().subtract(spot).horizontalDistance();
        }
        if (onItsOwn) {
            facility.chauffeur().halt(id); // Back on the trail.
        }
        if (car.goal().isEmpty()) {
            car.setGoal(BlockPos.containing(run.goal == null ? spot : run.goal));
        }
        double late = nearest * STEP - behind;
        if (late < 0.4 && !rolling || late < -0.5) {
            car.hold();
            return Math.max(0, late);
        }
        Vec3 aim = run.trail.get(Math.max(0, nearest - (int) (LOOK_AHEAD / STEP)));
        if (Math.abs(aim.y - car.getY()) > OTHER_FLOOR) {
            // The first car went to another floor. There is an elevator in between, and each has to take it by itself.
            run.askedAt.put(id, now);
            facility.chauffeur().send(id, run.dimension, spot.x, spot.y, spot.z, null, message -> { });
            return Math.max(0, late);
        }
        double pace = Mth.clamp(run.speed + late * 0.05, 0, car.model().motor().top());
        if (pace < 0.02) {
            car.hold();
        } else {
            car.steerTo(aim, pace);
        }
        return Math.max(0, late);
    }

    // --- Parking ---

    private void startParking(Run run, ServerLevel level, VehicleEntity lead, long now) {
        boolean arrived = run.arrived;
        facility.chauffeur().limit(run.lead, 9, 1);
        Vec3 goal = arrived ? lead.position() : new Vec3(run.goal.x, run.heightKnown ? run.goal.y : lead.getY(), run.goal.z);
        float yaw = run.heading != null ? run.heading : lead.getYRot();
        List<Vec3> spots = Column.parking(goal, yaw, column(run), run.index(run.lead), run.abreast);
        run.state = State.PARKING;
        run.since = now;
        data.changed(Topic.VEHICLES);
        for (int i = 0; i < run.members.size(); i++) {
            UUID id = run.members.get(i);
            Vec3 spot = floor(level, spots.get(i));
            for (int lane = 1; spot == null && lane <= 2; lane++) {
                Vec3 side = Column.ahead(yaw + 90).scale(Column.LANE);
                spot = floor(level, spots.get(i).add(side.scale(lane)));
                spot = spot == null ? floor(level, spots.get(i).subtract(side.scale(lane))) : spot;
            }
            Vec3 to = spot == null ? goal : spot;
            if (data.vehicle(id) == null) {
                run.spots.put(id, to);
            } else if (!id.equals(run.lead)) { // That one is there, or on its way already.
                facility.chauffeur().halt(id);
                facility.chauffeur().send(id, run.dimension, to.x, to.y, to.z, yaw, message -> { });
            }
        }
    }

    private void park(Run run, long now) {
        boolean busy = run.members.stream().anyMatch(id -> data.vehicle(id) != null && facility.chauffeur().isUnderWay(id));
        boolean robots = robots(run).stream().anyMatch(robot -> robot.batteryLevel() > 0.15F && robot.position().subtract(run.spots.getOrDefault(robot.unitId(), robot.position())).horizontalDistance() > 4);
        if (!busy && (!robots || now - run.since > 600) || now - run.since > PARK_AT_MOST) {
            end(run.owner, "arrived");
        }
    }

    /** For tests and for looking into a problem. */
    public String describe(UUID owner) {
        Run run = runs.get(owner);
        if (run == null) {
            return "[no convoy]";
        }
        StringBuilder text = new StringBuilder("[" + run.state + ", trail " + run.trail.size() + ", speed %.2f".formatted(run.speed));
        for (UUID id : run.members) {
            VehicleRecord car = data.vehicle(id);
            Entity entity = car != null ? facility.chauffeur().live(car).orElse(null) : robots(run).stream().filter(r -> r.unitId().equals(id)).findFirst().orElse(null);
            text.append(", ").append(car != null ? car.name() : data.unit(id) == null ? "?" : data.unit(id).name()).append(entity == null ? " away" : " %.0f/%.0f/%.0f".formatted(entity.getX(), entity.getY(), entity.getZ()))
                    .append(car == null ? "" : facility.chauffeur().describe(id));
        }
        return text.append("]").toString();
    }
}
