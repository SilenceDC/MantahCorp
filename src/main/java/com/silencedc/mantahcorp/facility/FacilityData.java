package com.silencedc.mantahcorp.facility;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.PersonnelRecord;
import com.silencedc.mantahcorp.behavior.Mood;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.CenterRecord;
import com.silencedc.mantahcorp.center.IncidentReport;
import com.silencedc.mantahcorp.center.ServiceRecord;
import com.silencedc.mantahcorp.center.SpeciesRecord;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.infrastructure.InfrastructureRecord;
import com.silencedc.mantahcorp.log.LogEntry;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.HistoryEntry;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.medical.MedicalRecord;
import com.silencedc.mantahcorp.power.GridRecord;
import com.silencedc.mantahcorp.sea.SeaWall;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.lab.LabRecord;
import com.silencedc.mantahcorp.lab.MachineRecord;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import com.silencedc.mantahcorp.tracking.TrackerRecord;
import com.silencedc.mantahcorp.vehicle.ConvoyRecord;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everything the facility remembers across restarts, in one file saved with the overworld. Holds
 * data only; the rules live in {@link Facility}.
 */
public final class FacilityData extends SavedData {
    public static final String FILE_NAME = "mantahcorp_facility";
    /** Raise this and convert old data in {@link #load} when the format changes. */
    static final int FORMAT = 1;
    public static final int MAX_LOG_ENTRIES = 500;

    private static final String STATE_KEY = "state";
    private static final String UNREADABLE_KEY = "unreadable_state";

    /** Immutable image of this object, used only for saving and loading. */
    private record State(int format, int lastDinosaurNumber, int lastUnitNumber, boolean automaticResponse,
                         List<DinosaurRecord> dinosaurs, List<UnitRecord> units, List<ContainmentArea> areas,
                         List<Incident> incidents, List<PersonnelRecord> personnel, List<LogEntry> log,
                         List<StationRecord> stations, List<ChipRecord> chips, InfrastructureRecord infrastructure,
                         List<DomeRecord> domes, List<TrackerRecord> trackers, MedicalRecord medical) {
        static final MapCodec<State> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("format").forGetter(State::format),
                Codec.INT.fieldOf("last_dinosaur_number").forGetter(State::lastDinosaurNumber),
                Codec.INT.fieldOf("last_unit_number").forGetter(State::lastUnitNumber),
                Codec.BOOL.fieldOf("automatic_response").forGetter(State::automaticResponse),
                DinosaurRecord.CODEC.listOf().fieldOf("dinosaurs").forGetter(State::dinosaurs),
                UnitRecord.CODEC.listOf().fieldOf("units").forGetter(State::units),
                ContainmentArea.CODEC.listOf().fieldOf("areas").forGetter(State::areas),
                Incident.CODEC.listOf().fieldOf("incidents").forGetter(State::incidents),
                PersonnelRecord.CODEC.listOf().fieldOf("personnel").forGetter(State::personnel),
                LogEntry.CODEC.listOf().fieldOf("log").forGetter(State::log),
                // Added in 0.3.0; older facilities simply have none.
                StationRecord.CODEC.listOf().optionalFieldOf("stations", List.of()).forGetter(State::stations),
                // Added in 0.5.0.
                ChipRecord.CODEC.listOf().optionalFieldOf("chips", List.of()).forGetter(State::chips),
                // Added in 0.7.0.
                InfrastructureRecord.CODEC.optionalFieldOf("infrastructure", InfrastructureRecord.EMPTY).forGetter(State::infrastructure),
                // Added in 0.9.0.
                DomeRecord.CODEC.listOf().optionalFieldOf("domes", List.of()).forGetter(State::domes),
                // Added in 0.10.0.
                TrackerRecord.CODEC.listOf().optionalFieldOf("trackers", List.of()).forGetter(State::trackers),
                // Added in 0.11.0. A codec takes 16 fields, so whatever came later stands beside it, see Saved.
                MedicalRecord.CODEC.optionalFieldOf("medical", MedicalRecord.EMPTY).forGetter(State::medical)
        ).apply(i, State::new));
    }

    /** Both parts are written side by side, so files from before 0.12.0 can still be read. */
    private record Saved(State state, CenterRecord center, OperationsRecord operations, TechnologyRecord technology) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
                State.CODEC.forGetter(Saved::state),
                // Added in 0.12.0.
                CenterRecord.CODEC.optionalFieldOf("center", CenterRecord.EMPTY).forGetter(Saved::center),
                // Added in 1.1.0.
                OperationsRecord.CODEC.optionalFieldOf("operations", OperationsRecord.EMPTY).forGetter(Saved::operations),
                // Added in 1.2.0.
                TechnologyRecord.CODEC.optionalFieldOf("technology", TechnologyRecord.EMPTY).forGetter(Saved::technology)
        ).apply(i, Saved::new));
    }

    private final Map<UUID, DinosaurRecord> dinosaurs = new LinkedHashMap<>();
    private final Map<UUID, UnitRecord> units = new LinkedHashMap<>();
    private final Map<UUID, ContainmentArea> areas = new LinkedHashMap<>();
    private final Map<UUID, ChipRecord> chips = new LinkedHashMap<>();
    private final Map<UUID, DoorRecord> doors = new LinkedHashMap<>();
    private final Map<UUID, ElevatorRecord> elevators = new LinkedHashMap<>();
    private final Map<UUID, DomeRecord> domes = new LinkedHashMap<>();
    private final Map<UUID, TrackerRecord> trackers = new LinkedHashMap<>();
    private final Map<UUID, MedicalCase> cases = new LinkedHashMap<>();
    private final Map<UUID, BayRecord> bays = new LinkedHashMap<>();
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    private boolean automaticMedicine = true;
    private final Map<UUID, CameraRecord> cameras = new LinkedHashMap<>();
    private final Deque<IncidentReport> reports = new ArrayDeque<>();
    private final Map<String, SpeciesRecord> species = new LinkedHashMap<>();
    private final Map<UUID, ServiceRecord> service = new LinkedHashMap<>();
    private final List<DeviceRecord> devices = new ArrayList<>();
    private final Map<UUID, PersonnelRecord> personnel = new LinkedHashMap<>();
    private final List<StationRecord> stations = new ArrayList<>();
    private final Deque<LogEntry> log = new ArrayDeque<>();
    private final Map<Topic, Integer> revisions = new EnumMap<>(Topic.class);
    private List<Incident> incidents = List.of();
    private int lastDinosaurNumber;
    private int lastUnitNumber;
    private boolean automaticResponse = true;
    private boolean lockdown;
    private FacilitySettings settings = FacilitySettings.DEFAULT;
    private long nextFlight;
    private List<GridRecord> grids = List.of();
    private static final int MOST_ENDED_WALLS = 200;
    private LabRecord lab = LabRecord.EMPTY;
    private final List<UUID> endedWalls = new ArrayList<>();
    private final Map<UUID, VehicleRecord> vehicles = new LinkedHashMap<>();
    private final Map<UUID, Mood> moods = new LinkedHashMap<>();
    private final Map<UUID, ConvoyRecord> convoys = new LinkedHashMap<>();
    private final Map<UUID, CollarRecord> collars = new LinkedHashMap<>();
    private final Map<UUID, SeaWall> seaWalls = new LinkedHashMap<>();
    private final Map<UUID, MachineRecord> machines = new LinkedHashMap<>();
    private CompoundTag unreadable;

    public static FacilityData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(FacilityData::new, FacilityData::load), FILE_NAME);
    }

    public static FacilityData load(CompoundTag tag, HolderLookup.Provider registries) {
        FacilityData data = new FacilityData();
        if (tag.contains(UNREADABLE_KEY)) {
            data.unreadable = tag.getCompound(UNREADABLE_KEY);
        }
        Saved.CODEC.parse(NbtOps.INSTANCE, tag.get(STATE_KEY))
                .ifSuccess(saved -> {
                    data.restore(saved.state());
                    data.restore(saved.center());
                    data.settings = saved.operations().settings();
                    data.nextFlight = saved.operations().nextFlight();
                    data.grids = saved.operations().grids();
                    data.lab = saved.technology().lab();
                    data.endedWalls.addAll(saved.technology().endedWalls());
                    saved.technology().vehicles().forEach(v -> data.vehicles.put(v.id(), v));
                    saved.technology().moods().forEach(m -> data.moods.put(m.dinosaur(), m));
                    saved.technology().convoys().forEach(c -> data.convoys.put(c.owner(), c));
                    saved.technology().collars().forEach(c -> data.collars.put(c.dinosaur(), c));
                    saved.technology().seaWalls().forEach(w -> data.seaWalls.put(w.id(), w));
                    saved.technology().machines().forEach(m -> data.machines.put(m.unit(), m));
                })
                .ifError(error -> {
                    // Never silently replace a facility: keep the original beside the fresh state.
                    MantahCorp.LOGGER.error("Facility data could not be read and was set aside under '{}': {}",
                            UNREADABLE_KEY, error.message());
                    data.unreadable = tag.getCompound(STATE_KEY);
                    data.setDirty();
                });
        return data;
    }

    private void restore(State state) {
        lastDinosaurNumber = state.lastDinosaurNumber();
        lastUnitNumber = state.lastUnitNumber();
        automaticResponse = state.automaticResponse();
        state.dinosaurs().forEach(d -> dinosaurs.put(d.id(), d));
        state.units().forEach(u -> units.put(u.id(), u));
        state.areas().forEach(a -> areas.put(a.id(), a));
        state.personnel().forEach(p -> personnel.put(p.playerId(), p));
        stations.addAll(state.stations());
        state.chips().forEach(c -> chips.put(c.dinosaurId(), c));
        lockdown = state.infrastructure().lockdown();
        state.infrastructure().doors().forEach(d -> doors.put(d.id(), d));
        state.infrastructure().elevators().forEach(e -> elevators.put(e.id(), e));
        devices.addAll(state.infrastructure().devices());
        state.domes().forEach(d -> domes.put(d.id(), d));
        state.trackers().forEach(t -> trackers.put(t.dinosaurId(), t));
        automaticMedicine = state.medical().automatic();
        state.medical().cases().forEach(c -> cases.put(c.dinosaurId(), c));
        state.medical().bays().forEach(b -> bays.put(b.id(), b));
        history.addAll(state.medical().history());
        log.addAll(state.log());
        incidents = state.incidents();
    }

    private void restore(CenterRecord center) {
        center.cameras().forEach(c -> cameras.put(c.id(), c));
        reports.addAll(center.reports());
        center.species().forEach(s -> species.put(s.species(), s));
        center.service().forEach(s -> service.put(s.unit(), s));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        State state = new State(FORMAT, lastDinosaurNumber, lastUnitNumber, automaticResponse,
                List.copyOf(dinosaurs.values()), List.copyOf(units.values()), List.copyOf(areas.values()),
                incidents, List.copyOf(personnel.values()), List.copyOf(log), List.copyOf(stations), List.copyOf(chips.values()),
                new InfrastructureRecord(lockdown, List.copyOf(doors.values()), List.copyOf(elevators.values()), List.copyOf(devices)),
                List.copyOf(domes.values()), List.copyOf(trackers.values()),
                new MedicalRecord(automaticMedicine, List.copyOf(cases.values()), List.copyOf(bays.values()), List.copyOf(history)));
        Tag encoded = Saved.CODEC.encodeStart(NbtOps.INSTANCE, new Saved(state,
                new CenterRecord(List.copyOf(cameras.values()), List.copyOf(reports), List.copyOf(species.values()), List.copyOf(service.values())),
                new OperationsRecord(settings, nextFlight, grids),
                new TechnologyRecord(lab, List.copyOf(machines.values()), List.copyOf(endedWalls), List.copyOf(vehicles.values()), List.copyOf(moods.values()), List.copyOf(convoys.values()), List.copyOf(collars.values()), List.copyOf(seaWalls.values())))).getOrThrow();
        tag.put(STATE_KEY, encoded);
        if (unreadable != null) {
            tag.put(UNREADABLE_KEY, unreadable);
        }
        return tag;
    }

    /** Marks a topic as changed, both for saving and for open tablets. */
    void changed(Topic topic) {
        revisions.merge(topic, 1, Integer::sum);
        setDirty();
    }

    public int revision(Topic topic) {
        return revisions.getOrDefault(topic, 0);
    }

    public Collection<DinosaurRecord> dinosaurs() {
        return dinosaurs.values();
    }

    public DinosaurRecord dinosaur(UUID id) {
        return dinosaurs.get(id);
    }

    void put(DinosaurRecord dinosaur) {
        dinosaurs.put(dinosaur.id(), dinosaur);
        changed(Topic.DINOSAURS);
    }

    void removeDinosaur(UUID id) {
        dinosaurs.remove(id);
        moods.remove(id);
        changed(Topic.DINOSAURS);
    }

    int nextDinosaurNumber() {
        return ++lastDinosaurNumber;
    }

    public Collection<UnitRecord> units() {
        return units.values();
    }

    public UnitRecord unit(UUID id) {
        return units.get(id);
    }

    void put(UnitRecord unit) {
        units.put(unit.id(), unit);
        changed(Topic.UNITS);
    }

    void removeUnit(UUID id) {
        service.remove(id);
        machines.remove(id);
        units.remove(id);
        changed(Topic.UNITS);
        changed(Topic.LAB);
    }

    int nextUnitNumber() {
        return ++lastUnitNumber;
    }

    /** Changed only by {@link Stations}. */
    List<StationRecord> stations() {
        return stations;
    }

    public Collection<ChipRecord> chips() {
        return chips.values();
    }

    public ChipRecord chip(UUID dinosaurId) {
        return chips.get(dinosaurId);
    }

    void put(ChipRecord chip) {
        chips.put(chip.dinosaurId(), chip);
        changed(Topic.CONTROL);
    }

    void removeChip(UUID dinosaurId) {
        chips.remove(dinosaurId);
        changed(Topic.CONTROL);
    }

    public Collection<TrackerRecord> trackers() {
        return trackers.values();
    }

    public TrackerRecord tracker(UUID dinosaurId) {
        return trackers.get(dinosaurId);
    }

    void put(TrackerRecord tracker) {
        trackers.put(tracker.dinosaurId(), tracker);
        changed(Topic.DINOSAURS);
    }

    void removeTracker(UUID dinosaurId) {
        trackers.remove(dinosaurId);
        changed(Topic.DINOSAURS);
    }

    public Collection<MedicalCase> cases() {
        return cases.values();
    }

    public MedicalCase medicalCase(UUID dinosaurId) {
        return cases.get(dinosaurId);
    }

    void put(MedicalCase medicalCase) {
        cases.put(medicalCase.dinosaurId(), medicalCase);
        changed(Topic.MEDICAL);
    }

    void removeCase(UUID dinosaurId) {
        if (cases.remove(dinosaurId) != null) {
            changed(Topic.MEDICAL);
        }
    }

    public Collection<BayRecord> bays() {
        return bays.values();
    }

    public BayRecord bay(UUID id) {
        return bays.get(id);
    }

    void put(BayRecord bay) {
        bays.put(bay.id(), bay);
        changed(Topic.MEDICAL);
    }

    void removeBay(UUID id) {
        bays.remove(id);
        changed(Topic.MEDICAL);
    }

    /** Oldest first. */
    public Collection<HistoryEntry> medicalHistory() {
        return history;
    }

    void append(HistoryEntry entry, int longest) {
        history.addLast(entry);
        while (history.size() > longest) {
            history.removeFirst();
        }
        changed(Topic.MEDICAL);
    }

    public boolean automaticMedicine() {
        return automaticMedicine;
    }

    void setAutomaticMedicine(boolean automaticMedicine) {
        this.automaticMedicine = automaticMedicine;
        changed(Topic.MEDICAL);
    }

    public Collection<CameraRecord> cameras() {
        return cameras.values();
    }

    public CameraRecord camera(UUID id) {
        return cameras.get(id);
    }

    void put(CameraRecord camera) {
        cameras.put(camera.id(), camera);
        changed(Topic.CAMERAS);
    }

    void removeCamera(UUID id) {
        cameras.remove(id);
        changed(Topic.CAMERAS);
    }

    /** Oldest first. */
    public Collection<IncidentReport> reports() {
        return reports;
    }

    void append(IncidentReport report, int most) {
        reports.addLast(report);
        while (reports.size() > most) {
            reports.removeFirst();
        }
        changed(Topic.ARCHIVE);
    }

    void setReports(List<IncidentReport> all) {
        reports.clear();
        reports.addAll(all);
        changed(Topic.ARCHIVE);
    }

    public Collection<SpeciesRecord> species() {
        return species.values();
    }

    public SpeciesRecord species(String id) {
        return species.get(id);
    }

    void put(SpeciesRecord record) {
        species.put(record.species(), record);
        changed(Topic.ARCHIVE);
    }

    public ServiceRecord service(UUID unit) {
        return service.get(unit);
    }

    void put(ServiceRecord record) {
        service.put(record.unit(), record);
        changed(Topic.ARCHIVE);
    }

    public Collection<DoorRecord> doors() {
        return doors.values();
    }

    public DoorRecord door(UUID id) {
        return doors.get(id);
    }

    void put(DoorRecord door) {
        doors.put(door.id(), door);
        changed(Topic.INFRASTRUCTURE);
    }

    void removeDoor(UUID id) {
        doors.remove(id);
        changed(Topic.INFRASTRUCTURE);
    }

    public Collection<ElevatorRecord> elevators() {
        return elevators.values();
    }

    public ElevatorRecord elevator(UUID id) {
        return elevators.get(id);
    }

    void put(ElevatorRecord elevator) {
        elevators.put(elevator.id(), elevator);
        changed(Topic.INFRASTRUCTURE);
    }

    void removeElevator(UUID id) {
        elevators.remove(id);
        changed(Topic.INFRASTRUCTURE);
    }

    public Collection<DomeRecord> domes() {
        return domes.values();
    }

    public DomeRecord dome(UUID id) {
        return domes.get(id);
    }

    void put(DomeRecord dome) {
        domes.put(dome.id(), dome);
        changed(Topic.DOMES);
    }

    void removeDome(UUID id) {
        domes.remove(id);
        changed(Topic.DOMES);
    }

    /** Changed only by {@link Devices}. */
    List<DeviceRecord> devices() {
        return devices;
    }

    public List<DeviceRecord> devices(DeviceRecord.Type type) {
        return devices.stream().filter(device -> device.type() == type).toList();
    }

    public boolean lockdown() {
        return lockdown;
    }

    void setLockdown(boolean lockdown) {
        this.lockdown = lockdown;
        changed(Topic.INFRASTRUCTURE);
        changed(Topic.SETTINGS);
    }

    public FacilitySettings settings() {
        return settings;
    }

    void setSettings(FacilitySettings settings) {
        this.settings = settings;
        changed(Topic.SETTINGS);
        changed(Topic.SUPPLY);
        changed(Topic.LAB);
    }

    List<UUID> endedWalls() {
        return endedWalls;
    }

    void endWall(UUID wall) {
        endedWalls.add(wall);
        if (endedWalls.size() > MOST_ENDED_WALLS) {
            endedWalls.removeFirst();
        }
        changed(Topic.UNITS);
    }

    /** Null if nobody ever looked. */
    public Mood mood(UUID dinosaur) {
        return moods.get(dinosaur);
    }

    /** Moods change all the time. Open tablets need not see every bit of it. */
    void put(Mood mood, boolean tell) {
        moods.put(mood.dinosaur(), mood);
        setDirty();
        if (tell) {
            changed(Topic.BEHAVIOR);
        }
    }

    public Collection<SeaWall> seaWalls() {
        return seaWalls.values();
    }

    public SeaWall seaWall(UUID id) {
        return seaWalls.get(id);
    }

    void put(SeaWall wall) {
        seaWalls.put(wall.id(), wall);
        changed(Topic.INFRASTRUCTURE);
    }

    void removeSeaWall(UUID id) {
        if (seaWalls.remove(id) != null) {
            changed(Topic.INFRASTRUCTURE);
        }
    }

    public Collection<CollarRecord> collars() {
        return collars.values();
    }

    public CollarRecord collar(UUID dinosaur) {
        return collars.get(dinosaur);
    }

    void put(CollarRecord collar) {
        collars.put(collar.dinosaur(), collar);
        changed(Topic.BEHAVIOR);
    }

    void removeCollar(UUID dinosaur) {
        if (collars.remove(dinosaur) != null) {
            changed(Topic.BEHAVIOR);
        }
    }

    /** Null for somebody who never put one together. */
    public ConvoyRecord convoy(UUID owner) {
        return convoys.get(owner);
    }

    void put(ConvoyRecord convoy) {
        convoys.put(convoy.owner(), convoy);
        changed(Topic.VEHICLES);
    }

    public Collection<VehicleRecord> vehicles() {
        return vehicles.values();
    }

    /** Null if it is not known. */
    public VehicleRecord vehicle(UUID id) {
        return vehicles.get(id);
    }

    void put(VehicleRecord vehicle) {
        vehicles.put(vehicle.id(), vehicle);
        changed(Topic.VEHICLES);
    }

    void removeVehicle(UUID id) {
        if (vehicles.remove(id) != null) {
            changed(Topic.VEHICLES);
        }
    }

    public LabRecord lab() {
        return lab;
    }

    void setLab(LabRecord lab) {
        setLab(lab, true);
    }

    /** Work goes on all the time. Open tablets need not see every bit of it. */
    void setLab(LabRecord lab, boolean tell) {
        this.lab = lab;
        setDirty();
        if (tell) {
            changed(Topic.LAB);
        }
    }

    /** Null for a robot that never had anything done to it. */
    public MachineRecord machine(UUID unit) {
        return machines.get(unit);
    }

    void put(MachineRecord machine) {
        machines.put(machine.unit(), machine);
        changed(Topic.LAB);
    }

    public List<GridRecord> grids() {
        return grids;
    }

    /** They change every second. {@link Power} says when that is worth telling. */
    void setGrids(List<GridRecord> grids) {
        this.grids = List.copyOf(grids);
        setDirty();
    }

    /** The game time from which on the supply plane is due. */
    public long nextFlight() {
        return nextFlight;
    }

    void setNextFlight(long nextFlight) {
        this.nextFlight = nextFlight;
        changed(Topic.SUPPLY);
    }

    public Collection<ContainmentArea> areas() {
        return areas.values();
    }

    public ContainmentArea area(UUID id) {
        return areas.get(id);
    }

    void put(ContainmentArea area) {
        areas.put(area.id(), area);
        changed(Topic.AREAS);
    }

    void removeArea(UUID id) {
        areas.remove(id);
        changed(Topic.AREAS);
    }

    public Collection<PersonnelRecord> personnel() {
        return personnel.values();
    }

    public PersonnelRecord person(UUID playerId) {
        return personnel.get(playerId);
    }

    void put(PersonnelRecord person) {
        personnel.put(person.playerId(), person);
        changed(Topic.SETTINGS);
    }

    public List<Incident> incidents() {
        return incidents;
    }

    void setIncidents(Collection<Incident> incidents) {
        this.incidents = new ArrayList<>(incidents);
        changed(Topic.INCIDENTS);
    }

    public boolean automaticResponse() {
        return automaticResponse;
    }

    void setAutomaticResponse(boolean automaticResponse) {
        this.automaticResponse = automaticResponse;
        changed(Topic.SETTINGS);
    }

    /** Oldest first. */
    public Collection<LogEntry> log() {
        return log;
    }

    void append(LogEntry entry) {
        log.addLast(entry);
        if (log.size() > MAX_LOG_ENTRIES) {
            log.removeFirst();
        }
        changed(Topic.LOG);
    }
}
