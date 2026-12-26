package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.security.ResponsePlan;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

/** Orders by hand: bring one dinosaur to a place, or put it to sleep. The security network finds the units. */
public final class Errands {
    public enum Result { ORDERED, NOT_LOADED, NO_GROUND, OTHER_DIMENSION, NO_UNITS, NO_TRANSPORTER, ALREADY_ASLEEP }

    /** Three drones can close a ring around a dinosaur. */
    private static final int SMALLEST_RING = 3;

    private final Facility facility;

    Errands(Facility facility) {
        this.facility = facility;
    }

    /** Drones surround the dinosaur and bring it. A sleeping one is carried by a transporter. */
    public Result bring(UUID dinosaurId, FacilityPos to) {
        Entity dinosaur = facility.liveDinosaurs().find(dinosaurId).orElse(null);
        DinosaurRecord record = facility.data().dinosaur(dinosaurId);
        if (dinosaur == null || record == null || !record.alive()) {
            return Result.NOT_LOADED;
        }
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (!reading.position().dimension().equals(to.dimension())) {
            return Result.OTHER_DIMENSION;
        }
        prepare(dinosaurId);
        int drones = facility.security().available(UnitType.DRONE, to.dimension());
        ResponsePlan plan;
        if (reading.asleep()) {
            if (facility.security().available(UnitType.TRANSPORTER, to.dimension()) == 0) {
                return Result.NO_TRANSPORTER;
            }
            // In case it wakes up on the way.
            plan = new ResponsePlan(0, drones >= SMALLEST_RING ? 0 : 1, drones >= SMALLEST_RING ? Math.min(drones, ResponsePlan.FORMATION_SIZE) : 0);
        } else if (drones >= SMALLEST_RING) {
            plan = new ResponsePlan(0, 0, Math.min(drones, ResponsePlan.FORMATION_SIZE));
        } else if (facility.security().available(UnitType.BRAD_X, to.dimension()) > 0) {
            plan = new ResponsePlan(0, 1, 0);
        } else {
            return Result.NO_UNITS;
        }
        facility.security().requestErrand(dinosaurId, reading.position(), plan, facility.now(), reading.asleep(), Optional.of(to));
        return Result.ORDERED;
    }

    /** A B.R.A.D.-X uses its EMP. If none is free, a drone does it with gas. */
    public Result sedate(UUID dinosaurId) {
        Entity dinosaur = facility.liveDinosaurs().find(dinosaurId).orElse(null);
        DinosaurRecord record = facility.data().dinosaur(dinosaurId);
        if (dinosaur == null || record == null || !record.alive()) {
            return Result.NOT_LOADED;
        }
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.asleep()) {
            return Result.ALREADY_ASLEEP;
        }
        prepare(dinosaurId);
        String dimension = reading.position().dimension();
        ResponsePlan plan;
        if (facility.security().available(UnitType.BRAD_X, dimension) > 0) {
            plan = new ResponsePlan(0, 1, 0);
        } else if (facility.security().available(UnitType.DRONE, dimension) > 0) {
            plan = new ResponsePlan(0, 0, 1);
        } else {
            return Result.NO_UNITS;
        }
        facility.security().requestErrand(dinosaurId, reading.position(), plan, facility.now(), false, Optional.empty());
        return Result.ORDERED;
    }

    /** A new order replaces the old one, and also what a control chip was told to do. */
    private void prepare(UUID dinosaurId) {
        if (facility.mindControl().isCommanded(dinosaurId)) {
            facility.mindControl().release(dinosaurId);
        }
        facility.security().close(dinosaurId);
        facility.forgetBoundary(dinosaurId);
    }

    /** Somebody pointed at a level of a map. The floor there, or the closest one within a few blocks. */
    public Optional<Vec3> floor(ServerLevel level, int x, int y, int z) {
        if (level.isOutsideBuildHeight(y) || !level.isLoaded(new BlockPos(x, y, z))) {
            return Optional.empty();
        }
        return BlockPos.betweenClosedStream(x - 2, y - 3, z - 2, x + 2, y + 3, z + 2).filter(pos -> !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                        && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty())
                .map(BlockPos::immutable).min(Comparator.comparingDouble(pos -> pos.distSqr(new BlockPos(x, y, z)))).map(Vec3::atBottomCenterOf);
    }

    /** Somebody pointed at a map, which has no height. In a dome that means its floor, not its roof. */
    public Optional<Vec3> ground(ServerLevel level, int x, int z) {
        BlockPos column = new BlockPos(x, level.getMinBuildHeight(), z);
        if (!level.isLoaded(column)) {
            return Optional.empty();
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int wanted = facility.domes().all().stream().filter(dome -> dome.isIn(level) && dome.stands()
                        && dome.contains(new Vec3(x + 0.5, dome.center().getY(), z + 0.5), 0))
                .map(dome -> dome.center().getY()).findFirst().orElse(surface);
        BlockPos best = null;
        for (BlockPos pos : BlockPos.betweenClosed(x, Math.max(level.getMinBuildHeight() + 1, wanted - 16), z, x, wanted + 16, z)) {
            boolean floor = !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                    && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
            if (floor && (best == null || Math.abs(pos.getY() - wanted) < Math.abs(best.getY() - wanted))) {
                best = pos.immutable();
            }
        }
        return Optional.ofNullable(best).map(Vec3::atBottomCenterOf);
    }
}
