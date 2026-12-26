package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.AreaResponse;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.containment.ContainmentMonitor;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.medical.MedicalCase.Stage;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.Incident.Care;
import com.silencedc.mantahcorp.security.ResponsePlan;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Samples registered dinosaurs and reports escapes and returns. Each is sampled once a second, on a
 * tick chosen by its number, so the work is spread evenly. Unloaded dinosaurs cost nothing.
 */
final class DinosaurTracker {
    static final int SAMPLE_INTERVAL = 20;
    private static final int KEEP_ASLEEP = 100;
    /** Smaller movements are not worth a save or a tablet update. */
    private static final double MIN_MOVE_SQUARED = 1.0;

    private final Facility facility;
    private final Map<UUID, ContainmentMonitor> monitors = new HashMap<>();
    /** On their way to a new home by order, which is no escape. */
    private final Set<UUID> transfers = new HashSet<>();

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

    void transfer(UUID dinosaurId, boolean wanted) {
        if (wanted) {
            transfers.add(dinosaurId);
        } else {
            transfers.remove(dinosaurId);
        }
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
        facility.tracking().observe(record);
        facility.medical().observe(record, entity);
        facility.security().updatePosition(record.id(), record.lastPosition());
        checkContainment(record, reading, entity, now);
    }

    private void checkContainment(DinosaurRecord record, DinosaurReading reading, Entity entity, long now) {
        ContainmentArea area = facility.areaOf(record).orElse(null);
        Incident care = facility.security().incident(record.id()).filter(i -> i.care().isPresent()).orElse(null);
        if (care != null) {
            followCare(care, record, reading, entity, area);
            return;
        }
        Incident errand = facility.security().incident(record.id()).filter(Incident::errand).orElse(null);
        if (errand != null) {
            followErrand(errand, record, reading, entity, area);
            return;
        }
        // A dinosaur that acts on orders may go anywhere. Once released, it is watched again.
        if (area == null || facility.mindControl().isCommanded(record.id())) {
            return;
        }
        if (entity.getVehicle() instanceof TransporterEntity) {
            // On its way. It is judged again once it has been put down.
            facility.security().setTransport(record.id(), true, true, !isDocked(entity));
            reset(record.id());
            return;
        }
        // With a collar it may go farther than its area.
        boolean inside = facility.areas().contains(area, record.lastPosition()) || facility.collars().covers(record.id(), record.lastPosition());
        if (record.away()) {
            // Somebody had it brought out. Once it is back it is watched again.
            if (!inside && !transfers.contains(record.id())) {
                return;
            }
            facility.data().put(record.withAway(false));
        }
        if (inside) {
            transfers.remove(record.id());
        }
        Incident incident = facility.security().incident(record.id()).orElse(null);
        if (incident != null) {
            followSleep(incident, record, reading, entity, inside);
        }
        boolean knownEscaped = incident != null;
        ContainmentMonitor monitor = monitors.computeIfAbsent(record.id(), id -> new ContainmentMonitor(knownEscaped));
        switch (monitor.sample(inside)) {
            case ESCAPED -> {
                // Whoever swims is fetched by those that swim, if there are any.
                int swimmers = reading.marine() ? facility.security().available(UnitType.WATER_DRONE, record.lastPosition().dimension()) : 0;
                ResponsePlan plan = swimmers > 0 ? ResponsePlan.inWater(Math.min(2, swimmers)) : ResponsePlan.forSize(reading.width(), reading.height());
                if (transfers.remove(record.id())) {
                    facility.security().requestTransfer(record.id(), record.lastPosition(), plan, now, reading.asleep());
                } else {
                    facility.security().reportEscape(record.id(), record.lastPosition(), plan, now, isAutomatic(area), reading.asleep());
                }
            }
            case RETURNED -> {
                if (facility.security().close(record.id())) {
                    if (incident != null && incident.transfer()) {
                        facility.log(Severity.INFO, "transfer_done", record.name(), area.name());
                    } else {
                        facility.log(Severity.INFO, "secured", record.name(), area.name());
                    }
                }
            }
            case NONE -> { }
        }
    }

    private void followErrand(Incident errand, DinosaurRecord record, DinosaurReading reading, Entity entity, ContainmentArea area) {
        if (entity.getVehicle() instanceof TransporterEntity) {
            facility.security().setTransport(record.id(), true, true, !isDocked(entity));
            return;
        }
        FacilityPos to = errand.destination().orElse(null);
        if (to == null) {
            if (reading.asleep()) {
                facility.security().close(record.id());
                reset(record.id());
                facility.log(Severity.INFO, "sedate_done", record.name());
            }
            return;
        }
        // A transporter puts it down beside the place, and the others lead it right there.
        double within = reading.asleep() ? Facility.PUT_DOWN_WITHIN : 3 + reading.width();
        if (Facility.isNear(to, record.lastPosition(), within)) {
            facility.security().close(record.id());
            reset(record.id());
            facility.data().put(record.withAway(area != null && !facility.areas().contains(area, record.lastPosition())));
            facility.log(Severity.INFO, "bring_done", record.name());
            return;
        }
        followSleep(errand, record, reading, entity, false);
    }

    private void followCare(Incident care, DinosaurRecord record, DinosaurReading reading, Entity entity, ContainmentArea area) {
        if (care.isCare(Care.EXAMINE)) {
            if (area != null && !record.away() && !facility.areas().contains(area, record.lastPosition())) {
                // It ran off. Catching it comes first.
                facility.security().close(record.id());
                reset(record.id());
            }
        } else if (entity.getVehicle() instanceof TransporterEntity) {
            facility.security().setTransport(record.id(), true, true, !isDocked(entity));
        } else if (facility.medical().caseOf(record.id()).filter(c -> c.stage() == Stage.MOVING).isPresent()
                && facility.isAtHome(record.id(), entity.position())) {
            facility.security().close(record.id());
            reset(record.id());
            if (record.away()) {
                facility.data().put(record.withAway(false));
            }
            facility.medical().arrived(record);
        } else {
            followSleep(care, record, reading, entity, false);
        }
    }

    /** A patient in a treatment bay needs no escort. */
    private boolean isDocked(Entity entity) {
        return entity.getVehicle() instanceof TransporterEntity truck && facility.medical().bayFor(entity.getUUID()).filter(truck::isDockedAt).isPresent();
    }

    private boolean isAutomatic(ContainmentArea area) {
        return area.response() == AreaResponse.FACILITY ? facility.security().automaticResponse() : area.response() == AreaResponse.AUTOMATIC;
    }

    /** A sleeping dinosaur has to be carried. One that wakes up is an ordinary escape again. */
    private void followSleep(Incident incident, DinosaurRecord record, DinosaurReading reading, Entity entity, boolean inside) {
        boolean wanted = reading.asleep() && !inside;
        if (incident.quiet() && !incident.ordered() && !reading.asleep() && !inside) {
            facility.log(Severity.ALERT, "woke_up", record.name());
        }
        facility.security().setTransport(record.id(), wanted, incident.quiet() && reading.asleep(), wanted);
        if (wanted && incident.crewCount(UnitType.TRANSPORTER) > 0) {
            facility.gateway().tranquilize(entity, KEEP_ASLEEP); // Until the transporter is there.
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
