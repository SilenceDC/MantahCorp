package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * All charging stations. A unit claims one before setting off, so two never race for the same pad,
 * and frees it when it leaves. Claims are saved.
 */
public final class Stations {
    private final FacilityData data;

    Stations(FacilityData data) {
        this.data = data;
    }

    public List<StationRecord> all() {
        return Collections.unmodifiableList(data.stations());
    }

    public void add(UnitType type, Level level, BlockPos pos) {
        remove(level, pos);
        data.stations().add(new StationRecord(type, dimension(level), pos.getX(), pos.getY(), pos.getZ(), Optional.empty()));
        data.changed(Topic.UNITS);
    }

    public void remove(Level level, BlockPos pos) {
        if (data.stations().removeIf(s -> s.isAt(dimension(level), pos.getX(), pos.getY(), pos.getZ()))) {
            data.changed(Topic.UNITS);
        }
    }

    /** The station this unit already holds, or else the nearest free one of its type in its dimension. */
    public Optional<BlockPos> claim(SecurityUnit unit) {
        FacilityPos here = unit.unitPosition();
        StationRecord best = null;
        for (StationRecord station : data.stations()) {
            if (station.type() != unit.unitType() || !station.dimension().equals(here.dimension())) {
                continue;
            }
            if (station.user().filter(unit.unitId()::equals).isPresent()) {
                return Optional.of(new BlockPos(station.x(), station.y(), station.z()));
            }
            // A user that no longer exists cannot come back for its claim.
            boolean free = station.user().isEmpty() || data.unit(station.user().get()) == null;
            if (free && (best == null || here.distanceSquared(station.center()) < here.distanceSquared(best.center()))) {
                best = station;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        replace(best, best.usedBy(Optional.of(unit.unitId())));
        return Optional.of(new BlockPos(best.x(), best.y(), best.z()));
    }

    public void release(UUID unitId) {
        for (StationRecord station : List.copyOf(data.stations())) {
            if (station.user().filter(unitId::equals).isPresent()) {
                replace(station, station.usedBy(Optional.empty()));
            }
        }
    }

    private void replace(StationRecord old, StationRecord now) {
        data.stations().set(data.stations().indexOf(old), now);
        data.changed(Topic.UNITS);
    }

    private static String dimension(Level level) {
        return level.dimension().location().toString();
    }
}
