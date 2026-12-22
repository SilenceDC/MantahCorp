package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.tracking.TrackerRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Transmitters in dinosaurs: where they are, where they have been, and an alarm when one falls silent.
 * A control chip transmits too, so a dinosaur with a chip needs no implant.
 */
public final class Tracking {
    public enum Result { IMPLANTED, REMOVED, NOT_A_DINOSAUR, AWAKE, ALREADY_TRACKED, HAS_CHIP, NOT_TRACKED }

    private static final int CHECK_INTERVAL = 40;
    /** Checks in a row without a sign of it, about six seconds. */
    private static final int SILENT_CHECKS = 3;

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Integer> silent = new HashMap<>();

    Tracking(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
        // Chips from before 0.10.0 did not transmit yet.
        data.chips().forEach(chip -> chipImplanted(chip.dinosaurId()));
    }

    public boolean isTracked(UUID dinosaurId) {
        return data.tracker(dinosaurId) != null;
    }

    public Optional<TrackerRecord> tracker(UUID dinosaurId) {
        return Optional.ofNullable(data.tracker(dinosaurId));
    }

    /** Needs a sleeping dinosaur, unless forced. It also registers the dinosaur. */
    public Result implant(Entity dinosaur, boolean force) {
        if (!facility.gateway().isDinosaur(dinosaur) || facility.gateway().read(dinosaur).carcass()) {
            return Result.NOT_A_DINOSAUR;
        }
        if (isTracked(dinosaur.getUUID())) {
            return Result.ALREADY_TRACKED;
        }
        if (!force && !facility.gateway().read(dinosaur).asleep()) {
            return Result.AWAKE;
        }
        facility.register(dinosaur, "");
        data.put(TrackerRecord.fresh(dinosaur.getUUID(), true, data.dinosaur(dinosaur.getUUID()).lastPosition()));
        facility.log(Severity.INFO, "tracker_implanted", nameOf(dinosaur.getUUID()));
        return Result.IMPLANTED;
    }

    public Result remove(Entity dinosaur, boolean force) {
        UUID id = dinosaur.getUUID();
        TrackerRecord tracker = data.tracker(id);
        if (tracker == null) {
            return Result.NOT_TRACKED;
        }
        if (!tracker.implant()) {
            return Result.HAS_CHIP;
        }
        if (!force && !facility.gateway().read(dinosaur).asleep()) {
            return Result.AWAKE;
        }
        if (data.chip(id) == null) {
            stop(id);
        } else {
            data.put(tracker.withImplant(false));
        }
        facility.log(Severity.INFO, "tracker_removed", nameOf(id));
        return Result.REMOVED;
    }

    void chipImplanted(UUID dinosaurId) {
        DinosaurRecord record = data.dinosaur(dinosaurId);
        if (record != null && !isTracked(dinosaurId)) {
            data.put(TrackerRecord.fresh(dinosaurId, false, record.lastPosition()));
        }
    }

    void chipRemoved(UUID dinosaurId) {
        if (tracker(dinosaurId).filter(tracker -> !tracker.implant()).isPresent()) {
            stop(dinosaurId);
        }
    }

    void stop(UUID dinosaurId) {
        silent.remove(dinosaurId);
        data.removeTracker(dinosaurId);
    }

    /** A dinosaur was seen, which happens once a second while it is loaded. */
    void observe(DinosaurRecord dinosaur) {
        TrackerRecord tracker = data.tracker(dinosaur.id());
        if (tracker == null) {
            return;
        }
        silent.remove(dinosaur.id());
        TrackerRecord now = tracker.movedTo(dinosaur.lastPosition());
        if (!tracker.signal()) {
            now = now.withSignal(true);
            facility.log(Severity.INFO, "signal_back", dinosaur.name());
        }
        if (now != tracker) {
            data.put(now);
        }
    }

    void tick(long now) {
        if (now % CHECK_INTERVAL != 0) {
            return;
        }
        for (TrackerRecord tracker : List.copyOf(data.trackers())) {
            DinosaurRecord dinosaur = data.dinosaur(tracker.dinosaurId());
            if (dinosaur == null || !dinosaur.alive() || !tracker.signal()) {
                continue;
            }
            if (facility.liveDinosaurs().find(dinosaur.id()).isPresent() || !shouldBeHere(dinosaur.lastPosition())) {
                silent.remove(dinosaur.id());
            } else if (silent.merge(dinosaur.id(), 1, Integer::sum) >= SILENT_CHECKS) {
                silent.remove(dinosaur.id());
                data.put(tracker.withSignal(false));
                facility.log(Severity.ALERT, "signal_lost", dinosaur.name());
            }
        }
    }

    /**
     * True if everything around the last position is loaded. Far from all players dinosaurs unload with
     * their chunks, which is no reason to worry.
     */
    private boolean shouldBeHere(FacilityPos last) {
        ServerLevel level = facility.levelOf(last.dimension());
        if (level == null) {
            return false;
        }
        ChunkPos middle = new ChunkPos(BlockPos.containing(last.x(), last.y(), last.z()));
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (!level.areEntitiesLoaded(ChunkPos.asLong(middle.x + x, middle.z + z))) {
                    return false;
                }
            }
        }
        return true;
    }

    private String nameOf(UUID dinosaurId) {
        DinosaurRecord record = data.dinosaur(dinosaurId);
        return record == null ? "?" : record.name();
    }
}
