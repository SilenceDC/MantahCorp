package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.IncidentReport;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ServiceRecord;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.log.LogEntry;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Makes the picture of the facility that the command center shows. Uses the same words as the tablet. */
public final class OverviewBuilder {
    /** Bound the packet on very large facilities. */
    private static final int MOST = 400;
    private static final int MOST_REPORTS = 40;
    private static final int MOST_NOTES = 24;

    public static Overview build(Facility facility, String dimension) {
        FacilityData data = facility.data();
        Map<UUID, SecurityUnit> live = new HashMap<>();
        facility.security().units().forEach(unit -> live.put(unit.unitId(), unit));

        List<Overview.Unit> units = data.units().stream().filter(u -> u.lastPosition().dimension().equals(dimension)).limit(MOST)
                .map(u -> unit(facility, u, live.get(u.id()))).toList();
        List<Overview.Dinosaur> dinosaurs = data.dinosaurs().stream().filter(d -> d.lastPosition().dimension().equals(dimension)).limit(MOST).map(d -> {
            TabletViews.Status status = TabletViews.status(facility, d);
            return new Overview.Dinosaur(d.id(), d.name(), d.tag(), d.speciesName(), d.maxHealth() <= 0 ? 0 : Math.round(d.health() * 100 / d.maxHealth()),
                    status.key(), status.tone(), d.areaId(), pos(d.lastPosition()), facility.liveDinosaurs().find(d.id()).isPresent(), facility.tracking().isTracked(d.id()));
        }).toList();
        List<Overview.Area> areas = data.areas().stream().filter(a -> a.dimension().equals(dimension)).limit(MOST).map(a -> area(facility, a)).toList();
        List<Overview.Gate> gates = data.doors().stream().filter(d -> d.area().dimension().equals(dimension)).limit(MOST).map(d -> new Overview.Gate(d.id(), d.name(),
                d.kind() == DoorKind.GATE, facility.doors().isOpen(d.id()), d.mode() == DoorMode.LOCKED || facility.doors().isRestricted(d), pos(d.area().center()))).toList();
        List<Overview.Equipment> equipment = new ArrayList<>();
        facility.stations().all().stream().filter(s -> s.dimension().equals(dimension)).limit(MOST).forEach(s -> equipment.add(new Overview.Equipment("station",
                s.type().callsign(0).replaceAll("-0+$", ""), new BlockPos(s.x(), s.y(), s.z()), s.user().isPresent())));
        data.bays().stream().filter(b -> b.floor().dimension().equals(dimension)).forEach(b -> equipment.add(new Overview.Equipment("bay", b.name(),
                BlockPos.containing(b.dock()), facility.bays().patient(b.id()).isPresent())));
        data.elevators().stream().filter(e -> e.car().dimension().equals(dimension)).forEach(e -> equipment.add(new Overview.Equipment("elevator", e.name(),
                pos(e.car().center()), e.moving().isPresent())));
        List<Overview.Case> incidents = facility.security().incidents().stream().filter(i -> i.position().dimension().equals(dimension)).limit(MOST)
                .map(i -> incident(facility, i)).toList();
        List<IncidentReport> all = new ArrayList<>(data.reports());
        List<IncidentReport> reports = List.copyOf(all.subList(Math.max(0, all.size() - MOST_REPORTS), all.size()).reversed());
        List<Overview.Camera> cameras = data.cameras().stream().filter(c -> c.dimension().equals(dimension)).limit(MOST)
                .map(c -> new Overview.Camera(c, facility.cameras().isOnline(c), facility.cameras().contacts(c.id()))).toList();

        Overview.Totals totals = new Overview.Totals((int) data.dinosaurs().stream().filter(DinosaurRecord::alive).count(), data.species().size(), data.units().size(),
                (int) live.values().stream().filter(SecurityUnit::isOperational).count(), data.domes().size(), data.cameras().size(),
                (int) data.cameras().stream().filter(facility.cameras()::isOnline).count(), (int) data.cases().stream().filter(MedicalCase::isActive).count());
        return new Overview(dimension, AccessLevel.NONE, facility.security().automaticResponse(), data.lockdown(), facility.now(), totals, units, dinosaurs, areas, gates,
                List.copyOf(equipment), incidents, reports, cameras, notes(data));
    }

    private static Overview.Unit unit(Facility facility, UnitRecord u, SecurityUnit live) {
        String status = TabletViews.activity(facility, u, live);
        ServiceRecord service = facility.archive().service(u.id());
        return new Overview.Unit(u.id(), u.name(), u.type(), Math.round((live == null ? u.battery() : live.batteryLevel()) * 100), status, TabletViews.tone(status),
                facility.security().assignmentOf(u.id()).map(Incident::dinosaurId), pos(live == null ? u.lastPosition() : live.unitPosition()), live != null,
                live == null ? List.of() : live.patrolRoute(), service.missions(), service.charges());
    }

    private static Overview.Area area(Facility facility, ContainmentArea a) {
        DomeRecord dome = facility.areas().domeOf(a.id()).orElse(null);
        List<DinosaurRecord> residents = facility.areas().residents(a.id());
        Component climate = dome == null ? Component.empty() : Component.translatable("tablet.mantahcorp.center.climate",
                Component.translatable("tablet.mantahcorp.dome.preset_" + dome.climate().preset().name().toLowerCase(Locale.ROOT)),
                dome.climate().temperature(), dome.climate().humidity());
        Component state = dome == null ? Component.empty() : TabletViews.domeState(facility, dome);
        return new Overview.Area(a.id(), TabletViews.boundary(facility, a), a.sealed(), residents.size(), (int) TabletViews.loose(facility, residents),
                Optional.ofNullable(dome).map(DomeRecord::id), climate, state);
    }

    private static Overview.Case incident(Facility facility, Incident i) {
        DinosaurRecord d = facility.data().dinosaur(i.dinosaurId());
        String kind = i.care().isPresent() ? "care" : i.sedate() ? "sedate" : i.ordered() ? "transfer" : i.quiet() ? "found_asleep" : "escape";
        String state = i.state() == Incident.State.RESPONDING && i.transportWanted() ? "transport" : i.state().name().toLowerCase(Locale.ROOT);
        Tone tone = !i.alarming() ? Tone.NORMAL : i.state() == Incident.State.RESPONDING ? Tone.WARNING : Tone.ALERT;
        return new Overview.Case(i.dinosaurId(), d == null ? "?" : d.name(), kind, state, tone, i.alarming(), i.openedAt(), i.totalRequired(), List.copyOf(i.crew()),
                d == null ? Optional.empty() : facility.areaOf(d).map(ContainmentArea::id), pos(i.position()));
    }

    private static List<Overview.Note> notes(FacilityData data) {
        List<LogEntry> entries = new ArrayList<>(data.log());
        List<Overview.Note> notes = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && notes.size() < MOST_NOTES; i--) {
            LogEntry entry = entries.get(i);
            if (entry.severity() != LogEntry.Severity.INFO) {
                notes.add(new Overview.Note(entry.gameTime(), entry.severity() == LogEntry.Severity.ALERT ? Tone.ALERT : Tone.WARNING,
                        Component.translatable(entry.key(), entry.args().toArray())));
            }
        }
        return List.copyOf(notes);
    }

    private static BlockPos pos(FacilityPos p) {
        return BlockPos.containing(p.x(), p.y(), p.z());
    }

    private OverviewBuilder() {}
}
