package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.containment.ContainmentMonitor;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.security.ResponsePlan;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Samples registered dinosaurs and reports escapes and returns. Each is sampled once a second, on a
 * tick chosen by its number, so the work is spread evenly. Unloaded dinosaurs cost nothing.
 */
final class DinosaurTracker {
    static final int SAMPLE_INTERVAL = 20;
    /** Smaller movements are not worth a save or a tablet update. */
    private static final double MIN_MOVE_SQUARED = 1.0;

    private final Facility facility;
    private final Map<UUID, ContainmentMonitor> monitors = new HashMap<>();

    DinosaurTracker(Facility facility) {
        this.facility = facility;
    }

    void tick(long now) {
        for (DinosaurRecord record : List.copyOf(facility.data().dinosaurs())) {
            if (record.alive() && (now + record.number()) % SAMPLE_INTERVAL == 0) {
                facility.liveDinosaurs().find(record.id()).ifPresent(entity -> sample(record, entity, now));
            }
        }
    }

    /** Forgets boundary history, after the dinosaur or its area changed. */
    void reset(UUID dinosaurId) {
        monitors.remove(dinosaurId);
    }

    private void sample(DinosaurRecord old, Entity entity, long now) {
        DinosaurReading reading = facility.gateway().read(entity);
        DinosaurRecord record = old.observed(reading, now);
        if (worthRecording(old, record)) {
            facility.data().put(record);
        }
        if (!record.alive()) {
            facility.dinosaurDied(record);
            return;
        }
        facility.security().updatePosition(record.id(), record.lastPosition());
        checkContainment(record, reading, now);
    }

    private void checkContainment(DinosaurRecord record, DinosaurReading reading, long now) {
        ContainmentArea area = record.areaId().map(facility.data()::area).orElse(null);
        // A dinosaur that acts on orders may go anywhere. Once released, it is watched again.
        if (area == null || facility.mindControl().isCommanded(record.id())) {
            return;
        }
        boolean knownEscaped = facility.security().incident(record.id()).isPresent();
        ContainmentMonitor monitor = monitors.computeIfAbsent(record.id(), id -> new ContainmentMonitor(knownEscaped));
        switch (monitor.sample(area.contains(record.lastPosition()))) {
            case ESCAPED -> facility.security().reportEscape(record.id(), record.lastPosition(),
                    ResponsePlan.forSize(reading.width(), reading.height()), now);
            case RETURNED -> {
                if (facility.security().close(record.id())) {
                    facility.log(Severity.INFO, "secured", record.name(), area.name());
                }
            }
            case NONE -> { }
        }
    }

    private static boolean worthRecording(DinosaurRecord old, DinosaurRecord now) {
        return old.lastPosition().distanceSquared(now.lastPosition()) >= MIN_MOVE_SQUARED
                || old.health() != now.health()
                || old.growthPercent() != now.growthPercent()
                || old.asleep() != now.asleep()
                || old.alive() != now.alive()
                || now.lastSeen() - old.lastSeen() >= 1200;
    }
}
