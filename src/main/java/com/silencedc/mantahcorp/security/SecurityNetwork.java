package com.silencedc.mantahcorp.security;

import com.silencedc.mantahcorp.core.FacilityPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The shared brain of all security units: who exists, what has escaped, and who is dealing with it.
 *
 * <p>Two rules keep it stable. A unit works on at most one incident, enforced by a single
 * unit-to-incident map. And an assignment only ends for a {@link ReleaseReason}; a closer unit
 * appearing is never a reason to swap crews mid-operation.
 *
 * <p>Runs on the server thread only.
 */
public final class SecurityNetwork {
    /** Staffing is reviewed twice a second; between reviews a tick costs nothing. */
    static final int REVIEW_INTERVAL = 10;
    /** New work needs a real reserve; ongoing work continues until nearly flat. The gap prevents flapping. */
    static final float MIN_BATTERY_TO_ASSIGN = 0.35F;
    static final float MIN_BATTERY_TO_CONTINUE = 0.10F;
    static final int UNREACHABLE_COOLDOWN = 600;

    private final Map<UUID, SecurityUnit> units = new LinkedHashMap<>();
    private final Map<UUID, Incident> incidents = new LinkedHashMap<>();
    private final Map<UUID, Incident> assignments = new HashMap<>();
    private final SecurityListener listener;
    private boolean automaticResponse;

    public SecurityNetwork(SecurityListener listener, boolean automaticResponse, Collection<Incident> saved) {
        this.listener = listener;
        this.automaticResponse = automaticResponse;
        for (Incident incident : saved) {
            incidents.put(incident.dinosaurId(), incident);
        }
    }

    // --- Units ---

    public void connect(SecurityUnit unit) {
        SecurityUnit previous = units.put(unit.unitId(), unit);
        if (previous != null && previous != unit) {
            // The same robot was reloaded or changed dimension. The new object has no task yet.
            release(previous, ReleaseReason.UNAVAILABLE);
        }
    }

    public void disconnect(SecurityUnit unit) {
        if (units.get(unit.unitId()) != unit) {
            return; // Already replaced by a newer object for the same robot.
        }
        release(unit, ReleaseReason.UNAVAILABLE);
        units.remove(unit.unitId());
    }

    public Collection<SecurityUnit> units() {
        return Collections.unmodifiableCollection(units.values());
    }

    public Optional<Incident> assignmentOf(UUID unitId) {
        return Optional.ofNullable(assignments.get(unitId));
    }

    // --- Incidents ---

    public Collection<Incident> incidents() {
        return Collections.unmodifiableCollection(incidents.values());
    }

    public Optional<Incident> incident(UUID dinosaurId) {
        return Optional.ofNullable(incidents.get(dinosaurId));
    }

    public Incident reportEscape(UUID dinosaurId, FacilityPos position, ResponsePlan plan, long now) {
        return reportEscape(dinosaurId, position, plan, now, automaticResponse, false);
    }

    /** A quiet escape is a dinosaur found asleep in the wrong place. */
    public Incident reportEscape(UUID dinosaurId, FacilityPos position, ResponsePlan plan, long now, boolean automatic, boolean quiet) {
        return report(dinosaurId, position, plan, now, automatic, quiet, incident -> { });
    }

    /** The dinosaur is where it was, but belongs somewhere else now. The same units bring it there, without an alarm. */
    public Incident requestTransfer(UUID dinosaurId, FacilityPos position, ResponsePlan plan, long now, boolean asleep) {
        return report(dinosaurId, position, plan, now, true, asleep, Incident::setTransfer);
    }

    /** Brings a dinosaur to a place, or puts it to sleep if there is none. */
    public Incident requestErrand(UUID dinosaurId, FacilityPos position, ResponsePlan plan, long now, boolean asleep, Optional<FacilityPos> destination) {
        return report(dinosaurId, position, plan, now, true, asleep, incident -> incident.setErrand(destination));
    }

    /** Medical help. A patient that has to be carried is asleep and needs nobody but a transporter. */
    public Incident requestCare(UUID dinosaurId, FacilityPos position, ResponsePlan plan, long now, Incident.Care care) {
        return report(dinosaurId, position, plan, now, true, care == Incident.Care.CARRY, incident -> incident.setCare(care));
    }

    /** Changes where a dinosaur is taken. Empty means to its area. */
    public void redirect(UUID dinosaurId, Optional<FacilityPos> destination) {
        Incident incident = incidents.get(dinosaurId);
        if (incident != null) {
            incident.setDestination(destination);
            listener.needsChanged(incident);
        }
    }

    /** Units of a kind that could start something new right now. */
    public int available(UnitType type, String dimension) {
        return (int) units.values().stream().filter(unit -> unit.unitType() == type && unit.isOperational() && !assignments.containsKey(unit.unitId())
                && unit.batteryLevel() >= MIN_BATTERY_TO_ASSIGN && unit.unitPosition().dimension().equals(dimension)).count();
    }

    private Incident report(UUID dinosaurId, FacilityPos position, ResponsePlan plan, long now, boolean automatic, boolean quiet, Consumer<Incident> kind) {
        Incident existing = incidents.get(dinosaurId);
        if (existing != null) {
            existing.setPosition(position);
            return existing;
        }
        Incident.State state = automatic ? Incident.State.RESPONDING : Incident.State.AWAITING_AUTHORIZATION;
        Incident incident = new Incident(dinosaurId, now, plan, state, position);
        incident.setTransport(quiet, quiet, quiet);
        kind.accept(incident);
        incidents.put(dinosaurId, incident);
        listener.incidentOpened(incident);
        return incident;
    }

    public void updatePosition(UUID dinosaurId, FacilityPos position) {
        Incident incident = incidents.get(dinosaurId);
        if (incident != null) {
            incident.setPosition(position);
        }
    }

    /**
     * Whether a sleeping dinosaur waits to be fetched, and whether that is all there is to do. Then B.R.A.D.s that are
     * free still go along with the truck, if it is escorted.
     */
    public void setTransport(UUID dinosaurId, boolean wanted, boolean quiet, boolean escorted) {
        Incident incident = incidents.get(dinosaurId);
        if (incident != null && (incident.transportWanted() != wanted || incident.quiet() != quiet || incident.escorted() != escorted)) {
            incident.setTransport(wanted, quiet, escorted);
            listener.needsChanged(incident);
        }
    }

    /** True if a transporter could be sent right now, or is already on its way to this dinosaur. */
    public boolean canTransport(UUID dinosaurId) {
        Incident incident = incidents.get(dinosaurId);
        return incident != null && (incident.crewCount(UnitType.TRANSPORTER) > 0 || units.values().stream().anyMatch(unit ->
                unit.unitType() == UnitType.TRANSPORTER && unit.isOperational() && !assignments.containsKey(unit.unitId())
                        && unit.batteryLevel() >= MIN_BATTERY_TO_ASSIGN && sameDimension(unit, incident)));
    }

    /** Approves a waiting response, or resumes one that was stood down. */
    public boolean authorize(UUID dinosaurId) {
        Incident incident = incidents.get(dinosaurId);
        if (incident == null || incident.state() == Incident.State.RESPONDING) {
            return false;
        }
        incident.setState(Incident.State.RESPONDING);
        listener.incidentStateChanged(incident);
        return true;
    }

    /** Somebody picked this unit for an incident. It leaves whatever it did, and the incident is approved with it. */
    public boolean dispatch(UUID unitId, UUID dinosaurId) {
        SecurityUnit unit = units.get(unitId);
        Incident incident = incidents.get(dinosaurId);
        if (unit == null || incident == null || !sameDimension(unit, incident) || !unit.isOperational() || unit.batteryLevel() < MIN_BATTERY_TO_CONTINUE) {
            return false;
        }
        if (unit.unitType() == UnitType.TRANSPORTER && !incident.transportWanted()) {
            return reinforce(dinosaurId, UnitType.TRANSPORTER); // It cannot carry one that is awake, so that comes first.
        }
        authorize(dinosaurId);
        incident.retryAfter.remove(unitId);
        if (assignments.get(unitId) != incident) {
            release(unit, ReleaseReason.STOOD_DOWN);
            incident.join(unit);
            assignments.put(unitId, incident);
            incident.choose(unitId);
            unit.onAssigned(incident);
            listener.unitAssigned(incident, unit);
        }
        incident.choose(unitId);
        return true;
    }

    /** Takes one unit off its incident. The others go on, and it is not sent back there for a while. */
    public boolean recall(UUID unitId, long now) {
        SecurityUnit unit = units.get(unitId);
        Incident incident = assignments.get(unitId);
        if (unit == null || incident == null) {
            return false;
        }
        incident.retryAfter.put(unitId, now + UNREACHABLE_COOLDOWN);
        release(unit, ReleaseReason.STOOD_DOWN);
        return true;
    }

    /** One more unit of a kind than the plan asks for. */
    public boolean reinforce(UUID dinosaurId, UnitType type) {
        Incident incident = incidents.get(dinosaurId);
        if (incident == null) {
            return false;
        }
        authorize(dinosaurId);
        if (type == UnitType.TRANSPORTER) {
            incident.requestTruck();
        } else {
            incident.reinforce(type);
        }
        return true;
    }

    public boolean standDown(UUID dinosaurId) {
        Incident incident = incidents.get(dinosaurId);
        if (incident == null || incident.state() == Incident.State.STOOD_DOWN) {
            return false;
        }
        incident.setState(Incident.State.STOOD_DOWN);
        incident.backupRequested = false;
        releaseCrew(incident, ReleaseReason.STOOD_DOWN);
        listener.incidentStateChanged(incident);
        return true;
    }

    /** Ends the incident because the dinosaur is secured, dead, or no longer assigned to an area. */
    public boolean close(UUID dinosaurId) {
        Incident incident = incidents.remove(dinosaurId);
        if (incident == null) {
            return false;
        }
        releaseCrew(incident, ReleaseReason.INCIDENT_CLOSED);
        listener.incidentClosed(incident);
        return true;
    }

    public boolean automaticResponse() {
        return automaticResponse;
    }

    /** Applies to future escapes. Incidents already waiting still need an operator. */
    public void setAutomaticResponse(boolean automaticResponse) {
        this.automaticResponse = automaticResponse;
    }

    // --- Assignment ---

    /** A unit gives up on its incident, for example after repeated pathfinding failures. */
    public void reportUnreachable(SecurityUnit unit, long now) {
        Incident incident = assignments.get(unit.unitId());
        if (incident != null) {
            incident.retryAfter.put(unit.unitId(), now + UNREACHABLE_COOLDOWN);
            release(unit, ReleaseReason.UNREACHABLE);
        }
    }

    public void tick(long now) {
        if (now % REVIEW_INTERVAL != 0 || incidents.isEmpty()) {
            return;
        }
        // Oldest first, because insertion order is kept. Copied, because listeners may react.
        for (Incident incident : List.copyOf(incidents.values())) {
            if (incident.state() == Incident.State.RESPONDING) {
                review(incident, now);
            }
        }
    }

    private void review(Incident incident, long now) {
        for (UUID unitId : List.copyOf(incident.crew())) {
            SecurityUnit unit = units.get(unitId);
            if (unit == null) {
                incident.leave(unitId);
                assignments.remove(unitId);
            } else if (!unit.isOperational() || !sameDimension(unit, incident)) {
                release(unit, ReleaseReason.UNAVAILABLE);
            } else if (unit.batteryLevel() < MIN_BATTERY_TO_CONTINUE) {
                release(unit, ReleaseReason.LOW_BATTERY);
            }
        }

        dismissSurplus(incident);

        boolean shortStaffed = false;
        boolean transporterMissing = false;
        for (UnitType type : UnitType.values()) {
            for (int open = incident.vacancies(type); open > 0; open--) {
                SecurityUnit best = nearestCandidate(incident, type, now, false);
                if (best == null && !incident.quiet()) {
                    best = nearestCandidate(incident, type, now, true);
                    if (best != null) {
                        release(best, ReleaseReason.NOT_NEEDED);
                    }
                }
                if (best == null) {
                    shortStaffed |= type != UnitType.TRANSPORTER && !incident.quiet();
                    transporterMissing |= type == UnitType.TRANSPORTER;
                    break;
                }
                incident.join(best);
                assignments.put(best.unitId(), incident);
                best.onAssigned(incident);
                listener.unitAssigned(incident, best);
            }
        }

        if (shortStaffed && !incident.backupRequested) {
            incident.backupRequested = true;
            listener.backupRequested(incident);
        } else if (!shortStaffed) {
            incident.backupRequested = false;
        }
        if (transporterMissing && !incident.transporterMissing) {
            listener.transporterMissing(incident);
        }
        incident.transporterMissing = transporterMissing;
    }

    /** Sends home whoever the incident no longer needs, for example everyone once the dinosaur is on a truck. */
    private void dismissSurplus(Incident incident) {
        for (UnitType type : UnitType.values()) {
            int surplus = incident.crewCount(type) - incident.required(type);
            // Those somebody picked go last.
            for (UUID unitId : incident.crew().stream().sorted(Comparator.comparing(incident::isChosen)).toList()) {
                SecurityUnit unit = units.get(unitId);
                if (surplus > 0 && unit != null && unit.unitType() == type) {
                    release(unit, ReleaseReason.NOT_NEEDED);
                    surplus--;
                }
            }
        }
    }

    /** @param escorts whether to look among those that only go along with a truck, instead of those that are free */
    private SecurityUnit nearestCandidate(Incident incident, UnitType type, long now, boolean escorts) {
        SecurityUnit best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (SecurityUnit unit : units.values()) {
            if (unit.unitType() != type
                    || (escorts ? !isEscort(unit) : assignments.containsKey(unit.unitId()))
                    || !unit.isOperational()
                    || unit.batteryLevel() < MIN_BATTERY_TO_ASSIGN
                    || incident.retryAfter.getOrDefault(unit.unitId(), Long.MIN_VALUE) > now) {
                continue;
            }
            // Infinite for another dimension, so such a unit is never chosen.
            double distance = unit.unitPosition().distanceSquared(incident.position());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = unit;
            }
        }
        return best;
    }

    private boolean isEscort(SecurityUnit unit) {
        Incident incident = assignments.get(unit.unitId());
        return incident != null && incident.quiet() && unit.unitType() != UnitType.TRANSPORTER && !incident.isChosen(unit.unitId());
    }

    private static boolean sameDimension(SecurityUnit unit, Incident incident) {
        return unit.unitPosition().dimension().equals(incident.position().dimension());
    }

    private void releaseCrew(Incident incident, ReleaseReason reason) {
        for (UUID unitId : new ArrayList<>(incident.crew())) {
            SecurityUnit unit = units.get(unitId);
            if (unit != null) {
                release(unit, reason);
            } else {
                incident.leave(unitId);
                assignments.remove(unitId);
            }
        }
    }

    private void release(SecurityUnit unit, ReleaseReason reason) {
        Incident incident = assignments.remove(unit.unitId());
        if (incident != null) {
            incident.leave(unit.unitId());
            unit.onReleased(incident, reason);
            listener.unitReleased(incident, unit, reason);
        }
    }
}
