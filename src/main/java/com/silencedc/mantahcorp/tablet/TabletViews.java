package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.access.PersonnelRecord;
import com.silencedc.mantahcorp.behavior.Comfort;
import com.silencedc.mantahcorp.behavior.Habitat;
import com.silencedc.mantahcorp.behavior.Mood;
import com.silencedc.mantahcorp.center.IncidentReport;
import com.silencedc.mantahcorp.center.ServiceRecord;
import com.silencedc.mantahcorp.center.SpeciesRecord;
import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.facility.Fences;
import com.silencedc.mantahcorp.facility.Supplies;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.lab.LabRecord;
import com.silencedc.mantahcorp.lab.MachineRecord;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Upgrade;
import com.silencedc.mantahcorp.log.LogEntry;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.HistoryEntry;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.medical.MedicalCase.Stage;
import com.silencedc.mantahcorp.sea.SeaWall;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;
import com.silencedc.mantahcorp.tracking.AreaProfile;
import com.silencedc.mantahcorp.tracking.Boundary;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import com.silencedc.mantahcorp.tracking.DinosaurProfile;
import com.silencedc.mantahcorp.tracking.MapData;
import com.silencedc.mantahcorp.tracking.TrackerRecord;
import com.silencedc.mantahcorp.power.GridRecord;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/** Turns facility state into tablet pages. Runs on the server. */
public final class TabletViews {
    private static final int DASHBOARD_LOG_ROWS = 20;
    /** Bounds the packet size on very large facilities. */
    private static final int MAX_ROWS = 500;
    private static final int HISTORY_ROWS = 100;
    private static final int MAX_DOORS = 60;
    private static final int DOORS_NEARBY = 100;

    /** The state of a dinosaur in one word, which is the last part of a translation key. */
    record Status(String key, Tone tone) {}

    static TabletView build(Facility facility, TabletSection section, AccessLevel access, String dimension) {
        FacilityData data = facility.data();
        List<TabletRow> rows = switch (section) {
            case DASHBOARD -> dashboard(facility);
            case DINOSAURS -> data.dinosaurs().stream().map(d -> dinosaur(facility, d)).toList();
            case MAP -> List.of();
            case CONTROL -> data.chips().stream().map(c -> chip(facility, c)).toList();
            case UNITS -> data.units().stream().map(u -> unit(facility, u)).toList();
            case INFRASTRUCTURE -> infrastructure(facility);
            case DOMES -> data.domes().stream().map(d -> dome(facility, d)).toList();
            case ALERTS -> alerts(facility);
            case MEDICAL -> medical(facility);
            case PADDOCKS -> data.areas().stream().map(a -> area(facility, a)).toList();
            case BARRIERS -> barriers(facility);
            case VEHICLES -> vehicles(facility);
            case BEHAVIOR -> behavior(facility);
            case SUPPLY -> supply(facility);
            case POWER -> power(facility);
            case SETTINGS -> settings(facility);
            case RESEARCH -> research(facility);
            case WORKSHOP -> workshop(facility);
            case RECORDS -> records(facility);
            case PERSONNEL -> personnel(facility);
            case ACTIVITY -> log(facility, MAX_ROWS);
        };
        if (rows.size() > MAX_ROWS) {
            rows = rows.subList(0, MAX_ROWS);
        }
        return new TabletView(section, access, 
                section == TabletSection.MEDICAL ? data.automaticMedicine() : facility.security().automaticResponse(), data.lockdown(), data.dinosaurs().size(),
                data.units().size(), data.areas().size(), (int) facility.security().incidents().stream().filter(i -> !i.ordered()).count(), rows,
                section == TabletSection.MAP ? Optional.of(map(facility, dimension)) : Optional.empty());
    }

    private static List<TabletRow> dashboard(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        rows.addAll(alerts(facility));
        rows.addAll(log(facility, DASHBOARD_LOG_ROWS));
        return rows;
    }

    private static List<TabletRow> alerts(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        facility.security().incidents().stream().filter(i -> i.care().isEmpty()).forEach(i -> rows.add(incident(facility, i)));
        for (MedicalCase c : facility.data().cases()) {
            if (c.isActive() && !c.stage().isStay() || c.stage() == Stage.READY) {
                TabletRow row = medicalCase(facility, c);
                rows.add(new TabletRow(Optional.empty(), text("medical.alert", row.title()), row.detail(), row.status(), row.tone()));
            }
        }
        for (TrackerRecord tracker : facility.data().trackers()) {
            DinosaurRecord d = facility.data().dinosaur(tracker.dinosaurId());
            if (!tracker.signal() && d != null && d.alive()) {
                rows.add(new TabletRow(Optional.empty(), text("signal.title", d.name()), text("signal.detail", position(d.lastPosition())),
                        text("status.signal_lost"), Tone.ALERT));
            }
        }
        return rows;
    }

    static Status status(Facility facility, DinosaurRecord d) {
        Incident incident = facility.security().incident(d.id()).orElse(null);
        MedicalCase care = facility.medical().caseOf(d.id()).filter(MedicalCase::isActive).orElse(null);
        String status;
        Tone tone;
        if (!d.alive()) {
            status = "deceased";
            tone = Tone.MUTED;
        } else if (incident != null && incident.ordered()) {
            status = incident.sedate() ? "sedating" : "transfer";
            tone = Tone.WARNING;
        } else if (care != null && (incident == null || incident.care().isPresent())) {
            status = careStatus(care);
            tone = tone(care);
        } else if (incident != null && incident.quiet()) {
            status = "transport";
            tone = Tone.WARNING;
        } else if (incident != null) {
            status = "escaped";
            tone = Tone.ALERT;
        } else if (facility.tracking().tracker(d.id()).filter(tracker -> !tracker.signal()).isPresent()) {
            status = "signal_lost";
            tone = Tone.ALERT;
        } else if (facility.liveDinosaurs().find(d.id()).isEmpty()) {
            status = "out_of_range";
            tone = Tone.MUTED;
        } else if (d.away()) {
            status = "away";
            tone = Tone.WARNING;
        } else if (facility.mindControl().isCommanded(d.id())) {
            status = "controlled";
            tone = Tone.NORMAL;
        } else if (d.asleep()) {
            status = "asleep";
            tone = Tone.NORMAL;
        } else if (d.areaId().isEmpty()) {
            status = "unassigned";
            tone = Tone.WARNING;
        } else {
            status = "contained";
            tone = Tone.GOOD;
        }
        return new Status(status, tone);
    }

    private static TabletRow dinosaur(Facility facility, DinosaurRecord d) {
        Status status = status(facility, d);
        String area = d.areaId().map(facility.data()::area).map(ContainmentArea::name).orElse("-");
        return new TabletRow(Optional.of(d.id()),
                Component.literal(d.name() + "  " + d.tag()),
                text("dinosaur.detail", d.speciesName(), position(d.lastPosition()), Math.round(d.health()),
                        Math.round(d.maxHealth()), area, d.growthPercent()),
                text("status." + status.key()), status.tone());
    }

    private static TabletRow chip(Facility facility, ChipRecord c) {
        DinosaurRecord d = facility.data().dinosaur(c.dinosaurId());
        boolean loaded = facility.liveDinosaurs().find(c.dinosaurId()).isPresent();
        String status = !c.active() ? "chip_off" : !loaded ? "out_of_range" : "control_" + c.order().name().toLowerCase(Locale.ROOT);
        Tone tone = !c.active() || !loaded ? Tone.MUTED : switch (c.order()) {
            case NONE -> Tone.NORMAL;
            case ATTACK -> Tone.ALERT;
            default -> Tone.GOOD;
        };
        return new TabletRow(Optional.of(c.dinosaurId()), Component.literal(d == null ? "?" : d.name() + "  " + d.tag()),
                d == null ? Component.empty() : text("control.detail", d.speciesName(), position(d.lastPosition()),
                        Math.round(d.health()), Math.round(d.maxHealth())),
                text("status." + status), tone);
    }

    private static List<TabletRow> infrastructure(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        for (DoorRecord door : facility.data().doors()) {
            boolean open = facility.doors().isOpen(door.id());
            String status = door.mode() == DoorMode.LOCKED ? "door_locked" : open ? "door_open" : "door_closed";
            Tone tone = door.mode() == DoorMode.LOCKED ? Tone.ALERT : open ? Tone.WARNING : Tone.GOOD;
            Component access = access(door.access());
            Component details = text("door.detail", access, door.width(), door.area().sizeY(), position(door.area().center()));
            String partner = door.airlock().map(facility.data()::door).map(DoorRecord::name).orElse(null);
            rows.add(new TabletRow(Optional.of(door.id()), Component.literal(door.name()),
                    partner == null ? details : text("door.airlock", details, partner), text("status." + status), tone));
        }
        for (ElevatorRecord elevator : facility.data().elevators()) {
            boolean moving = elevator.moving().isPresent();
            rows.add(new TabletRow(Optional.of(elevator.id()), Component.literal(elevator.name()),
                    text("elevator.detail", access(elevator.access()), facility.elevators().floors(elevator).size(), position(elevator.car().center())),
                    text(moving ? "status.elevator_moving" : "status.elevator_waiting"), moving ? Tone.WARNING : Tone.GOOD));
        }
        return rows;
    }

    static Component domeState(Facility facility, DomeRecord d) {
        return switch (d.stage()) {
            case BUILDING -> text("dome.building", facility.domes().progress(d));
            case REMOVING -> text("dome.removing", facility.domes().progress(d));
            case READY, REFITTING -> d.net() ? text("dome.sky_real") : d.sky() ? text("dome.weather_" + d.climate().sky().name().toLowerCase(Locale.ROOT)) : text("dome.sky_off");
        };
    }

    private static TabletRow dome(Facility facility, DomeRecord d) {
        Climate c = d.climate();
        boolean ready = d.stands();
        Component status = domeState(facility, d);
        boolean rough = c.sky() == DomeWeather.THUNDERSTORM || c.sky() == DomeWeather.BLIZZARD || c.sky() == DomeWeather.SANDSTORM;
        return new TabletRow(Optional.of(d.id()), Component.literal(d.name()),
                text("dome.detail", text("dome.preset_" + c.preset().name().toLowerCase(Locale.ROOT)), c.temperature(), c.humidity(),
                        d.shape().radius() * 2 + 1, d.shape().height(), position(new FacilityPos(d.dimension(), d.center().getX(), d.center().getY(), d.center().getZ()))),
                status, !ready ? Tone.WARNING : !d.sky() ? Tone.MUTED : rough ? Tone.WARNING : Tone.GOOD);
    }

    private static Component access(AccessLevel level) {
        return text("pass." + level.name().toLowerCase(Locale.ROOT));
    }

    private static TabletRow unit(Facility facility, UnitRecord u) {
        SecurityUnit live = live(facility, u);
        String activity = activity(facility, u, live);
        // Orders only reach units that are loaded or in storage, so the others cannot be selected.
        return new TabletRow(live != null || activity.equals("stored") ? Optional.of(u.id()) : Optional.empty(), Component.literal(u.name()),
                text("unit.detail", Math.round(u.battery() * 100), position(u.lastPosition())),
                text("status." + activity), tone(activity));
    }

    @Nullable
    private static SecurityUnit live(Facility facility, UnitRecord u) {
        return facility.security().units().stream().filter(unit -> unit.unitId().equals(u.id())).findFirst().orElse(null);
    }

    static String activity(Facility facility, @Nullable SecurityUnit live) {
        return live == null ? "out_of_range" : facility.security().assignmentOf(live.unitId()).isPresent() ? "responding" : live.activity();
    }

    static String activity(Facility facility, UnitRecord unit, @Nullable SecurityUnit live) {
        return live == null && facility.storage().isStored(unit.id()) ? "stored" : activity(facility, live);
    }

    static Tone tone(String activity) {
        return switch (activity) {
            case "out_of_range", "standby", "stored" -> Tone.MUTED;
            case "responding", "low_battery" -> Tone.WARNING;
            case "no_power" -> Tone.ALERT;
            case "charging", "returning", "following", "convoy", "driven", "driving", "transporting" -> Tone.NORMAL;
            default -> Tone.GOOD;
        };
    }

    private static TabletRow incident(Facility facility, Incident i) {
        DinosaurRecord d = facility.data().dinosaur(i.dinosaurId());
        String name = d == null ? "?" : d.name();
        Tone tone = i.state() == Incident.State.RESPONDING ? Tone.WARNING : Tone.ALERT;
        return new TabletRow(Optional.of(i.dinosaurId()), text(i.sedate() ? "incident.sedate" : i.ordered() ? "incident.transfer" : "incident.title", name),
                text("incident.detail", i.crew().size(), i.totalRequired(), position(i.position())),
                text("incident." + (i.state() == Incident.State.RESPONDING && i.transportWanted() ? "transport" : i.state().name().toLowerCase(Locale.ROOT))), tone);
    }

    // --- Medical care ---

    /** Patients first, then the bays, then what happened. */
    private static List<TabletRow> medical(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        facility.data().cases().stream().sorted(Comparator.comparing((MedicalCase c) -> !c.isActive()).thenComparing(Comparator.comparing(MedicalCase::worst).reversed()))
                .forEach(c -> rows.add(medicalCase(facility, c)));
        for (BayRecord bay : facility.data().bays()) {
            boolean equipped = facility.bays().isEquipped(bay);
            String patient = facility.bays().patient(bay.id()).map(c -> facility.data().dinosaur(c.dinosaurId())).map(DinosaurRecord::name).orElse(null);
            rows.add(new TabletRow(Optional.empty(), Component.literal(bay.name()),
                    text("bay.detail", facility.bays().devices(bay, DeviceRecord.Type.ARM).size(), facility.bays().supplies(bay) < 0 ? "?" : facility.bays().supplies(bay), bay.floor().sizeX(), bay.floor().sizeZ()),
                    patient != null ? text("bay.taken", patient) : text(equipped ? "bay.free" : "bay.no_arm"), patient != null ? Tone.WARNING : equipped ? Tone.GOOD : Tone.MUTED));
        }
        List<HistoryEntry> history = new ArrayList<>(facility.data().medicalHistory());
        for (int i = history.size() - 1; i >= 0 && i >= history.size() - HISTORY_ROWS; i--) {
            HistoryEntry entry = history.get(i);
            rows.add(new TabletRow(Optional.empty(), Component.literal(entry.name()), text("history." + entry.event(), entry.args().toArray()),
                    text("log.time", entry.gameTime() / 24000 + 1, clock(entry.gameTime())), Tone.MUTED));
        }
        return rows;
    }

    private static TabletRow medicalCase(Facility facility, MedicalCase c) {
        DinosaurRecord d = facility.data().dinosaur(c.dinosaurId());
        if (d == null) {
            return new TabletRow(Optional.empty(), Component.literal("?"), Component.empty(), Component.empty(), Tone.MUTED);
        }
        Component place = c.bay().map(facility.data()::bay).map(bay -> (Component) Component.literal(bay.name()))
                .or(() -> c.stay().map(facility.data()::area).map(area -> (Component) Component.literal(area.name())))
                .orElseGet(() -> Component.literal(position(d.lastPosition())));
        Component doing;
        if (!c.hold().isEmpty()) {
            doing = text("care.hold_" + c.hold());
        } else if (c.stage() == Stage.RECOVERING || c.stage() == Stage.QUARANTINED) {
            doing = text("care.time_left", facility.medical().secondsLeft(c));
        } else {
            String crew = facility.security().incident(c.dinosaurId()).filter(i -> i.care().isPresent() || i.sedate()).map(i -> facility.data().units().stream()
                    .filter(u -> i.crew().contains(u.id())).map(UnitRecord::name).collect(Collectors.joining(", "))).orElse("");
            doing = crew.isEmpty() ? text("triage." + c.worst().name().toLowerCase(Locale.ROOT)) : Component.literal(crew);
        }
        return new TabletRow(Optional.of(d.id()), Component.literal(d.name() + "  " + d.tag()),
                text("care.detail", Math.round(d.health()), Math.round(d.maxHealth()), place, doing),
                text("status." + careStatus(c)), tone(c));
    }

    /** Nobody examines it while it still waits for something. */
    private static String careStatus(MedicalCase c) {
        return c.stage() == Stage.EXAMINING && !c.hold().isEmpty() ? "care_needed" : "care_" + c.stage().name().toLowerCase(Locale.ROOT);
    }

    private static Tone tone(MedicalCase c) {
        return switch (c.stage()) {
            case WAITING -> Tone.ALERT;
            case EXAMINING, FIRST_AID, TRANSPORT, MOVING -> Tone.WARNING;
            case TREATMENT, RECOVERING, QUARANTINED -> Tone.NORMAL;
            case READY -> Tone.GOOD;
            case DISMISSED -> Tone.MUTED;
        };
    }

    private static TabletRow area(Facility facility, ContainmentArea a) {
        List<DinosaurRecord> assigned = facility.areas().residents(a.id());
        long loose = loose(facility, assigned);
        return new TabletRow(Optional.of(a.id()), Component.literal(a.name()),
                text("area.detail", assigned.size(), a.maxX() - a.minX() + 1, a.maxZ() - a.minZ() + 1,
                        a.minX() + ", " + a.minY() + ", " + a.minZ(),
                        text(a.purpose() == AreaPurpose.PADDOCK ? "response.area_" + a.response().name().toLowerCase(Locale.ROOT) : "area.is_" + a.purpose().name().toLowerCase(Locale.ROOT))),
                loose > 0 ? text("area.breach", loose) : text(a.sealed() ? "status.sealed" : "status.secure"), tone(a, loose));
    }

    static long loose(Facility facility, List<DinosaurRecord> residents) {
        return residents.stream().filter(d -> facility.security().incident(d.id()).filter(i -> !i.ordered()).isPresent()).count();
    }

    private static Tone tone(ContainmentArea area, long loose) {
        return loose > 0 ? Tone.ALERT : area.sealed() ? Tone.WARNING : Tone.GOOD;
    }

    public static Boundary boundary(Facility facility, ContainmentArea a) {
        return Boundary.of(a, facility.areas().domeOf(a.id()).isPresent(), tone(a, loose(facility, facility.areas().residents(a.id()))));
    }

    /** Dinosaurs with a transmitter, and all units. */
    private static MapData map(Facility facility, String dimension) {
        List<MapData.Marker> markers = new ArrayList<>();
        for (UnitRecord u : facility.data().units()) {
            if (u.lastPosition().dimension().equals(dimension)) {
                SecurityUnit live = live(facility, u);
                String activity = activity(facility, u, live);
                markers.add(marker(u.id(), MapData.Kind.UNIT, u.name(), Math.round(u.battery() * 100) + "%", activity, u.lastPosition(), tone(activity), live != null));
            }
        }
        for (VehicleRecord v : facility.data().vehicles()) {
            if (v.position().dimension().equals(dimension)) {
                markers.add(marker(v.id(), MapData.Kind.VEHICLE, v.name(), v.model().label(), "vehicle", v.position(), Tone.NORMAL, facility.chauffeur().live(v).isPresent()));
            }
        }
        for (TrackerRecord tracker : facility.data().trackers()) {
            DinosaurRecord d = facility.data().dinosaur(tracker.dinosaurId());
            if (d != null && d.alive() && d.lastPosition().dimension().equals(dimension)) {
                Status status = status(facility, d);
                markers.add(marker(d.id(), MapData.Kind.DINOSAUR, d.name(), d.speciesName(), status.key(), d.lastPosition(), status.tone(),
                        facility.liveDinosaurs().find(d.id()).isPresent()));
            }
        }
        // The last ones are drawn on top, and those are the dinosaurs.
        List<MapData.Marker> shown = markers.size() > MAX_ROWS ? markers.subList(markers.size() - MAX_ROWS, markers.size()) : markers;
        List<Boundary> borders = new ArrayList<>(facility.data().areas().stream().filter(a -> a.dimension().equals(dimension)).limit(MAX_ROWS).map(a -> boundary(facility, a)).toList());
        for (CollarRecord collar : facility.data().collars()) {
            DinosaurRecord d = facility.data().dinosaur(collar.dinosaur());
            if (collar.on() && d != null && collar.home().dimension().equals(dimension) && borders.size() < 2 * MAX_ROWS) {
                int x = (int) Math.floor(collar.home().x());
                int z = (int) Math.floor(collar.home().z());
                int y = (int) Math.floor(collar.home().y());
                borders.add(new Boundary(d.name(), true, x - collar.radius(), y, z - collar.radius(), x + collar.radius(), y, z + collar.radius(), Tone.MUTED));
            }
        }
        return new MapData(dimension, List.copyOf(shown), List.copyOf(borders), floors(facility, dimension));
    }

    /** Where doors, elevators and domes say that there is a floor. What lies closer than three blocks is one. */
    static List<Integer> floors(Facility facility, String dimension) {
        TreeMap<Integer, Integer> heights = new TreeMap<>();
        facility.data().doors().stream().filter(door -> door.area().dimension().equals(dimension)).forEach(door -> heights.merge(door.area().min().getY(), 1, Integer::sum));
        facility.data().devices(DeviceRecord.Type.FLOOR).stream().filter(device -> device.dimension().equals(dimension))
                .forEach(device -> heights.merge(device.pos().getY() + 1, 3, Integer::sum));
        facility.domes().all().stream().filter(dome -> dome.dimension().equals(dimension)).forEach(dome -> heights.merge(dome.center().getY(), 1, Integer::sum));
        List<Integer> floors = new ArrayList<>();
        while (!heights.isEmpty()) {
            int lowest = heights.firstKey();
            // The height most of them agree on.
            floors.add(heights.headMap(lowest + 3).entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey());
            heights.headMap(lowest + 3).clear();
        }
        return floors;
    }

    private static MapData.Marker marker(UUID id, MapData.Kind kind, String name, String detail, String status, FacilityPos p, Tone tone, boolean live) {
        return new MapData.Marker(id, kind, name, detail, status, (int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()), tone, live);
    }

    static Optional<DinosaurProfile> profile(Facility facility, UUID id, AccessLevel access) {
        DinosaurRecord d = facility.data().dinosaur(id);
        if (d == null) {
            return Optional.empty();
        }
        String stage = facility.liveDinosaurs().find(id).map(entity -> facility.gateway().read(entity).growthStage()).orElse("");
        TrackerRecord tracker = facility.data().tracker(id);
        List<DinosaurProfile.AreaChoice> areas = facility.data().areas().stream().limit(MAX_ROWS)
                .map(a -> new DinosaurProfile.AreaChoice(a.id(), a.name(), facility.areas().residents(a.id()).size())).toList();
        return Optional.of(new DinosaurProfile(id, d.name(), d.tag(), d.speciesId(), d.speciesName(),
                new DinosaurProfile.Body(d.health(), d.maxHealth(), d.growthPercent(), d.asleep(), d.alive(), stage), status(facility, d).key(),
                tracker != null, facility.displays().chip(id), d.areaId(), d.lastPosition(), d.lastSeen(),
                tracker == null ? List.of() : tracker.trail(), areas, access,
                new DinosaurProfile.Mind(facility.behavior().isOn(), Math.round(facility.behavior().mood(id).stress()), facility.behavior().mood(id).level().key(),
                        facility.behavior().isMarine(d) ? "" : Habitat.of(d.speciesId()).name().toLowerCase(Locale.ROOT), facility.behavior().mood(id).studied() ? facility.behavior().mood(id).temperament().key() : "unknown")));
    }

    static Optional<AreaProfile> areaProfile(Facility facility, UUID id, AccessLevel access) {
        ContainmentArea a = facility.data().area(id);
        if (a == null) {
            return Optional.empty();
        }
        List<AreaProfile.Resident> residents = facility.areas().residents(id).stream().limit(MAX_ROWS).map(d -> {
            Status status = status(facility, d);
            return new AreaProfile.Resident(d.id(), d.name(), d.speciesName(), status.key(), status.tone());
        }).toList();
        List<AreaProfile.DoorChoice> doors = facility.data().doors().stream().filter(door -> door.area().dimension().equals(a.dimension()))
                .map(door -> new AreaProfile.DoorChoice(door.id(), door.name(),
                        (int) Math.sqrt(a.box().distanceToSqr(door.area().box().getCenter())), a.doors().contains(door.id())))
                .filter(door -> door.linked() || door.distance() <= DOORS_NEARBY)
                .sorted(Comparator.comparing((AreaProfile.DoorChoice door) -> !door.linked()).thenComparing(AreaProfile.DoorChoice::distance)
                        .thenComparing(AreaProfile.DoorChoice::name))
                .limit(MAX_DOORS).toList();
        return Optional.of(new AreaProfile(id, boundary(facility, a), a.response(), a.sealed(), a.purpose(), residents, doors, facility.inspections().inspectors(id).size(), access));
    }

    // --- Supplies and settings ---

    private static List<TabletRow> barriers(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        for (Fences.Wall wall : facility.fences().walls()) {
            rows.add(new TabletRow(Optional.of(wall.id()), text("barriers.wall", rows.size() + 1),
                    text("barriers.wall_detail", wall.drones(), wall.length(), "%d, %d".formatted((int) wall.middle().x, (int) wall.middle().z)),
                    text(wall.stands() ? "barriers.up" : "barriers.forming"), wall.stands() ? Tone.GOOD : Tone.NORMAL));
        }
        for (Incident incident : facility.fences().rings()) {
            DinosaurRecord dinosaur = facility.data().dinosaur(incident.dinosaurId());
            rows.add(new TabletRow(Optional.of(incident.dinosaurId()), text("barriers.ring", dinosaur == null ? "?" : dinosaur.name()),
                    text("barriers.ring_detail", incident.crewCount(UnitType.DRONE)), text("barriers.active"), Tone.WARNING));
        }
        for (SeaWall wall : facility.data().seaWalls()) {
            if (wall.gate()) {
                rows.add(new TabletRow(Optional.of(wall.id()), text("barriers.sea_gate"),
                        text("barriers.sea_detail", (int) Math.round(wall.length()), "%d, %d".formatted((wall.a().getX() + wall.b().getX()) / 2, (wall.a().getZ() + wall.b().getZ()) / 2)),
                        text(wall.open() ? "barriers.open" : "barriers.shut"), wall.open() ? Tone.WARNING : Tone.GOOD));
            }
        }
        int walls = (int) facility.data().seaWalls().stream().filter(wall -> !wall.gate()).count();
        if (walls > 0) {
            rows.add(new TabletRow(Optional.empty(), text("barriers.sea_walls", walls), text("barriers.sea_about"), text("barriers.up"), Tone.GOOD));
        }
        return rows;
    }

    /** The one that feels worst comes first. */
    private static List<TabletRow> behavior(Facility facility) {
        if (!facility.behavior().isOn()) {
            return List.of(new TabletRow(Optional.empty(), text("behavior.off"), text("behavior.off.about"), text("setting.value_off"), Tone.MUTED));
        }
        return facility.data().dinosaurs().stream().filter(DinosaurRecord::alive)
                .sorted(Comparator.comparingDouble((DinosaurRecord d) -> -facility.behavior().mood(d.id()).stress()).thenComparing(DinosaurRecord::name)).map(d -> {
                    Mood mood = facility.behavior().mood(d.id());
                    MutableComponent detail = Component.empty().append(facility.behavior().activity(d.id()).map(a -> (Component) text("behavior.does_" + a)).orElseGet(() -> causes(facility, d)));
                    detail.append(" | ").append(text("behavior.likes", likes(facility, d))).append(" | ").append(character(mood));
                    CollarRecord collar = facility.data().collar(d.id());
                    if (collar != null) {
                        detail.append(" | ").append(collar.on() ? text("behavior.collar", collar.radius()) : text("behavior.collar_off"));
                    }
                    if (mood.lessons() > 0) {
                        detail.append(" | ").append(mood.isTrained() ? text("behavior.trained") : text("behavior.lessons", mood.lessons(), Mood.TRAINED));
                    }
                    return new TabletRow(Optional.of(d.id()), Component.literal(d.name() + "  ").append(d.speciesName()), detail,
                            text("behavior.stress", text("behavior.level_" + mood.level().key()), Math.round(mood.stress())), switch (mood.level()) {
                                case CALM -> Tone.GOOD;
                                case UNEASY -> Tone.NORMAL;
                                case STRESSED -> Tone.WARNING;
                                case DISTRESSED -> Tone.ALERT;
                            });
                }).toList();
    }

    private static Component causes(Facility facility, DinosaurRecord d) {
        List<Comfort.Strain> strains = facility.behavior().strains(d.id());
        if (strains.isEmpty()) {
            return text(facility.liveDinosaurs().find(d.id()).isEmpty() ? "status.out_of_range" : "behavior.fine");
        }
        MutableComponent text = Component.empty();
        for (int i = 0; i < Math.min(3, strains.size()); i++) {
            text.append(i == 0 ? "" : ", ").append(text("behavior.cause_" + strains.get(i).cause().key()));
        }
        return text;
    }

    private static Component likes(Facility facility, DinosaurRecord d) {
        return facility.behavior().isMarine(d) ? text("behavior.water") : text("dome.preset_" + Habitat.of(d.speciesId()).name().toLowerCase(Locale.ROOT));
    }

    private static Component character(Mood mood) {
        return text("behavior.is_" + (mood.studied() ? mood.temperament().key() : "unknown"));
    }

    private static List<TabletRow> vehicles(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        for (VehicleRecord vehicle : facility.data().vehicles()) {
            String status = facility.convoys().isMember(vehicle.id()) ? "convoy" : facility.chauffeur().status(vehicle);
            rows.add(new TabletRow(Optional.of(vehicle.id()), Component.literal(vehicle.name()),
                    text("vehicles.detail", Component.translatable(vehicle.model().translationKey()), vehicle.model().seats().size(), position(vehicle.position())),
                    text("vehicles." + status), status.equals("parked") ? Tone.GOOD : Tone.NORMAL));
        }
        return rows;
    }

    private static List<TabletRow> supply(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        rows.add(plane(facility));
        for (DeviceRecord.Type type : List.of(DeviceRecord.Type.DEPOT, DeviceRecord.Type.FEEDER, DeviceRecord.Type.CABINET, DeviceRecord.Type.GENERATOR, DeviceRecord.Type.WORKBENCH, DeviceRecord.Type.TROUGH, DeviceRecord.Type.BEACON)) {
            int number = 0;
            for (DeviceRecord device : facility.data().devices(type)) {
                number++;
                String key = type.name().toLowerCase(Locale.ROOT);
                Component place = Component.literal("%d, %d, %d".formatted(device.pos().getX(), device.pos().getY(), device.pos().getZ()));
                Container box = facility.supplies().box(device).orElse(null);
                if (type == DeviceRecord.Type.TROUGH || type == DeviceRecord.Type.BEACON) {
                    rows.add(new TabletRow(Optional.empty(), text("supply." + key, number), place, text("supply.ready"), Tone.GOOD));
                    continue;
                }
                String keeper = facility.supplies().keeper(device).map(unit -> facility.data().unit(unit).name()).orElse(null);
                MutableComponent stock = Component.empty();
                int kinds = 0;
                boolean low = facility.supplies().needs().stream().anyMatch(need -> need.place().equals(device));
                boolean depot = type == DeviceRecord.Type.DEPOT;
                // Nobody is there, but the facility remembers what was in a depot.
                Map<Item, Integer> contents = box != null ? Supplies.stock(box) : depot ? facility.supplies().lastSeen(device).orElse(null) : null;
                if (contents != null) {
                    for (Map.Entry<Item, Integer> entry : contents.entrySet()) {
                        stock.append(kinds++ > 0 ? ", " : "").append(entry.getValue() + " ").append(entry.getKey().getDescription());
                    }
                }
                if (depot && (facility.supplies().isRequested(device) || contents != null && facility.supplies().isFed(device))) {
                    boolean coming = facility.supplies().isRequested(device);
                    rows.add(new TabletRow(Optional.of(Supplies.id(device)), text("supply." + key, number), text("supply.detail", place, contents == null ? text("supply.unknown") : kinds == 0 ? text("supply.nothing") : stock),
                            text(coming ? "supply.coming" : "supply.by_robots"), coming ? Tone.NORMAL : kinds == 0 ? Tone.WARNING : Tone.GOOD));
                    continue;
                }
                rows.add(new TabletRow(depot || type == DeviceRecord.Type.FEEDER ? Optional.of(Supplies.id(device)) : Optional.empty(), keeper == null ? text("supply." + key, number) : text("supply.kept", text("supply." + key, number), keeper),
                        text("supply.detail", place, contents == null ? text("supply.unknown") : kinds == 0 ? text("supply.nothing") : stock),
                        text(box == null ? "status.out_of_range" : low ? "supply.low" : kinds == 0 ? "supply.empty" : "supply.stocked"),
                        box == null ? Tone.MUTED : low ? Tone.WARNING : kinds == 0 ? Tone.MUTED : Tone.GOOD));
            }
        }
        return rows;
    }

    private static TabletRow plane(Facility facility) {
        SeaplaneEntity plane = facility.flights().plane().orElse(null);
        Component when;
        if (facility.data().devices(DeviceRecord.Type.BEACON).isEmpty()) {
            when = text("supply.no_beacon");
        } else if (!facility.data().settings().supplyFlights()) {
            when = text("supply.only_called");
        } else {
            long next = Math.max(facility.data().nextFlight(), facility.now());
            when = text("supply.next", text("log.time", next / 24000 + 1, clock(next)));
        }
        return new TabletRow(Optional.empty(), text("supply.plane"), when, text("supply.plane_" + (plane == null ? "away" : plane.phase().name().toLowerCase(Locale.ROOT))),
                plane == null ? Tone.MUTED : Tone.NORMAL);
    }

    private static List<TabletRow> power(Facility facility) {
        boolean wanted = facility.data().settings().power();
        List<TabletRow> rows = new ArrayList<>();
        rows.add(new TabletRow(Optional.empty(), text("power.title"), text(wanted ? "power.wanted" : "power.not_wanted"), text(wanted ? "setting.value_on" : "setting.value_off"), wanted ? Tone.GOOD : Tone.MUTED));
        for (GridRecord grid : facility.power().grids()) {
            GridRecord.State state = grid.state();
            String status = !wanted ? "idle" : state.on() ? state.supply() < state.demand() ? "on_battery" : "on" : "dark";
            rows.add(new TabletRow(Optional.of(grid.id()), text("power.grid", grid.number()),
                    text("power.detail", state.supply(), state.demand(), grid.percent(), state.fuelled(), grid.generators().size(), state.sun(), grid.panels().size(), grid.distributors().size()),
                    text("power." + status), switch (status) {
                        case "on" -> Tone.GOOD;
                        case "on_battery" -> Tone.WARNING;
                        case "dark" -> Tone.ALERT;
                        default -> Tone.MUTED;
                    }));
        }
        return rows;
    }

    private static List<TabletRow> settings(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        for (Setting setting : Setting.values()) {
            String value = facility.data().settings().value(setting);
            rows.add(new TabletRow(Optional.of(setting.id()), text("setting." + setting.key()), text("setting." + setting.key() + ".about"),
                    setting == Setting.SUPPLY_DAYS ? text("setting.days", value) : text("setting.value_" + value), value.equals("off") ? Tone.MUTED : Tone.GOOD));
        }
        return rows;
    }

    // --- Research and administration ---

    private static List<TabletRow> research(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        LabRecord lab = facility.laboratory().record();
        boolean wanted = facility.data().settings().lab().research();
        List<DeviceRecord> analyzers = facility.data().devices(DeviceRecord.Type.ANALYZER);
        boolean working = facility.laboratory().isWorking();
        rows.add(new TabletRow(Optional.empty(), text("lab.title"), wanted ? text("lab.detail", analyzers.size(), lab.samples().values().stream().mapToInt(Integer::intValue).sum(), lab.samples().size()) : text("lab.not_wanted"),
                !wanted ? text("setting.value_off") : analyzers.isEmpty() ? text("lab.no_analyzer") : !working ? text("lab.no_power") : text("lab.points", lab.points()), !wanted ? Tone.MUTED : working ? Tone.GOOD : Tone.WARNING));
        for (Project project : Project.values()) {
            Component name = text("project." + project.key());
            Component about = text("project." + project.key() + ".about");
            if (facility.laboratory().knows(project)) {
                rows.add(new TabletRow(Optional.empty(), name, about, text("lab.known"), Tone.GOOD));
            } else if (lab.current().filter(project::equals).isPresent()) {
                rows.add(new TabletRow(Optional.empty(), name, about, working ? text("lab.progress", lab.progress() * 100 / LabRecord.WORK) : text("lab.paused"), working ? Tone.NORMAL : Tone.WARNING));
            } else {
                Component status = switch (lab.check(project)) {
                    case NEEDS_OTHER -> text("lab.needs_other", text("project." + project.after.key()));
                    case NEEDS_SPECIES -> project.species == 1 ? text("lab.needs_sample") : text("lab.needs_species", project.species);
                    default -> text("lab.costs", project.cost);
                };
                rows.add(new TabletRow(Optional.of(project.id()), name, about, status, lab.check(project) == LabRecord.Answer.STARTED ? Tone.NORMAL : Tone.MUTED));
            }
        }
        facility.data().species().stream().sorted(Comparator.comparing(SpeciesRecord::name)).forEach(s -> rows.add(species(facility, s)));
        return rows;
    }

    private static List<TabletRow> workshop(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        List<DeviceRecord> benches = facility.data().devices(DeviceRecord.Type.WORKBENCH);
        long ready = benches.stream().filter(facility.power()::isOn).count();
        List<Container> boxes = benches.stream().map(facility.supplies()::box).flatMap(Optional::stream).toList();
        int parts = boxes.stream().mapToInt(box -> box.countItem(ModItems.REPAIR_PARTS.get())).sum();
        boolean far = boxes.isEmpty() && !benches.isEmpty();
        rows.add(new TabletRow(Optional.empty(), text("workshop.title"), benches.isEmpty() ? text("workshop.no_bench") : far ? text("supply.unknown") : text("workshop.detail", benches.size(), parts),
                benches.isEmpty() ? Component.empty() : text(ready == 0 ? "lab.no_power" : far ? "status.out_of_range" : parts == 0 ? "workshop.no_parts" : "supply.ready"), ready > 0 && parts > 0 ? Tone.GOOD : ready > 0 && far ? Tone.MUTED : Tone.WARNING));
        for (UnitRecord unit : facility.data().units()) {
            MachineRecord machine = facility.workshop().machine(unit.id());
            MutableComponent built = Component.empty();
            for (Upgrade upgrade : machine.upgrades()) {
                built.append(built.getSiblings().isEmpty() ? "" : ", ").append(text("upgrade." + upgrade.key()));
            }
            Component detail = text("workshop.unit", Math.round(machine.health() * 100), Math.round(machine.wear() * 100), machine.upgrades().isEmpty() ? text("workshop.no_upgrades") : built);
            boolean poor = machine.needsRepair();
            boolean there = "in_workshop".equals(activity(facility, unit, live(facility, unit)));
            Component status = there ? text("status.in_workshop") : poor ? text("workshop.needs_repair") : machine.ordered().map(u -> text("workshop.waits", text("upgrade." + u.key()))).orElse(text("workshop.fine"));
            rows.add(new TabletRow(Optional.of(unit.id()), Component.literal(unit.name()), detail, status, there || !poor && machine.ordered().isPresent() ? Tone.NORMAL : poor ? Tone.WARNING : Tone.GOOD));
        }
        return rows;
    }

    /** What is known about a species, and how those that live here are doing. */
    private static TabletRow species(Facility facility, SpeciesRecord s) {
        List<DinosaurRecord> here = facility.data().dinosaurs().stream().filter(d -> d.alive() && d.speciesId().equals(s.species())).toList();
        double health = here.stream().filter(d -> d.maxHealth() > 0).mapToDouble(d -> d.health() / d.maxHealth()).average().orElse(0);
        double growth = here.stream().mapToInt(DinosaurRecord::growthPercent).average().orElse(0);
        Component state = here.isEmpty() ? text("research.none_here") : text("research.here", here.size(), Math.round(health * 100), Math.round(growth));
        return new TabletRow(Optional.empty(), Component.literal(s.name()),
                text("research.detail", text("research.habitat_" + s.habitat()), "%.1f".formatted(s.width()), "%.1f".formatted(s.height()), Math.round(s.health()), state),
                text("research.scans", facility.data().lab().knowledge(s.species()), s.registered(), s.scans()), here.isEmpty() ? Tone.MUTED : health < 0.5 ? Tone.WARNING : Tone.GOOD);
    }

    private static List<TabletRow> records(Facility facility) {
        FacilityData data = facility.data();
        List<TabletRow> rows = new ArrayList<>();
        List<DinosaurRecord> alive = data.dinosaurs().stream().filter(DinosaurRecord::alive).toList();
        List<IncidentReport> reports = new ArrayList<>(data.reports());
        long escapes = reports.stream().filter(r -> r.kind().equals("escape")).count();
        long secured = reports.stream().filter(r -> r.outcome().equals("secured")).count();
        double time = reports.stream().filter(r -> r.outcome().equals("secured")).mapToLong(IncidentReport::seconds).average().orElse(0);
        rows.add(statistic("dinosaurs", alive.size(), data.dinosaurs().size() - alive.size(), Math.round(alive.stream().filter(d -> d.maxHealth() > 0)
                .mapToDouble(d -> d.health() / d.maxHealth()).average().orElse(0) * 100), Math.round(alive.stream().mapToInt(DinosaurRecord::growthPercent).average().orElse(0))));
        rows.add(statistic("incidents", escapes, secured, Math.round(time)));
        rows.add(statistic("buildings", data.areas().size(), data.domes().size(), data.doors().size(), data.elevators().size(), data.cameras().size()));
        for (int i = reports.size() - 1; i >= 0 && rows.size() < HISTORY_ROWS; i--) {
            IncidentReport r = reports.get(i);
            Tone tone = r.outcome().equals("lost") ? Tone.ALERT : r.cleared() ? Tone.MUTED : Tone.WARNING;
            rows.add(new TabletRow(Optional.empty(), text("report.title", text("report." + r.kind()), r.name()),
                    text("report.detail", text("log.time", r.openedAt() / 24000 + 1, clock(r.openedAt())), r.seconds(), r.units(), r.x() + ", " + r.y() + ", " + r.z()),
                    text("report." + r.outcome()), tone));
        }
        for (UnitRecord u : data.units()) {
            ServiceRecord s = facility.archive().service(u.id());
            String activity = activity(facility, u, live(facility, u));
            Component last = s.lastCharge() == 0 ? text("service.never") : text("log.time", s.lastCharge() / 24000 + 1, clock(s.lastCharge()));
            rows.add(new TabletRow(Optional.empty(), text("service.title", u.name()), text("service.detail", s.missions(), s.charges(), last, Math.round(u.battery() * 100)),
                    text("status." + activity), tone(activity)));
        }
        return rows;
    }

    private static TabletRow statistic(String key, Object... values) {
        return new TabletRow(Optional.empty(), text("statistic." + key), text("statistic." + key + "_detail", values), Component.empty(), Tone.NORMAL);
    }

    /** Everybody with access, and everybody who is here and could get it. */
    private static List<TabletRow> personnel(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        for (PersonnelRecord p : facility.data().personnel()) {
            boolean online = facility.server().getPlayerList().getPlayer(p.playerId()) != null;
            rows.add(person(p.playerId(), p.name(), p.level(), online ? "online" : "offline"));
        }
        for (ServerPlayer player : facility.server().getPlayerList().getPlayers()) {
            if (facility.data().person(player.getUUID()) == null) {
                AccessLevel level = facility.accessOf(player);
                rows.add(person(player.getUUID(), player.getGameProfile().getName(), level, level == AccessLevel.NONE ? "visitor" : "operator"));
            }
        }
        return rows;
    }

    private static TabletRow person(UUID id, String name, AccessLevel level, String where) {
        return new TabletRow(Optional.of(id), Component.literal(name), text("person." + where), access(level), switch (level) {
            case NONE -> Tone.MUTED;
            case STAFF -> Tone.NORMAL;
            case SECURITY -> Tone.GOOD;
            case ADMIN -> Tone.WARNING;
        });
    }

    private static List<TabletRow> log(Facility facility, int limit) {
        List<LogEntry> entries = new ArrayList<>(facility.data().log());
        List<TabletRow> rows = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && rows.size() < limit; i--) {
            LogEntry entry = entries.get(i);
            Tone tone = switch (entry.severity()) {
                case INFO -> Tone.NORMAL;
                case WARNING -> Tone.WARNING;
                case ALERT -> Tone.ALERT;
            };
            rows.add(new TabletRow(Optional.empty(), Component.translatable(entry.key(), entry.args().toArray()),
                    text("log.time", entry.gameTime() / 24000 + 1, clock(entry.gameTime())), Component.empty(), tone));
        }
        return rows;
    }

    /** Minecraft days start at 06:00. */
    private static String clock(long gameTime) {
        long minutes = (gameTime % 24000) * 60 / 1000 + 6 * 60;
        return "%02d:%02d".formatted(minutes / 60 % 24, minutes % 60);
    }

    private static String position(FacilityPos p) {
        return "%d, %d, %d".formatted((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("tablet.mantahcorp." + key, args);
    }

    private TabletViews() {}
}
