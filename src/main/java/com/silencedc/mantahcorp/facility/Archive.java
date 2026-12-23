package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.center.IncidentReport;
import com.silencedc.mantahcorp.center.ServiceRecord;
import com.silencedc.mantahcorp.center.SpeciesRecord;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.security.Incident;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What the facility writes down for later: finished incidents, what it learned about species, and the service of its robots. */
public final class Archive {
    private static final int MOST_REPORTS = 200;

    private final Facility facility;
    private final FacilityData data;
    /** Everybody who took part, also those who were sent home early. */
    private final Map<UUID, Set<UUID>> helpers = new HashMap<>();

    Archive(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    void joined(Incident incident, UUID unit) {
        helpers.computeIfAbsent(incident.dinosaurId(), id -> new HashSet<>()).add(unit);
        data.put(service(unit).sent());
    }

    void closed(Incident incident) {
        Set<UUID> crew = helpers.remove(incident.dinosaurId());
        if (incident.ordered()) {
            return; // Nothing went wrong.
        }
        DinosaurRecord d = data.dinosaur(incident.dinosaurId());
        String outcome = d == null || !d.alive() ? "lost" : facility.liveDinosaurs().find(d.id()).filter(entity -> facility.isAtHome(d.id(), entity.position())).isPresent()
                ? "secured" : "ended";
        data.append(new IncidentReport(incident.dinosaurId(), d == null ? "?" : d.name(), incident.quiet() ? "found_asleep" : "escape", outcome,
                incident.openedAt(), facility.now(), crew == null ? 0 : crew.size(),
                (int) Math.floor(incident.position().x()), (int) Math.floor(incident.position().y()), (int) Math.floor(incident.position().z()), false), MOST_REPORTS);
    }

    /** Takes finished incidents off the list of new ones. They stay in the history. */
    public void clearReports() {
        data.setReports(data.reports().stream().map(report -> report.cleared() ? report : report.seen()).toList());
    }

    void learn(DinosaurReading reading, boolean scan) {
        SpeciesRecord known = data.species(reading.speciesId());
        data.put((known == null ? SpeciesRecord.first(reading, facility.now()) : known).learned(reading, scan));
    }

    /** Facilities from before 0.12.0 know their dinosaurs already. */
    void learnFromRegister() {
        if (data.species().isEmpty()) {
            for (DinosaurRecord d : List.copyOf(data.dinosaurs())) {
                facility.liveDinosaurs().find(d.id()).ifPresent(entity -> learn(facility.gateway().read(entity), false));
            }
        }
    }

    public ServiceRecord service(UUID unit) {
        ServiceRecord known = data.service(unit);
        return known == null ? new ServiceRecord(unit, 0, 0, 0, facility.now()) : known;
    }

    public void charged(UUID unit) {
        data.put(service(unit).charged(facility.now()));
    }
}
