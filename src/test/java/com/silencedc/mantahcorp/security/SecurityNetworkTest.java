package com.silencedc.mantahcorp.security;

import com.silencedc.mantahcorp.core.FacilityPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityNetworkTest {
    private static final String WORLD = "minecraft:overworld";
    private static final ResponsePlan ONE_BRAD = new ResponsePlan(1, 0, 0);

    private final Events events = new Events();
    private final SecurityNetwork network = new SecurityNetwork(events, true, List.of());
    private final UUID dinosaur = UUID.randomUUID();
    private long now;

    @Test
    void fullCrewIsAssignedByTypeWithoutExtras() {
        List<Unit> units = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            units.add(unit(UnitType.values()[i % 3], i));
        }
        Incident incident = escape(dinosaur, new ResponsePlan(2, 1, 4));
        review();
        assertEquals(2, incident.crewCount(UnitType.BRAD));
        assertEquals(1, incident.crewCount(UnitType.BRAD_X));
        assertEquals(4, incident.crewCount(UnitType.DRONE));
        assertEquals(7, units.stream().filter(u -> u.assigned == 1).count());
        assertEquals(0, events.backup);
    }

    @Test
    void chosenUnitsStayAndCanBeCalledBack() {
        Unit near = unit(UnitType.BRAD, 5);
        Unit far = unit(UnitType.BRAD, 50);
        Unit farther = unit(UnitType.BRAD, 60);
        Incident incident = escapeAndReview();
        assertEquals(Set.of(near.id), incident.crew());
        assertTrue(network.dispatch(far.id, dinosaur));
        assertTrue(network.dispatch(farther.id, dinosaur));
        for (int i = 0; i < 5; i++) {
            review();
        }
        assertTrue(incident.crew().containsAll(Set.of(far.id, farther.id)));
        assertEquals(List.of(), far.released);
        assertTrue(network.recall(far.id, now));
        assertFalse(network.recall(far.id, now));
        review();
        assertFalse(incident.crew().contains(far.id));
        assertEquals(List.of(ReleaseReason.STOOD_DOWN), far.released);
    }

    @Test
    void dispatchApprovesAndMovesUnitsBetweenIncidents() {
        Unit brad = unit(UnitType.BRAD, 5);
        escapeAndReview();
        UUID second = UUID.randomUUID();
        network.reportEscape(second, new FacilityPos(WORLD, 0, 0, 0), ONE_BRAD, now, false, false);
        Incident waiting = network.incident(second).orElseThrow();
        review();
        assertEquals(Set.of(), waiting.crew());
        assertTrue(network.dispatch(brad.id, second));
        assertEquals(Incident.State.RESPONDING, waiting.state());
        assertEquals(second, network.assignmentOf(brad.id).orElseThrow().dinosaurId());
        assertFalse(network.dispatch(UUID.randomUUID(), second));
        assertFalse(network.dispatch(brad.id, UUID.randomUUID()));
    }

    @Test
    void reinforcementsAndTrucksAreRequested() {
        for (int i = 0; i < 4; i++) {
            unit(UnitType.BRAD, 5 + i);
        }
        Unit truck = unit(UnitType.TRANSPORTER, 60);
        Incident incident = escapeAndReview();
        assertEquals(1, incident.crewCount(UnitType.BRAD));
        network.reinforce(dinosaur, UnitType.BRAD);
        network.reinforce(dinosaur, UnitType.BRAD);
        review();
        assertEquals(3, incident.crewCount(UnitType.BRAD));
        assertFalse(incident.truckRequested());
        assertTrue(network.dispatch(truck.id, dinosaur));
        assertTrue(incident.truckRequested());
        assertEquals(0, incident.crewCount(UnitType.TRANSPORTER)); // It is awake, so the truck has to wait.
        network.setTransport(dinosaur, true, false, true);
        review();
        assertEquals(1, incident.crewCount(UnitType.TRANSPORTER));
    }

    @Test
    void bradGoesAlongWithTheTruckAndNobodyElseIsNeeded() {
        Unit brad = unit(UnitType.BRAD, 5);
        Unit truck = unit(UnitType.TRANSPORTER, 60);
        Incident incident = escapeAndReview();
        assertEquals(Set.of(brad.id), incident.crew());
        network.setTransport(dinosaur, true, false, true);
        review();
        assertEquals(Set.of(brad.id, truck.id), incident.crew()); // Asleep, but somebody guards it until the truck is there.
        network.setTransport(dinosaur, true, true, true);
        review();
        assertEquals(Set.of(brad.id, truck.id), incident.crew());
        network.setTransport(dinosaur, true, true, false); // In a treatment bay.
        review();
        assertEquals(Set.of(truck.id), incident.crew());
        assertEquals(List.of(ReleaseReason.NOT_NEEDED), brad.released);
        network.setTransport(dinosaur, false, false, false); // It woke up.
        review();
        assertEquals(Set.of(brad.id), incident.crew());
        assertEquals(List.of(ReleaseReason.NOT_NEEDED), truck.released);
        assertEquals(0, events.backup);
    }

    @Test
    void escortIsCalledOffForARealEscape() {
        Unit brad = unit(UnitType.BRAD, 5);
        Unit truck = unit(UnitType.TRANSPORTER, 60);
        Incident ride = escapeAndReview();
        network.setTransport(dinosaur, true, true, true);
        review();
        assertEquals(Set.of(brad.id, truck.id), ride.crew());
        UUID second = UUID.randomUUID();
        network.reportEscape(second, new FacilityPos(WORLD, 0, 0, 0), ONE_BRAD, now, true, false);
        review();
        assertEquals(second, network.assignmentOf(brad.id).orElseThrow().dinosaurId());
        assertEquals(Set.of(truck.id), ride.crew());
        assertEquals(0, events.backup);
    }

    @Test
    void nearestUnitIsChosen() {
        unit(UnitType.BRAD, 90);
        Unit near = unit(UnitType.BRAD, 5);
        unit(UnitType.BRAD, 40);
        assertEquals(Set.of(near.id), escapeAndReview().crew());
    }

    @Test
    void closerUnitNeverInterruptsAnAssignment() {
        Unit first = unit(UnitType.BRAD, 50);
        Incident incident = escapeAndReview();
        unit(UnitType.BRAD, 1);
        review();
        assertEquals(Set.of(first.id), incident.crew());
        assertEquals(0, first.released.size());
    }

    @Test
    void unitNeverServesTwoIncidents() {
        for (int i = 0; i < 3; i++) {
            unit(UnitType.BRAD, i);
        }
        Set<UUID> seen = new HashSet<>();
        int crew = 0;
        for (int i = 0; i < 5; i++) {
            escape(UUID.randomUUID(), ONE_BRAD);
        }
        review();
        for (Incident incident : network.incidents()) {
            crew += incident.crew().size();
            seen.addAll(incident.crew());
        }
        assertEquals(3, crew);
        assertEquals(3, seen.size());
    }

    @Test
    void lowBatteryUnitIsReplacedAndBorderlineUnitIsNot() {
        Unit first = unit(UnitType.BRAD, 1);
        Unit second = unit(UnitType.BRAD, 50);
        Incident incident = escapeAndReview();
        first.battery = 0.2F; // Below the level for new work, but enough to finish this job.
        review();
        assertEquals(Set.of(first.id), incident.crew());
        first.battery = 0.05F;
        review();
        assertEquals(Set.of(second.id), incident.crew());
        assertEquals(List.of(ReleaseReason.LOW_BATTERY), first.released);
    }

    @Test
    void drainedUnitIsNotSent() {
        unit(UnitType.BRAD, 1).battery = 0.3F;
        assertTrue(escapeAndReview().crew().isEmpty());
    }

    @Test
    void lostUnitIsReplaced() {
        Unit first = unit(UnitType.BRAD, 1);
        Unit second = unit(UnitType.BRAD, 50);
        Incident incident = escapeAndReview();
        network.disconnect(first);
        review();
        assertEquals(Set.of(second.id), incident.crew());
    }

    @Test
    void unreachableUnitIsReplacedAndRetriedLater() {
        Unit unit = unit(UnitType.BRAD, 1);
        Incident incident = escapeAndReview();
        network.reportUnreachable(unit, now);
        review();
        assertTrue(incident.crew().isEmpty());
        now += SecurityNetwork.UNREACHABLE_COOLDOWN;
        review();
        assertEquals(Set.of(unit.id), incident.crew());
    }

    @Test
    void backupIsRequestedOncePerShortage() {
        Incident incident = escapeAndReview();
        review();
        review();
        assertEquals(1, events.backup);
        Unit unit = unit(UnitType.BRAD, 1);
        review();
        assertEquals(1, incident.crew().size());
        network.disconnect(unit);
        review();
        assertEquals(2, events.backup);
    }

    @Test
    void unitInAnotherDimensionIsNotSentAndIsReleasedWhenItLeaves() {
        Unit unit = unit(UnitType.BRAD, 1);
        unit.position = new FacilityPos("minecraft:the_nether", 1, 0, 0);
        Incident incident = escapeAndReview();
        assertTrue(incident.crew().isEmpty());
        unit.position = new FacilityPos(WORLD, 1, 0, 0);
        review();
        assertEquals(1, incident.crew().size());
        unit.position = new FacilityPos("minecraft:the_nether", 1, 0, 0);
        review();
        assertTrue(incident.crew().isEmpty());
    }

    @Test
    void manualModeWaitsForApprovalAndStandDownHolds() {
        Unit unit = unit(UnitType.BRAD, 1);
        network.setAutomaticResponse(false);
        Incident incident = escapeAndReview();
        assertEquals(Incident.State.AWAITING_AUTHORIZATION, incident.state());
        assertTrue(incident.crew().isEmpty());

        assertTrue(network.authorize(dinosaur));
        review();
        assertEquals(Set.of(unit.id), incident.crew());

        assertTrue(network.standDown(dinosaur));
        network.reportEscape(dinosaur, at(3), ONE_BRAD, now);
        review();
        assertTrue(incident.crew().isEmpty());
        assertEquals(1, network.incidents().size());
        assertEquals(List.of(ReleaseReason.STOOD_DOWN), unit.released);
    }

    @Test
    void closingReleasesTheCrewForNewWork() {
        Unit unit = unit(UnitType.BRAD, 1);
        escapeAndReview();
        assertTrue(network.close(dinosaur));
        assertFalse(network.close(dinosaur));
        assertTrue(network.assignmentOf(unit.id).isEmpty());
        assertEquals(List.of(ReleaseReason.INCIDENT_CLOSED), unit.released);
        escape(UUID.randomUUID(), ONE_BRAD);
        review();
        assertEquals(2, unit.assigned);
    }

    @Test
    void repeatedReportsKeepOneIncident() {
        escape(dinosaur, ONE_BRAD);
        network.reportEscape(dinosaur, at(9), ONE_BRAD, now);
        assertEquals(1, events.opened);
        assertEquals(9, network.incident(dinosaur).orElseThrow().position().x());
    }

    @Test
    void reloadedUnitReplacesItsOldObject() {
        Unit old = unit(UnitType.BRAD, 1);
        Incident incident = escapeAndReview();
        Unit reloaded = new Unit(old.id, UnitType.BRAD, at(1));
        network.connect(reloaded);
        network.disconnect(old); // The late leave event of the old object must not remove the new one.
        review();
        assertEquals(Set.of(old.id), incident.crew());
        assertEquals(1, reloaded.assigned);
    }

    @Test
    void largeDinosaursNeedMoreUnitsAndAlwaysFourDrones() {
        ResponsePlan small = ResponsePlan.forSize(0.6F, 1);
        ResponsePlan large = ResponsePlan.forSize(4, 5);
        assertTrue(large.total() > small.total());
        assertEquals(4, small.drones());
        assertEquals(4, large.drones());
    }

    private Unit unit(UnitType type, double x) {
        Unit unit = new Unit(UUID.randomUUID(), type, at(x));
        network.connect(unit);
        return unit;
    }

    private Incident escape(UUID id, ResponsePlan plan) {
        return network.reportEscape(id, at(0), plan, now);
    }

    private Incident escapeAndReview() {
        Incident incident = escape(dinosaur, ONE_BRAD);
        review();
        return incident;
    }

    private void review() {
        now += SecurityNetwork.REVIEW_INTERVAL;
        network.tick(now);
    }

    private static FacilityPos at(double x) {
        return new FacilityPos(WORLD, x, 0, 0);
    }

    private static final class Unit implements SecurityUnit {
        final UUID id;
        final UnitType type;
        final List<ReleaseReason> released = new ArrayList<>();
        FacilityPos position;
        float battery = 1;
        int assigned;

        Unit(UUID id, UnitType type, FacilityPos position) {
            this.id = id;
            this.type = type;
            this.position = position;
        }

        @Override
        public UUID unitId() {
            return id;
        }

        @Override
        public UnitType unitType() {
            return type;
        }

        @Override
        public FacilityPos unitPosition() {
            return position;
        }

        @Override
        public float batteryLevel() {
            return battery;
        }

        @Override
        public boolean isOperational() {
            return true;
        }

        @Override
        public void onAssigned(Incident incident) {
            assigned++;
        }

        @Override
        public void onReleased(Incident incident, ReleaseReason reason) {
            released.add(reason);
        }
    }

    private static final class Events implements SecurityListener {
        int opened;
        int backup;

        @Override
        public void incidentOpened(Incident incident) {
            opened++;
        }

        @Override
        public void incidentStateChanged(Incident incident) {}

        @Override
        public void incidentClosed(Incident incident) {}

        @Override
        public void unitAssigned(Incident incident, SecurityUnit unit) {}

        @Override
        public void unitReleased(Incident incident, SecurityUnit unit, ReleaseReason reason) {}

        @Override
        public void backupRequested(Incident incident) {
            backup++;
        }
    }
}
