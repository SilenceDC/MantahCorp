package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Units that walk around inside a dome or paddock without a route. They look for dinosaurs that do not belong there,
 * and for some that are hurt. Several in one area spread out, because each goes where nobody was lately.
 */
public final class Inspections {
    private static final int REPORT_AGAIN = 6000;
    private static final float UNHURT = 0.9F;
    private static final int REMEMBERED = 12;
    private static final int TRIES = 10;
    private static final double FROM_THE_WALL = 3;
    private static final float ENOUGH_BATTERY = 0.25F;

    private record Report(UUID area, UUID dinosaur, boolean hurt) {}

    private final Facility facility;
    private final Map<Report, Long> reports = new HashMap<>();
    /** Where somebody was, or is going, in each area. The latest is last. */
    private final Map<UUID, Deque<Vec3>> visited = new HashMap<>();

    Inspections(Facility facility) {
        this.facility = facility;
    }

    // --- Who does it ---

    public List<SecurityUnit> inspectors(UUID area) {
        return facility.security().units().stream().filter(unit -> unit.inspects().filter(area::equals).isPresent()).toList();
    }

    /** Sends the closest B.R.A.D. that has nothing better to do, or else a B.R.A.D.-X. */
    public Optional<SecurityUnit> add(UUID areaId) {
        ContainmentArea area = facility.data().area(areaId);
        if (area == null) {
            return Optional.empty();
        }
        Vec3 middle = area.box().getCenter();
        FacilityPos place = new FacilityPos(area.dimension(), middle.x, middle.y, middle.z);
        return facility.security().units().stream().filter(unit -> isFree(unit, area))
                .min(Comparator.comparing(SecurityUnit::unitType).thenComparingDouble(unit -> unit.unitPosition().distanceSquared(place)))
                .filter(unit -> unit.inspect(areaId));
    }

    private boolean isFree(SecurityUnit unit, ContainmentArea area) {
        return (unit.unitType() == UnitType.BRAD || unit.unitType() == UnitType.BRAD_X) && unit.isOperational() && unit.inspects().isEmpty()
                && unit.patrolRoute().isEmpty() && unit.batteryLevel() > ENOUGH_BATTERY && unit.unitPosition().dimension().equals(area.dimension())
                && facility.security().assignmentOf(unit.unitId()).isEmpty();
    }

    /** Sends one of them back to where it stood before. */
    public Optional<SecurityUnit> remove(UUID area) {
        return inspectors(area).stream().max(Comparator.comparing(SecurityUnit::unitType)).filter(unit -> unit.order(UnitOrder.STAY, null));
    }

    // --- Where ---

    /** A place in the area far from where anybody was lately. Empty if none was found, or the area is not loaded. */
    public Optional<Vec3> next(SecurityRobot unit, UUID areaId) {
        ContainmentArea area = facility.data().area(areaId);
        if (area == null || !(unit.level() instanceof ServerLevel level) || !area.dimension().equals(level.dimension().location().toString())) {
            return Optional.empty();
        }
        Deque<Vec3> known = visited.computeIfAbsent(areaId, id -> new ArrayDeque<>());
        Vec3 best = null;
        double farthest = -1;
        for (int i = 0; i < TRIES; i++) {
            Vec3 place = place(level, area, unit.getRandom());
            if (place == null) {
                continue;
            }
            double away = known.stream().mapToDouble(place::distanceTo).min().orElse(Double.MAX_VALUE);
            if (away > farthest) {
                farthest = away;
                best = place;
            }
        }
        if (best == null && !level.isLoaded(BlockPos.containing(area.box().getCenter()))) {
            // Too far away to see. On the way there it gets loaded.
            Vec3 middle = area.box().getCenter();
            best = new Vec3(middle.x, facility.areas().domeOf(areaId).map(dome -> dome.center().getY()).orElse(unit.getBlockY()), middle.z);
        }
        if (best != null) {
            known.addLast(best);
            if (known.size() > REMEMBERED) {
                known.removeFirst();
            }
        }
        return Optional.ofNullable(best);
    }

    private Vec3 place(ServerLevel level, ContainmentArea area, RandomSource random) {
        double x = between(random, area.minX(), area.maxX());
        double z = between(random, area.minZ(), area.maxZ());
        BlockPos column = BlockPos.containing(x, area.minY(), z);
        if (!level.isLoaded(column)) {
            return null;
        }
        // In a dome its floor, and otherwise the ground.
        Vec3 ground = facility.errands().ground(level, column.getX(), column.getZ()).orElse(null);
        if (ground == null || !facility.areas().contains(area, new FacilityPos(area.dimension(), ground.x, ground.y, ground.z))) {
            ground = floor(level, area, column); // An area below the ground, or a hall.
        }
        if (ground == null) {
            return null;
        }
        BlockPos pos = BlockPos.containing(ground);
        boolean dry = level.getFluidState(pos).isEmpty() && level.getFluidState(pos.below()).isEmpty();
        boolean room = level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
        return dry && room && facility.areas().contains(area, new FacilityPos(area.dimension(), ground.x, ground.y, ground.z)) ? ground : null;
    }

    private static Vec3 floor(ServerLevel level, ContainmentArea area, BlockPos column) {
        for (BlockPos pos : BlockPos.betweenClosed(column, column.atY(area.maxY()))) {
            if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
                return Vec3.atBottomCenterOf(pos);
            }
        }
        return null;
    }

    private static double between(RandomSource random, int low, int high) {
        double margin = Math.min(FROM_THE_WALL, (high - low) / 4.0);
        return low + margin + random.nextDouble() * (high - low + 1 - 2 * margin);
    }

    // --- What they see ---

    /** The unit sees this dinosaur. Whatever is wrong is reported once in a while, not again and again. */
    public void look(SecurityRobot unit, UUID areaId, Entity dinosaur) {
        ContainmentArea area = facility.data().area(areaId);
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (area == null || reading.carcass() || !facility.areas().contains(area, reading.position()) || dinosaur.getVehicle() instanceof TransporterEntity) {
            return;
        }
        DinosaurRecord record = facility.data().dinosaur(dinosaur.getUUID());
        if (record == null) {
            report(unit, area, dinosaur, false, "inspect_unregistered", reading.speciesName(), area.name());
        } else if (!belongs(record, reading) && !facility.mindControl().isCommanded(record.id()) && facility.security().incident(record.id()).isEmpty()) {
            report(unit, area, dinosaur, false, "inspect_stranger", record.name(), area.name());
        }
        if (reading.health() < reading.maxHealth() * UNHURT) {
            boolean inCare = record != null && facility.medical().caseOf(record.id()).filter(MedicalCase::isActive).isPresent();
            String health = Integer.toString(Math.round(100 * reading.health() / reading.maxHealth()));
            if (!inCare && report(unit, area, dinosaur, true, "inspect_hurt", record == null ? reading.speciesName() : record.name(), health, area.name())
                    && record != null && facility.data().automaticMedicine()) {
                facility.medical().dispatch(record.id(), facility.nameOf(unit));
            }
        }
    }

    /** Areas may lie in each other, so this need not be the one that is inspected. */
    private boolean belongs(DinosaurRecord record, DinosaurReading reading) {
        return facility.areaOf(record).filter(home -> facility.areas().contains(home, reading.position())).isPresent();
    }

    private boolean report(SecurityRobot unit, ContainmentArea area, Entity dinosaur, boolean hurt, String key, String... details) {
        long now = facility.now();
        reports.values().removeIf(time -> now - time >= REPORT_AGAIN || now < time);
        if (reports.putIfAbsent(new Report(area.id(), dinosaur.getUUID(), hurt), now) != null) {
            return false;
        }
        facility.warnAbout(unit, key, details);
        return true;
    }

    void forget(UUID area) {
        visited.remove(area);
    }
}
