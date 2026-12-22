package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.log.LogEntry;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.tablet.TabletRow.Tone;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Turns facility state into tablet pages. Runs on the server. */
final class TabletViews {
    private static final int DASHBOARD_LOG_ROWS = 20;
    /** Bounds the packet size on very large facilities. */
    private static final int MAX_ROWS = 500;

    static TabletView build(Facility facility, TabletSection section, AccessLevel access) {
        FacilityData data = facility.data();
        List<TabletRow> rows = switch (section) {
            case DASHBOARD -> dashboard(facility);
            case DINOSAURS -> data.dinosaurs().stream().map(d -> dinosaur(facility, d)).toList();
            case CONTROL -> data.chips().stream().map(c -> chip(facility, c)).toList();
            case UNITS -> data.units().stream().map(u -> unit(facility, u)).toList();
            case INFRASTRUCTURE -> infrastructure(facility);
            case DOMES -> data.domes().stream().map(d -> dome(facility, d)).toList();
            case ALERTS -> facility.security().incidents().stream().map(i -> incident(facility, i)).toList();
            case PADDOCKS -> data.areas().stream().map(a -> area(facility, a)).toList();
            case ACTIVITY -> log(facility, MAX_ROWS);
        };
        if (rows.size() > MAX_ROWS) {
            rows = rows.subList(0, MAX_ROWS);
        }
        return new TabletView(section, access, facility.security().automaticResponse(), data.lockdown(), data.dinosaurs().size(),
                data.units().size(), data.areas().size(), facility.security().incidents().size(), rows);
    }

    private static List<TabletRow> dashboard(Facility facility) {
        List<TabletRow> rows = new ArrayList<>();
        facility.security().incidents().forEach(i -> rows.add(incident(facility, i)));
        rows.addAll(log(facility, DASHBOARD_LOG_ROWS));
        return rows;
    }

    private static TabletRow dinosaur(Facility facility, DinosaurRecord d) {
        String status;
        Tone tone;
        if (!d.alive()) {
            status = "deceased";
            tone = Tone.MUTED;
        } else if (facility.security().incident(d.id()).filter(Incident::quiet).isPresent()) {
            status = "transport";
            tone = Tone.WARNING;
        } else if (facility.security().incident(d.id()).isPresent()) {
            status = "escaped";
            tone = Tone.ALERT;
        } else if (facility.liveDinosaurs().find(d.id()).isEmpty()) {
            status = "out_of_range";
            tone = Tone.MUTED;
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
        String area = d.areaId().map(facility.data()::area).map(ContainmentArea::name).orElse("-");
        return new TabletRow(Optional.of(d.id()),
                Component.literal(d.name() + "  " + d.tag()),
                text("dinosaur.detail", d.speciesName(), position(d.lastPosition()), Math.round(d.health()),
                        Math.round(d.maxHealth()), area, d.growthPercent()),
                text("status." + status), tone);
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

    private static TabletRow dome(Facility facility, DomeRecord d) {
        Climate c = d.climate();
        boolean ready = d.stage() == DomeRecord.Stage.READY;
        Component status = switch (d.stage()) {
            case BUILDING -> text("dome.building", facility.domes().progress(d));
            case REMOVING -> text("dome.removing", facility.domes().progress(d));
            case READY -> d.sky() ? text("dome.weather_" + c.sky().name().toLowerCase(Locale.ROOT)) : text("dome.sky_off");
        };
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
        SecurityUnit live = facility.security().units().stream()
                .filter(unit -> unit.unitId().equals(u.id())).findFirst().orElse(null);
        String activity = live == null ? "out_of_range"
                : facility.security().assignmentOf(u.id()).isPresent() ? "responding" : live.activity();
        Tone tone = switch (activity) {
            case "out_of_range", "standby" -> Tone.MUTED;
            case "responding", "low_battery" -> Tone.WARNING;
            case "no_power" -> Tone.ALERT;
            case "no_driver" -> Tone.MUTED;
            case "charging", "returning", "following", "driven", "driving", "transporting" -> Tone.NORMAL;
            default -> Tone.GOOD;
        };
        // Orders only reach loaded units, so the others cannot be selected.
        return new TabletRow(Optional.ofNullable(live).map(SecurityUnit::unitId), Component.literal(u.name()),
                text("unit.detail", Math.round(u.battery() * 100), position(u.lastPosition())),
                text("status." + activity), tone);
    }

    private static TabletRow incident(Facility facility, Incident i) {
        DinosaurRecord d = facility.data().dinosaur(i.dinosaurId());
        String name = d == null ? "?" : d.name();
        Tone tone = i.state() == Incident.State.RESPONDING ? Tone.WARNING : Tone.ALERT;
        return new TabletRow(Optional.of(i.dinosaurId()), text("incident.title", name),
                text("incident.detail", i.crew().size(), i.totalRequired(), position(i.position())),
                text("incident." + (i.state() == Incident.State.RESPONDING && i.transportWanted() ? "transport" : i.state().name().toLowerCase(Locale.ROOT))), tone);
    }

    private static TabletRow area(Facility facility, ContainmentArea a) {
        List<DinosaurRecord> assigned = facility.data().dinosaurs().stream()
                .filter(d -> d.alive() && d.areaId().filter(a.id()::equals).isPresent()).toList();
        long loose = assigned.stream().filter(d -> facility.security().incident(d.id()).isPresent()).count();
        return new TabletRow(Optional.of(a.id()), Component.literal(a.name()),
                text("area.detail", assigned.size(), a.maxX() - a.minX() + 1, a.maxZ() - a.minZ() + 1,
                        a.minX() + ", " + a.minY() + ", " + a.minZ(),
                        text("response.area_" + a.response().name().toLowerCase(Locale.ROOT))),
                loose > 0 ? text("area.breach", loose) : text("status.secure"),
                loose > 0 ? Tone.ALERT : Tone.GOOD);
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
