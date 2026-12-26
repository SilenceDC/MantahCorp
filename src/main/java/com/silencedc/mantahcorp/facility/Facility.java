package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.access.KeycardItem;
import com.silencedc.mantahcorp.access.PersonnelRecord;
import com.silencedc.mantahcorp.containment.AreaResponse;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurGateway;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dinosaur.LiveDinosaurs;
import com.silencedc.mantahcorp.log.LogEntry;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.medical.ScanReport;
import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.ReleaseReason;
import com.silencedc.mantahcorp.security.SecurityListener;
import com.silencedc.mantahcorp.security.SecurityNetwork;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.tablet.TabletHub;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * The running facility: one per server, reached through {@link FacilityEvents}. Every change to
 * facility state goes through a method here, which saves it, logs it, and refreshes open tablets.
 */
public final class Facility {
    private static final int UNIT_SAMPLE_INTERVAL = 40;
    private static final float TOO_WEAK = 0.35F;
    private static final int STRAY_REPORT_INTERVAL = 24000;
    /** How far from the wanted place a transporter may put a dinosaur down. */
    static final double PUT_DOWN_WITHIN = 11;

    private final MinecraftServer server;
    private final DinosaurGateway gateway;
    private final FacilityData data;
    private final LiveDinosaurs liveDinosaurs;
    private final SecurityNetwork security;
    private final DinosaurTracker tracker = new DinosaurTracker(this);
    private final Stations stations;
    private final MindControl mindControl;
    private final Devices devices;
    private final Elevators elevators;
    private final Doors doors;
    private final Domes domes;
    private final Areas areas;
    private final Tracking tracking;
    private final DomeRoutes routes = new DomeRoutes(this);
    private final Errands errands = new Errands(this);
    private final Bays bays;
    private final Medical medical;
    private final Displays displays;
    private final Archive archive;
    private final Cameras cameras;
    private final CommandCenter center;
    private final Rounds rounds;
    private final Inspections inspections;
    private final Set<UUID> gone = new HashSet<>();
    private final WayFinder wayFinder;
    private final Guide guide;
    private final Chauffeur chauffeur;
    private final Convoys convoys;
    private final Collars collars;
    private final Buoys buoys;
    private final Storage storage;
    private final Fences fences;
    private final Laboratory laboratory;
    private final Workshop workshop;
    private final Supplies supplies;
    private final Feeding feeding;
    private final Flights flights;
    private final Behavior behavior;
    private final Power power;
    private final Map<UUID, Long> strayReports = new HashMap<>();
    private final TabletHub tablets = new TabletHub(this);

    Facility(MinecraftServer server, DinosaurGateway gateway, LiveDinosaurs liveDinosaurs) {
        this.server = server;
        this.gateway = gateway;
        this.liveDinosaurs = liveDinosaurs;
        this.data = FacilityData.get(server);
        this.stations = new Stations(data);
        this.areas = new Areas(this);
        this.tracking = new Tracking(this);
        this.displays = new Displays(this);
        this.bays = new Bays(this);
        this.medical = new Medical(this);
        this.mindControl = new MindControl(this);
        this.archive = new Archive(this);
        this.cameras = new Cameras(this);
        this.center = new CommandCenter(this);
        this.rounds = new Rounds(this);
        this.inspections = new Inspections(this);
        this.storage = new Storage(this);
        this.fences = new Fences(this);
        this.power = new Power(this);
        this.supplies = new Supplies(this);
        this.laboratory = new Laboratory(this);
        this.workshop = new Workshop(this);
        this.feeding = new Feeding(this);
        this.flights = new Flights(this);
        this.behavior = new Behavior(this);
        this.devices = new Devices(this);
        this.elevators = new Elevators(this);
        this.wayFinder = new WayFinder(this);
        this.guide = new Guide(this);
        this.chauffeur = new Chauffeur(this);
        this.convoys = new Convoys(this);
        this.collars = new Collars(this);
        this.buoys = new Buoys(this);
        this.doors = new Doors(this);
        this.domes = new Domes(this);
        this.security = new SecurityNetwork(new Recorder(), data.automaticResponse(), data.incidents());
    }

    void tick() {
        long now = now();
        if (!gone.isEmpty()) {
            List.copyOf(gone).stream().map(data::dinosaur).filter(record -> record != null && record.alive()).forEach(this::dinosaurDied);
            gone.clear();
        }
        tracker.tick(now);
        tracking.tick(now);
        bays.tick(now);
        medical.tick(now);
        security.tick(now);
        mindControl.tick(now);
        collars.tick(now);
        buoys.tick(now);
        power.tick(now);
        elevators.tick(now);
        wayFinder.tick(now);
        convoys.tick(now);
        chauffeur.tick(now);
        doors.tick(now);
        domes.tick(now);
        devices.tick(now);
        storage.tick(now);
        fences.tick(now);
        feeding.tick(now);
        supplies.tick(now);
        flights.tick(now);
        behavior.tick(now);
        laboratory.tick(now);
        if (now % UNIT_SAMPLE_INTERVAL == 0) {
            sampleUnits();
        }
        displays.tick(now);
        cameras.tick(now);
        center.tick(now);
        tablets.tick(now);
    }

    public long now() {
        return server.overworld().getGameTime();
    }

    public MinecraftServer server() {
        return server;
    }

    public FacilityData data() {
        return data;
    }

    public DinosaurGateway gateway() {
        return gateway;
    }

    public LiveDinosaurs liveDinosaurs() {
        return liveDinosaurs;
    }

    public SecurityNetwork security() {
        return security;
    }

    public MindControl mindControl() {
        return mindControl;
    }

    public Doors doors() {
        return doors;
    }

    public Domes domes() {
        return domes;
    }

    public Areas areas() {
        return areas;
    }

    public Tracking tracking() {
        return tracking;
    }

    public Bays bays() {
        return bays;
    }

    public Archive archive() {
        return archive;
    }

    public Cameras cameras() {
        return cameras;
    }

    public Inspections inspections() {
        return inspections;
    }

    public Rounds rounds() {
        return rounds;
    }

    public Fences fences() {
        return fences;
    }

    public Power power() {
        return power;
    }

    public Laboratory laboratory() {
        return laboratory;
    }

    public Workshop workshop() {
        return workshop;
    }

    public Supplies supplies() {
        return supplies;
    }

    public Feeding feeding() {
        return feeding;
    }

    public Behavior behavior() {
        return behavior;
    }

    public Flights flights() {
        return flights;
    }

    public Storage storage() {
        return storage;
    }

    public CommandCenter center() {
        return center;
    }

    public Medical medical() {
        return medical;
    }

    public Errands errands() {
        return errands;
    }

    public DomeRoutes routes() {
        return routes;
    }

    public Displays displays() {
        return displays;
    }

    public WayFinder wayFinder() {
        return wayFinder;
    }

    public Buoys buoys() {
        return buoys;
    }

    public Collars collars() {
        return collars;
    }

    public Convoys convoys() {
        return convoys;
    }

    public Chauffeur chauffeur() {
        return chauffeur;
    }

    public Guide guide() {
        return guide;
    }

    public Elevators elevators() {
        return elevators;
    }

    public Devices devices() {
        return devices;
    }

    public Stations stations() {
        return stations;
    }

    public TabletHub tablets() {
        return tablets;
    }

    /** The loaded dimension with this name, or null. */
    @Nullable
    ServerLevel levelOf(String dimension) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().toString().equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    // --- Dinosaurs ---

    /** Registers a loaded dinosaur, or returns its existing record. Empty if it is not a dinosaur. */
    public Optional<DinosaurRecord> register(Entity entity, String name) {
        if (!gateway.isDinosaur(entity)) {
            return Optional.empty();
        }
        DinosaurRecord existing = data.dinosaur(entity.getUUID());
        if (existing != null) {
            return Optional.of(existing);
        }
        var reading = gateway.read(entity);
        int number = data.nextDinosaurNumber();
        String chosen = name.isBlank() ? "%s %d".formatted(reading.speciesName(), number) : name;
        DinosaurRecord record = DinosaurRecord.register(entity.getUUID(), number, chosen, reading, now());
        data.put(record);
        archive.learn(reading, false);
        log(Severity.INFO, "registered", record.name(), record.tag());
        return Optional.of(record);
    }

    public boolean unregister(UUID dinosaurId) {
        DinosaurRecord record = data.dinosaur(dinosaurId);
        if (record == null) {
            return false;
        }
        mindControl.remove(dinosaurId);
        tracking.stop(dinosaurId);
        medical.forget(dinosaurId);
        security.close(dinosaurId);
        tracker.reset(dinosaurId);
        tracker.transfer(dinosaurId, false);
        behavior.forget(dinosaurId);
        data.removeDinosaur(dinosaurId);
        collars.forget(dinosaurId);
        log(Severity.INFO, "unregistered", record.name(), record.tag());
        return true;
    }

    /** Takes a dead dinosaur off the list. One that lives stays, or nobody would look after it any more. */
    public boolean removeDeceased(UUID dinosaurId) {
        DinosaurRecord record = data.dinosaur(dinosaurId);
        return record != null && (!record.alive() || isMissing(record)) && unregister(dinosaurId);
    }

    /** It is not where it was last seen, although that place is loaded. Older versions did not notice every death. */
    private boolean isMissing(DinosaurRecord record) {
        FacilityPos last = record.lastPosition();
        ServerLevel level = levelOf(last.dimension());
        return level != null && liveDinosaurs.find(record.id()).isEmpty() && level.isLoaded(BlockPos.containing(last.x(), last.y(), last.z()));
    }

    /** All of them. Returns how many there were. */
    public int removeDeceased() {
        return (int) List.copyOf(data.dinosaurs()).stream().filter(d -> !d.alive() && unregister(d.id())).count();
    }

    public boolean rename(UUID dinosaurId, String name) {
        DinosaurRecord record = data.dinosaur(dinosaurId);
        if (record == null || name.isBlank()) {
            return false;
        }
        data.put(record.withName(name));
        return true;
    }

    /** Assigns or transfers a dinosaur. An empty area ends monitoring and any open incident. */
    public boolean assign(UUID dinosaurId, Optional<UUID> areaId) {
        DinosaurRecord record = data.dinosaur(dinosaurId);
        if (record == null || (areaId.isPresent() && data.area(areaId.get()) == null)) {
            return false;
        }
        if (record.areaId().equals(areaId)) {
            return true;
        }
        security.close(dinosaurId);
        tracker.reset(dinosaurId);
        tracker.transfer(dinosaurId, false);
        data.put(record.withArea(areaId));
        String areaName = areaId.map(id -> data.area(id).name()).orElse("-");
        log(Severity.INFO, "assigned", record.name(), areaName);
        return true;
    }

    /** Assigns a dinosaur to an area and has it brought there. */
    public boolean transfer(UUID dinosaurId, UUID areaId) {
        boolean done = assign(dinosaurId, Optional.of(areaId));
        if (done && liveDinosaurs.find(dinosaurId).filter(entity -> !gateway.read(entity).carcass()).isPresent()) {
            tracker.transfer(dinosaurId, true);
        }
        return done;
    }

    /** Someone took control of the dinosaur by its chip. That ends an escape. */
    void takenOver(UUID dinosaurId) {
        tracker.reset(dinosaurId);
        DinosaurRecord record = data.dinosaur(dinosaurId);
        if (security.close(dinosaurId) && record != null) {
            log(Severity.INFO, "control_recovered", record.name());
        }
    }

    /** It left this world for good. Some do so in the moment they die, without a carcass anybody could notice. */
    public void dinosaurGone(UUID dinosaurId) {
        gone.add(dinosaurId);
    }

    void dinosaurDied(DinosaurRecord record) {
        medical.died(record);
        data.put(record.deceased());
        mindControl.remove(record.id());
        tracker.reset(record.id());
        security.close(record.id());
        log(Severity.WARNING, "deceased", record.name(), record.tag());
    }

    // --- Containment areas ---

    public Optional<ContainmentArea> areaByName(String name) {
        return data.areas().stream().filter(area -> area.name().equalsIgnoreCase(name)).findFirst();
    }

    /** Returns false if the name is already in use. */
    public boolean addArea(ContainmentArea area) {
        if (areaByName(area.name()).isPresent()) {
            return false;
        }
        data.put(area);
        areas.adoptDoors(area.id());
        log(Severity.INFO, "area_added", area.name());
        return true;
    }

    public boolean removeArea(UUID areaId) {
        ContainmentArea area = data.area(areaId);
        if (area == null) {
            return false;
        }
        for (DinosaurRecord record : List.copyOf(data.dinosaurs())) {
            if (record.areaId().filter(areaId::equals).isPresent()) {
                assign(record.id(), Optional.empty());
            }
        }
        inspections.forget(areaId);
        data.removeArea(areaId);
        log(Severity.INFO, "area_removed", area.name());
        return true;
    }

    // --- Security units ---

    /** Called by a robot or drone when it enters the world. Gives it a number the first time. */
    public UnitRecord connect(SecurityUnit unit) {
        UnitRecord record = data.unit(unit.unitId());
        if (record == null) {
            int number = data.nextUnitNumber();
            record = new UnitRecord(unit.unitId(), unit.unitType(), number, unit.unitType().callsign(number),
                    unit.batteryLevel(), unit.unitPosition());
            log(Severity.INFO, "unit_commissioned", record.name());
        }
        data.put(record.observed(unit.batteryLevel(), unit.unitPosition()));
        security.connect(unit);
        return record;
    }

    public boolean renameUnit(UUID unitId, String name) {
        UnitRecord record = data.unit(unitId);
        if (record == null || name.isBlank()) {
            return false;
        }
        data.put(record.named(name));
        return true;
    }

    /** Called when a unit leaves the world. {@code destroyed} is false when its chunk just unloads. */
    public void disconnect(SecurityUnit unit, boolean destroyed) {
        security.disconnect(unit);
        UnitRecord record = data.unit(unit.unitId());
        if (record == null) {
            return;
        }
        if (destroyed) {
            stations.release(record.id());
            data.removeUnit(record.id());
            log(Severity.WARNING, "unit_lost", record.name());
        } else {
            data.put(record.observed(unit.batteryLevel(), unit.unitPosition()));
        }
    }

    /** Passes a standing order to a unit. False if it is not loaded or cannot comply. */
    public boolean order(UUID unitId, UnitOrder order, UUID issuedBy) {
        for (SecurityUnit unit : security.units()) {
            if (unit.unitId().equals(unitId)) {
                return unit.order(order, issuedBy);
            }
        }
        return false;
    }

    /** Called by a unit when its activity changes, so open tablets show it. */
    public void unitChanged() {
        data.changed(Topic.UNITS);
    }

    String nameOf(SecurityUnit unit) {
        UnitRecord record = data.unit(unit.unitId());
        return record == null ? "?" : record.name();
    }

    /** A warning about one unit, by its name. */
    public void warnAbout(SecurityUnit unit, String key, String... details) {
        UnitRecord record = data.unit(unit.unitId());
        if (record != null) {
            log(Severity.WARNING, key, Stream.concat(Stream.of(record.name()), Stream.of(details)).toArray(String[]::new));
        }
    }

    static boolean isNear(FacilityPos a, FacilityPos b, double within) {
        return a.dimension().equals(b.dimension()) && Math.hypot(a.x() - b.x(), a.z() - b.z()) <= within && Math.abs(a.y() - b.y()) <= 5;
    }

    /** Where a dinosaur has to be brought by order, which counts for more than its area. */
    private Optional<FacilityPos> ordered(UUID dinosaurId) {
        return security.incident(dinosaurId).flatMap(Incident::destination);
    }

    /** Too badly hurt to walk. Everything else goes on its own feet, with units around it. */
    public boolean isTooWeakToWalk(Entity dinosaur) {
        return dinosaur instanceof LivingEntity living && living.getHealth() < living.getMaxHealth() * TOO_WEAK;
    }

    /** Whether a dinosaur has to be put to sleep and carried, and a transporter could come. */
    public boolean mustBeCarried(Entity dinosaur, Incident incident, Optional<Vec3> home) {
        return security.canTransport(incident.dinosaurId()) && (incident.truckRequested() || isTooWeakToWalk(dinosaur)
                || home.isPresent() && !guide.canLead(dinosaur, home.get()));
    }

    /** Everything known about a dinosaur, registered or not. */
    public ScanReport scan(Entity dinosaur) {
        DinosaurRecord record = data.dinosaur(dinosaur.getUUID());
        DinosaurReading reading = gateway.read(dinosaur);
        Vitals vitals = gateway.vitals(dinosaur);
        archive.learn(reading, true);
        String care = medical.caseOf(dinosaur.getUUID()).map(c -> c.stage().name().toLowerCase(Locale.ROOT)).orElse("");
        return new ScanReport(dinosaur.getUUID(), record == null ? "" : record.name(), record == null ? "" : record.tag(), reading.speciesId(), reading.speciesName(),
                reading.growthPercent(), reading.growthStage(), vitals, tracking.isTracked(dinosaur.getUUID()), displays.chip(dinosaur.getUUID()),
                medical.caseOf(dinosaur.getUUID()).filter(MedicalCase::isActive).isPresent() ? "in_care" : Medical.advice(vitals), care);
    }

    /** Where a dinosaur has to be at the moment: its own area, or the one where it recovers. */
    public Optional<ContainmentArea> areaOf(DinosaurRecord record) {
        return medical.stay(record.id()).or(() -> record.areaId().map(data::area));
    }

    /** It is not where it belongs, but that is no escape. The units bring it. */
    void expectTransfer(UUID dinosaurId) {
        tracker.reset(dinosaurId);
        tracker.transfer(dinosaurId, true);
    }

    void forgetBoundary(UUID dinosaurId) {
        tracker.reset(dinosaurId);
        tracker.transfer(dinosaurId, false);
    }

    /** True if this place is inside the dinosaur's containment area, or where it was ordered to be. */
    /** Whether a dinosaur is after somebody the facility looks after: a person, a robot, or a registered dinosaur. */
    public boolean isHunting(Entity dinosaur) {
        LivingEntity prey = gateway.prey(dinosaur).orElse(null);
        if (prey == null || !prey.isAlive()) {
            return false;
        }
        return prey instanceof Player || prey instanceof SecurityRobot
                || data.dinosaur(prey.getUUID()) != null && gateway.isDinosaur(prey) && !gateway.read(prey).carcass();
    }

    public boolean isAtHome(UUID dinosaurId, Vec3 place) {
        FacilityPos wanted = ordered(dinosaurId).orElse(null);
        if (wanted != null) {
            return isNear(wanted, new FacilityPos(wanted.dimension(), place.x, place.y, place.z), PUT_DOWN_WITHIN - 0.5);
        }
        DinosaurRecord record = data.dinosaur(dinosaurId);
        ContainmentArea area = record == null ? null : areaOf(record).orElse(null);
        return area != null && areas.contains(area, new FacilityPos(area.dimension(), place.x, place.y, place.z));
    }

    public void setAreaResponse(UUID areaId, AreaResponse response) {
        ContainmentArea area = data.area(areaId);
        if (area != null) {
            data.put(area.with(response));
        }
    }

    /**
     * Where a dinosaur was ordered to be, or a place in the middle of its containment area. Empty if it has none or that
     * chunk is not loaded.
     */
    public Optional<Vec3> homeOf(UUID dinosaurId) {
        FacilityPos wanted = ordered(dinosaurId).orElse(null);
        if (wanted != null) {
            return liveDinosaurs.find(dinosaurId).filter(d -> d.level().dimension().location().toString().equals(wanted.dimension())
                    && d.level().isLoaded(BlockPos.containing(wanted.x(), wanted.y(), wanted.z()))).map(d -> new Vec3(wanted.x(), wanted.y(), wanted.z()));
        }
        ContainmentArea area = Optional.ofNullable(data.dinosaur(dinosaurId))
                .flatMap(this::areaOf).orElse(null);
        Entity dinosaur = liveDinosaurs.find(dinosaurId).orElse(null);
        if (area == null || dinosaur == null || !dinosaur.level().dimension().location().toString().equals(area.dimension())) {
            return Optional.empty();
        }
        Level level = dinosaur.level();
        int x = Math.floorDiv(area.minX() + area.maxX(), 2);
        int z = Math.floorDiv(area.minZ() + area.maxZ(), 2);
        if (!level.isLoaded(new BlockPos(x, area.minY(), z))) {
            return Optional.empty();
        }
        // The floor nearest to the dinosaur's own height, so a roof or a cellar is not mistaken for it.
        BlockPos best = null;
        for (BlockPos pos : BlockPos.betweenClosed(x, area.minY(), z, x, area.maxY(), z)) {
            boolean floor = !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                    && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
            if (floor && (best == null || Math.abs(pos.getY() - dinosaur.getY()) < Math.abs(best.getY() - dinosaur.getY()))) {
                best = pos.immutable();
            }
        }
        return Optional.ofNullable(best).map(Vec3::atBottomCenterOf);
    }

    /**
     * Reports a dinosaur a unit can see that is neither registered nor inside any containment area.
     * Each is reported once a day, so wild dinosaurs do not flood the log.
     */
    public void reportStray(SecurityUnit unit, Entity dinosaur, BooleanSupplier visible) {
        if (data.dinosaur(dinosaur.getUUID()) != null) {
            return;
        }
        Long last = strayReports.get(dinosaur.getUUID());
        if (last != null && now() - last < STRAY_REPORT_INTERVAL) {
            return;
        }
        DinosaurReading reading = gateway.read(dinosaur);
        // The line of sight check is the expensive part, so it comes last.
        if (reading.carcass() || data.areas().stream().anyMatch(area -> areas.contains(area, reading.position())) || !visible.getAsBoolean()) {
            return;
        }
        strayReports.values().removeIf(time -> now() - time >= STRAY_REPORT_INTERVAL);
        strayReports.put(dinosaur.getUUID(), now());
        UnitRecord record = data.unit(unit.unitId());
        log(Severity.WARNING, "stray", record == null ? "?" : record.name(), reading.speciesName(),
                "%d, %d, %d".formatted(dinosaur.blockPosition().getX(), dinosaur.blockPosition().getY(), dinosaur.blockPosition().getZ()));
    }

    private void sampleUnits() {
        for (SecurityUnit unit : security.units()) {
            UnitRecord old = data.unit(unit.unitId());
            if (old == null) {
                continue;
            }
            FacilityPos position = unit.unitPosition();
            if (old.lastPosition().distanceSquared(position) >= 1 || Math.abs(old.battery() - unit.batteryLevel()) >= 0.01F) {
                data.put(old.observed(unit.batteryLevel(), position));
            }
        }
    }

    // --- Access ---

    public AccessLevel accessOf(ServerPlayer player) {
        if (server.isSingleplayerOwner(player.getGameProfile()) || player.hasPermissions(2)) {
            return AccessLevel.ADMIN;
        }
        PersonnelRecord record = data.person(player.getUUID());
        return record == null ? AccessLevel.NONE : record.level();
    }

    /** What a player may pass: their own access, or that of the best keycard they carry. */
    public AccessLevel clearanceOf(ServerPlayer player) {
        AccessLevel own = accessOf(player);
        AccessLevel card = KeycardItem.carried(player);
        return own.allows(card) ? own : card;
    }

    /** Anyone on the staff may start a lockdown. Ending one takes security access. */
    public void requestLockdown(ServerPlayer player, boolean lockdown) {
        if (accessOf(player).allows(lockdown ? AccessLevel.STAFF : AccessLevel.SECURITY)) {
            setLockdown(lockdown, player.getGameProfile().getName());
        } else {
            player.displayClientMessage(Component.translatable("message.mantahcorp.door.denied", ""), true);
        }
    }

    /** During a lockdown doors and elevators only serve security staff and robots. */
    public void setLockdown(boolean lockdown, String by) {
        if (data.lockdown() != lockdown) {
            data.setLockdown(lockdown);
            if (lockdown) {
                log(Severity.ALERT, "lockdown_on", by);
            } else {
                log(Severity.INFO, "lockdown_off", by);
            }
        }
    }

    public void setAccess(UUID playerId, String name, AccessLevel level) {
        data.put(new PersonnelRecord(playerId, name, level));
        log(Severity.INFO, "access_changed", name, level.name().toLowerCase(Locale.ROOT));
    }

    public void setAutomaticResponse(boolean automatic, String by) {
        if (security.automaticResponse() == automatic) {
            return;
        }
        security.setAutomaticResponse(automatic);
        data.setAutomaticResponse(automatic);
        log(Severity.INFO, automatic ? "response_automatic" : "response_manual", by);
    }

    /** In creative mode anybody on the staff may, because there it is their world to play with. */
    public boolean maySet(ServerPlayer player) {
        AccessLevel access = accessOf(player);
        return access.allows(AccessLevel.ADMIN) || player.isCreative() && access.allows(AccessLevel.STAFF);
    }

    public void change(FacilitySettings.Setting setting, boolean forward, String by) {
        int days = data.settings().supplyDays();
        data.setSettings(data.settings().turned(setting, forward));
        flights.reschedule(days);
        log(Severity.INFO, "setting_" + setting.key(), by, data.settings().value(setting));
    }

    // --- Log ---

    /** The key is completed to {@code log.mantahcorp.<key>}. */
    public void log(Severity severity, String key, String... args) {
        data.append(new LogEntry(now(), severity, "log.mantahcorp." + key, List.of(args)));
    }

    /** Saves and logs what the security network does. */
    private final class Recorder implements SecurityListener {
        private String dinosaurName(Incident incident) {
            DinosaurRecord record = data.dinosaur(incident.dinosaurId());
            return record == null ? "?" : record.name();
        }

        private String unitName(SecurityUnit unit) {
            UnitRecord record = data.unit(unit.unitId());
            return record == null ? unit.unitType().name() : record.name();
        }

        @Override
        public void incidentOpened(Incident incident) {
            data.setIncidents(security.incidents());
            if (incident.care().isPresent()) {
                return; // Medical care keeps its own records.
            }
            if (incident.errand()) {
                if (incident.sedate()) {
                    log(Severity.INFO, "sedate_started", dinosaurName(incident));
                } else {
                    log(Severity.INFO, "bring_started", dinosaurName(incident));
                }
            } else if (incident.transfer()) {
                log(Severity.INFO, "transfer_started", dinosaurName(incident));
            } else if (incident.quiet()) {
                log(Severity.WARNING, "found_asleep", dinosaurName(incident));
            } else {
                log(Severity.ALERT, "escaped", dinosaurName(incident));
            }
        }

        @Override
        public void incidentStateChanged(Incident incident) {
            data.setIncidents(security.incidents());
            log(Severity.WARNING, "incident_" + incident.state().name().toLowerCase(Locale.ROOT), dinosaurName(incident));
        }

        @Override
        public void incidentClosed(Incident incident) {
            archive.closed(incident);
            data.setIncidents(security.incidents());
        }

        @Override
        public void unitAssigned(Incident incident, SecurityUnit unit) {
            data.changed(Topic.INCIDENTS);
            data.changed(Topic.UNITS);
            archive.joined(incident, unit.unitId());
            log(Severity.INFO, "unit_assigned", unitName(unit), dinosaurName(incident));
        }

        @Override
        public void unitReleased(Incident incident, SecurityUnit unit, ReleaseReason reason) {
            data.changed(Topic.INCIDENTS);
            data.changed(Topic.UNITS);
            if (reason != ReleaseReason.INCIDENT_CLOSED && reason != ReleaseReason.STOOD_DOWN && reason != ReleaseReason.NOT_NEEDED) {
                log(Severity.WARNING, "unit_released_" + reason.name().toLowerCase(Locale.ROOT), unitName(unit), dinosaurName(incident));
            }
        }

        @Override
        public void needsChanged(Incident incident) {
            data.setIncidents(security.incidents());
        }

        @Override
        public void transporterMissing(Incident incident) {
            log(Severity.WARNING, "transporter_missing", dinosaurName(incident));
        }

        @Override
        public void backupRequested(Incident incident) {
            log(Severity.WARNING, "backup_requested", dinosaurName(incident));
        }
    }
}
