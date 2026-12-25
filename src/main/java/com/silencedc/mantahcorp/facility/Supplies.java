package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dome.DomePrice;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.supply.Ration;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Knows what is in the depots and who runs short of what. Robots with nothing better to do ask here for a job: fetch
 * so much from this depot and bring it there. Two robots never bring the same thing to the same place.
 */
public final class Supplies {
    /** Something is needed at a place. */
    public record Need(DeviceRecord place, Item item, int amount) {}

    /** The depot is empty if the robot already carries it. */
    public record Job(Optional<BlockPos> depot, BlockPos target, Item item, int amount) {}

    /** How far from its post a robot works. */
    private static final double REACH = 96;
    private static final double GRAZES = 24;
    /** A depot this close to a building site pays for it. */
    private static final double PAYS = 128;
    private static final int REFRESH = 40;
    private static final long NEVER = -1_000_000;
    /** What a robot carries at once. */
    private static final int LOAD = 16;

    private static final int STATION_LOW = 16;
    private static final int STATION_FULL = 32;
    /** Somebody who has only this to do comes earlier. */
    private static final int STATION_KEPT = 24;
    private static final int CABINET_LOW = 8;
    private static final int CABINET_FULL = 16;

    private static final int GENERATOR_LOW = 8;
    private static final int GENERATOR_FULL = 24;

    private static final int BENCH_LOW = 8;
    private static final int BENCH_FULL = 24;

    private static final int DEPOT_FEED = 128;
    private static final int DEPOT_MEDICINE = 32;
    private static final int DEPOT_PARTS = 16;
    private static final int DEPOT_PARTS_WORKSHOP = 64;
    private static final int DEPOT_GLASS = 128;
    private static final int DEPOT_FUEL = 64;

    /** Robots bring supplies from depot to depot this far. */
    public static final double FAR = 256;
    /** Whose post is this close to one of the two depots may be asked. */
    private static final double HELPS_WITHIN = 128;
    /** So many carry to one depot at once. The others have other things to do. */
    private static final int MOST_CARRIERS = 2;
    /** The depot at the beacon keeps this much for its own neighborhood. */
    private static final int RESERVE = 16;
    /** What a depot shall have that the plane does not reach. */
    private static final int FAR_FEED = 64;
    private static final int FAR_MEDICINE = 16;
    private static final int FAR_PARTS = 16;
    private static final int FAR_PARTS_WORKSHOP = 32;
    private static final int FAR_FUEL = 32;
    /** Land where nobody is does not tell how much is left, so somebody looks there now and then. */
    private static final int INSPECTION = 2400;
    private static final int KEEP_INTERVAL = 100;
    private static final int REQUEST_LASTS = 24000;

    public enum Answer { COMING, FULL, NOTHING, NO_SOURCE, NO_ROBOTS }

    private record Claim(BlockPos target, Item item) {}

    /** A depot far away runs short of something. */
    private record Transfer(DeviceRecord target, Item item, int amount, boolean requested) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Claim> claims = new HashMap<>();
    private final Map<UUID, Set<Ration>> diets = new HashMap<>();
    private List<Need> needs = List.of();
    private List<Transfer> transfers = List.of();
    /** What was in each depot when it was last loaded. */
    private final Map<UUID, Map<Item, Integer>> seen = new HashMap<>();
    /** Depots that a person wants filled, and until when. */
    private final Map<UUID, Long> requests = new HashMap<>();
    private long lookedAt = NEVER;

    Supplies(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    // --- What there is ---

    public Optional<Container> box(DeviceRecord device) {
        ServerLevel level = facility.levelOf(device.dimension());
        return level != null && level.isLoaded(device.pos()) && level.getBlockEntity(device.pos()) instanceof Container box ? Optional.of(box) : Optional.empty();
    }

    /** Loaded ones, the nearest first. */
    List<DeviceRecord> depotsNear(DeviceRecord place, double within) {
        return data.devices().stream().filter(device -> device.type() == Type.DEPOT && device.dimension().equals(place.dimension())
                        && device.pos().closerThan(place.pos(), within) && box(device).isPresent())
                .sorted(Comparator.comparingDouble(device -> device.pos().distSqr(place.pos()))).toList();
    }

    // --- What is needed ---

    /** What a dinosaur eats does not change, so it is looked up once. */
    public Set<Ration> diet(Entity dinosaur) {
        return diets.computeIfAbsent(dinosaur.getUUID(), id -> facility.gateway().diet(dinosaur));
    }

    /** What the dinosaurs eat that this station is for: those of its area, or those nearby if it stands in none. */
    public Set<Ration> wanted(DeviceRecord station) {
        Set<Ration> wanted = EnumSet.noneOf(Ration.class);
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            if (station.isIn(dinosaur.level()) && !facility.gateway().read(dinosaur).carcass() && serves(station, dinosaur)) {
                wanted.addAll(diet(dinosaur));
            }
        }
        return wanted;
    }

    /** Whether a dinosaur may use this station or trough. It never has to leave its area for that. */
    boolean serves(DeviceRecord place, Entity dinosaur) {
        var record = data.dinosaur(dinosaur.getUUID());
        ContainmentArea area = record == null ? null : facility.areaOf(record).orElse(null);
        if (area == null) {
            return dinosaur.position().closerThan(place.pos().getCenter(), GRAZES);
        }
        Vec3 spot = place.pos().getCenter();
        return facility.areas().contains(area, new FacilityPos(place.dimension(), spot.x, spot.y, spot.z));
    }

    /** Places that run short, as far as they are loaded. */
    public List<Need> needs() {
        long now = facility.now();
        if (now - lookedAt >= REFRESH || now < lookedAt) {
            lookedAt = now;
            needs = find();
            transfers = findTransfers(now);
        }
        return needs;
    }

    // --- From depot to depot ---

    /** Devices have no number of their own, but the tablet selects rows by one. */
    public static UUID id(DeviceRecord device) {
        return UUID.nameUUIDFromBytes((device.dimension() + device.pos().asLong()).getBytes(StandardCharsets.UTF_8));
    }

    /** What was in a depot when somebody could last look. Empty if nobody ever did. */
    public Optional<Map<Item, Integer>> lastSeen(DeviceRecord depot) {
        return Optional.ofNullable(seen.get(id(depot)));
    }

    public boolean isRequested(DeviceRecord depot) {
        return requests.containsKey(id(depot));
    }

    /** Whether the plane fills it. */
    private boolean isHub(DeviceRecord depot) {
        return data.devices(Type.BEACON).stream().anyMatch(beacon -> isNear(beacon, depot, Flights.SERVES));
    }

    private static boolean isNear(DeviceRecord a, DeviceRecord b, double within) {
        return a.dimension().equals(b.dimension()) && a.pos().closerThan(b.pos(), within);
    }

    /** Whether robots keep it filled by themselves: the plane does not reach it, but a depot that the plane fills is not too far away. */
    public boolean isFed(DeviceRecord depot) {
        return !isHub(depot) && data.devices(Type.DEPOT).stream().anyMatch(other -> isNear(other, depot, FAR) && isHub(other));
    }

    private Set<Ration> eaten(String dimension) {
        Set<Ration> eaten = EnumSet.noneOf(Ration.class);
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            if (dinosaur.level().dimension().location().toString().equals(dimension) && data.dinosaur(dinosaur.getUUID()) != null) {
                eaten.addAll(diet(dinosaur));
            }
        }
        // Those that are asleep in land where nobody is get hungry again later.
        diets.forEach((id, diet) -> {
            if (data.dinosaur(id) != null) {
                eaten.addAll(diet);
            }
        });
        return eaten.isEmpty() ? EnumSet.allOf(Ration.class) : eaten; // Nobody has moved in yet.
    }

    /** What a depot shall have that only robots fill. */
    private Map<Item, Integer> goods(String dimension) {
        Map<Item, Integer> goods = new LinkedHashMap<>();
        if (data.settings().feeding()) {
            eaten(dimension).forEach(ration -> goods.put(ration.item(), FAR_FEED));
        }
        goods.put(ModItems.DINOSAUR_MEDICINE.get(), FAR_MEDICINE);
        goods.put(ModItems.REPAIR_PARTS.get(), data.devices(Type.WORKBENCH).isEmpty() ? FAR_PARTS : FAR_PARTS_WORKSHOP);
        if (data.settings().power() && !data.devices(Type.GENERATOR).isEmpty()) {
            goods.put(Items.COAL, FAR_FUEL);
        }
        return goods;
    }

    private List<Transfer> findTransfers(long now) {
        List<Transfer> found = new ArrayList<>();
        requests.values().removeIf(until -> now > until);
        for (DeviceRecord depot : List.copyOf(data.devices(Type.DEPOT))) {
            Container box = box(depot).orElse(null);
            if (box == null) {
                continue;
            }
            seen.put(id(depot), stock(box));
            boolean requested = isRequested(depot);
            if (!requested && !isFed(depot)) {
                continue;
            }
            boolean full = true;
            for (Map.Entry<Item, Integer> entry : goods(depot.dimension()).entrySet()) {
                int there = box.countItem(entry.getKey());
                // Nobody walks that far for a handful, unless a person asks for it.
                if (there < (requested ? entry.getValue() : entry.getValue() / 2)) {
                    found.add(new Transfer(depot, entry.getKey(), entry.getValue() - there, requested));
                    full = false;
                }
            }
            if (requested && !full && isAllThereIs(depot)) {
                full = true;
            }
            if (full && requests.remove(id(depot)) != null) {
                data.changed(Topic.SUPPLY);
            }
        }
        found.sort(Comparator.comparing(transfer -> !transfer.requested));
        return found;
    }

    /** Whether nobody has anything left that this depot lacks, and nobody is on the way. */
    private boolean isAllThereIs(DeviceRecord target) {
        Container box = box(target).orElseThrow();
        Map<Item, Integer> goods = goods(target.dimension());
        // One that was called away with its load goes on later.
        boolean carried = facility.security().units().stream().anyMatch(unit -> unit instanceof SecurityRobot robot && target.isIn(robot.level())
                && box.countItem(robot.carried().getItem()) < goods.getOrDefault(robot.carried().getItem(), 0));
        return !carried && claims.values().stream().noneMatch(claim -> claim.target.equals(target.pos())) && sources(target, true).stream().allMatch(source -> box(source)
                .filter(from -> goods.entrySet().stream().noneMatch(entry -> box.countItem(entry.getKey()) < entry.getValue() && from.countItem(entry.getKey()) > 0)).isPresent());
    }

    /** Depots that may give something away, the nearest first. */
    private List<DeviceRecord> sources(DeviceRecord target, boolean requested) {
        return data.devices(Type.DEPOT).stream().filter(depot -> !depot.pos().equals(target.pos()) && isNear(depot, target, FAR) && !isRequested(depot) && (requested || isHub(depot)))
                .sorted(Comparator.comparingDouble(depot -> depot.pos().distSqr(target.pos()))).toList();
    }

    /** Somebody wants a depot filled now, from wherever there is something. */
    public Answer request(UUID id) {
        DeviceRecord depot = data.devices(Type.DEPOT).stream().filter(device -> id(device).equals(id)).findFirst().orElse(null);
        List<DeviceRecord> sources = depot == null ? List.of() : sources(depot, true);
        if (sources.isEmpty()) {
            return Answer.NO_SOURCE;
        }
        if (box(depot).filter(box -> goods(depot.dimension()).entrySet().stream().allMatch(entry -> box.countItem(entry.getKey()) >= entry.getValue())).isPresent()) {
            return Answer.FULL;
        }
        if (box(depot).isPresent() && isAllThereIs(depot)) {
            return Answer.NOTHING;
        }
        boolean anybody = facility.security().units().stream().anyMatch(unit -> unit instanceof SecurityRobot robot && (robot instanceof BradEntity || robot instanceof DroneEntity) && depot.isIn(robot.level())
                && mayGoFar(robot) && (isAround(robot.blockPosition(), depot) || sources.stream().anyMatch(source -> isAround(robot.blockPosition(), source))));
        if (!anybody) {
            return Answer.NO_ROBOTS;
        }
        requests.put(id, facility.now() + REQUEST_LASTS);
        look(depot);
        changed();
        return Answer.COMING;
    }

    /** Whoever patrols somewhere is needed there. */
    private static boolean mayGoFar(SecurityRobot robot) {
        return robot.order() == UnitOrder.STAY || robot.order() == UnitOrder.ROUNDS;
    }

    private static boolean isAround(BlockPos home, DeviceRecord depot) {
        return depot.pos().closerThan(home, HELPS_WITHIN);
    }

    /** Loads a depot and those that could fill it for a few seconds, so that robots learn what is in there. */
    private void look(DeviceRecord depot) {
        ServerLevel level = facility.levelOf(depot.dimension());
        if (level != null) {
            facility.wayFinder().keep(level, depot.pos());
            sources(depot, isRequested(depot)).forEach(source -> facility.wayFinder().keep(level, source.pos()));
        }
    }

    void tick(long now) {
        if (now % KEEP_INTERVAL != 0 || facility.security().units().isEmpty()) {
            return;
        }
        for (DeviceRecord depot : List.copyOf(data.devices(Type.DEPOT))) {
            if (isRequested(depot) || now % INSPECTION == 0 && isFed(depot)) {
                look(depot);
            }
        }
    }

    private Optional<Job> carry(SecurityRobot robot, BlockPos home) {
        ItemStack cargo = robot.carried();
        if (cargo.isEmpty() && !mayGoFar(robot)) {
            return Optional.empty();
        }
        for (Transfer transfer : transfers) {
            BlockPos at = transfer.target.pos();
            if (!transfer.target.isIn(robot.level()) || !cargo.isEmpty() && !cargo.is(transfer.item) || claims.containsValue(new Claim(at, transfer.item))
                    || claims.values().stream().filter(claim -> claim.target.equals(at)).count() >= MOST_CARRIERS) {
                continue;
            }
            if (!cargo.isEmpty()) {
                if (at.closerThan(robot.blockPosition(), FAR + HELPS_WITHIN)) {
                    claims.put(robot.unitId(), new Claim(at, transfer.item));
                    return Optional.of(new Job(Optional.empty(), at, transfer.item, cargo.getCount()));
                }
                continue;
            }
            int left = transfer.requested ? 0 : RESERVE;
            for (DeviceRecord source : sources(transfer.target, transfer.requested)) {
                int there = box(source).map(box -> box.countItem(transfer.item)).orElse(0) - left;
                if (there > 0 && (isAround(home, source) || isAround(home, transfer.target))) {
                    claims.put(robot.unitId(), new Claim(at, transfer.item));
                    return Optional.of(new Job(Optional.of(source.pos()), at, transfer.item, Math.min(new ItemStack(transfer.item).getMaxStackSize(), Math.min(there, transfer.amount))));
                }
            }
        }
        return Optional.empty();
    }

    private List<Need> find() {
        List<Need> found = new ArrayList<>();
        for (DeviceRecord device : List.copyOf(data.devices())) {
            if (device.type() != Type.FEEDER && device.type() != Type.CABINET && device.type() != Type.GENERATOR && device.type() != Type.WORKBENCH) {
                continue;
            }
            Container box = box(device).orElse(null);
            if (box == null) {
                continue;
            }
            if (device.type() == Type.CABINET) {
                want(found, device, box, ModItems.DINOSAUR_MEDICINE.get(), CABINET_LOW, CABINET_FULL);
            } else if (device.type() == Type.WORKBENCH) {
                want(found, device, box, ModItems.REPAIR_PARTS.get(), BENCH_LOW, BENCH_FULL);
            } else if (device.type() == Type.GENERATOR) {
                if (data.settings().power()) {
                    want(found, device, box, Items.COAL, GENERATOR_LOW, GENERATOR_FULL);
                }
            } else if (data.settings().feeding()) {
                int low = keeper(device).isPresent() ? STATION_KEPT : STATION_LOW;
                wanted(device).forEach(ration -> want(found, device, box, ration.item(), low, STATION_FULL));
            }
        }
        return found;
    }

    private static void want(List<Need> found, DeviceRecord place, Container box, Item item, int low, int full) {
        int there = box.countItem(item);
        if (there < low) {
            found.add(new Need(place, item, full - there));
        }
    }

    // --- Who looks after a feeding station ---

    /** The robot that a person chose for a feeding station. Empty if everybody nearby fills it. */
    public Optional<UUID> keeper(DeviceRecord station) {
        return station.type() == Type.FEEDER ? station.target().filter(unit -> data.unit(unit) != null) : Optional.empty();
    }

    /** All B.R.A.D.s that could do it, in the order in which they were built. */
    private List<UnitRecord> candidates(DeviceRecord station) {
        return data.units().stream().filter(unit -> unit.type() == UnitType.BRAD && unit.lastPosition().dimension().equals(station.dimension())).toList();
    }

    /** Chooses the next or the previous B.R.A.D. for a feeding station, and after the last one nobody in particular. */
    public Component changeKeeper(UUID id, boolean forward) {
        DeviceRecord station = data.devices(Type.FEEDER).stream().filter(device -> id(device).equals(id)).findFirst().orElse(null);
        List<UnitRecord> candidates = station == null ? List.of() : candidates(station);
        if (candidates.isEmpty()) {
            return Component.translatable("message.mantahcorp.keeper." + (station == null ? "not_a_feeder" : "no_brads"));
        }
        UUID now = keeper(station).orElse(null);
        int index = 0; // Nobody.
        for (int i = 0; i < candidates.size(); i++) {
            if (candidates.get(i).id().equals(now)) {
                index = i + 1;
            }
        }
        index = Math.floorMod(index + (forward ? 1 : -1), candidates.size() + 1);
        Optional<UnitRecord> chosen = index == 0 ? Optional.empty() : Optional.of(candidates.get(index - 1));
        data.devices().replaceAll(device -> device.equals(station) ? device.controlling(chosen.map(UnitRecord::id)) : device);
        data.changed(Topic.INFRASTRUCTURE);
        changed();
        if (chosen.isEmpty()) {
            return Component.translatable("message.mantahcorp.keeper.everybody");
        }
        UnitOrder order = facility.security().units().stream().filter(unit -> unit.unitId().equals(chosen.get().id())).findFirst()
                .map(unit -> unit instanceof SecurityRobot robot ? robot.order() : null).orElse(null);
        boolean works = order == UnitOrder.STAY || order == UnitOrder.PATROL || order == UnitOrder.ROUNDS;
        return Component.translatable("message.mantahcorp.keeper." + (works ? "chosen" : "chosen_busy"), chosen.get().name());
    }

    // --- Work for robots ---

    public Optional<Job> next(SecurityRobot robot, BlockPos home) {
        UUID id = robot.unitId();
        claims.remove(id);
        claims.keySet().removeIf(unit -> data.unit(unit) == null);
        ItemStack cargo = robot.carried();
        Need best = null;
        DeviceRecord from = null;
        double bestDistance = Double.MAX_VALUE;
        for (Need need : needs()) {
            BlockPos at = need.place.pos();
            UUID keeper = keeper(need.place).orElse(null);
            boolean own = id.equals(keeper);
            if (keeper != null && !own && box(need.place).filter(box -> box.countItem(need.item) == 0).isEmpty()) {
                continue; // That is the work of somebody else. Others only help before anybody starves.
            }
            // Its own station comes first, and may be farther away.
            double distance = at.distSqr(robot.blockPosition()) - (own ? 1e9 : 0);
            if (!need.place.isIn(robot.level()) || !at.closerThan(home, own ? FAR : REACH) || distance >= bestDistance
                    || !cargo.isEmpty() && !cargo.is(need.item) || claims.containsValue(new Claim(at, need.item))) {
                continue;
            }
            DeviceRecord depot = cargo.isEmpty() ? depotsNear(need.place, own ? FAR : REACH).stream()
                    .filter(d -> (own || d.pos().closerThan(home, REACH)) && box(d).filter(box -> box.countItem(need.item) > 0).isPresent()).findFirst().orElse(null) : null;
            if (cargo.isEmpty() && depot == null) {
                continue;
            }
            best = need;
            from = depot;
            bestDistance = distance;
        }
        if (best != null) {
            claims.put(id, new Claim(best.place.pos(), best.item));
            return Optional.of(new Job(Optional.ofNullable(from).map(DeviceRecord::pos), best.place.pos(), best.item, Math.min(LOAD, best.amount)));
        }
        Optional<Job> far = carry(robot, home);
        if (far.isPresent() || cargo.isEmpty()) {
            return far;
        }
        // Nobody needs it any more, so it goes back.
        String dimension = robot.level().dimension().location().toString();
        return data.devices().stream().filter(d -> d.type() == Type.DEPOT && d.dimension().equals(dimension) && d.pos().closerThan(robot.blockPosition(), FAR) && box(d).isPresent())
                .min(Comparator.comparingDouble(d -> d.pos().distSqr(robot.blockPosition())))
                .map(d -> new Job(Optional.empty(), d.pos(), cargo.getItem(), cargo.getCount()));
    }

    public void release(UUID unit) {
        claims.remove(unit);
    }

    /** Something was moved. Everybody looks again. */
    public void changed() {
        lookedAt = NEVER;
        data.changed(Topic.SUPPLY);
    }

    // --- What buildings cost ---

    /** Takes glass and parts out of a player's pockets first, then out of the depots around a place. Takes nothing if there is not enough. */
    public boolean pay(DomePrice price, Container pockets, ServerLevel level, BlockPos site) {
        List<Container> boxes = new ArrayList<>();
        boxes.add(pockets);
        depotsNear(new DeviceRecord(Type.DEPOT, level.dimension().location().toString(), site, Optional.empty(), ""), PAYS).stream().map(this::box).flatMap(Optional::stream).forEach(boxes::add);
        if (count(boxes, Items.GLASS) < price.glass() || count(boxes, ModItems.REPAIR_PARTS.get()) < price.parts()) {
            return false;
        }
        take(boxes, Items.GLASS, price.glass());
        take(boxes, ModItems.REPAIR_PARTS.get(), price.parts());
        changed();
        return true;
    }

    private static int count(List<Container> boxes, Item item) {
        return boxes.stream().mapToInt(box -> box.countItem(item)).sum();
    }

    private static void take(List<Container> boxes, Item item, int count) {
        int left = count;
        for (Container box : boxes) {
            left -= SupplyBlockEntity.take(box, item, left).getCount();
        }
    }

    // --- What the plane brings ---

    /** What the depots around a beacon lack: feed for those who live here, medicine, and parts. */
    List<ItemStack> order(DeviceRecord beacon) {
        List<Container> depots = depotsNear(beacon, Flights.SERVES).stream().map(this::box).flatMap(Optional::stream).toList();
        // What robots will carry on to depots that the plane does not reach.
        Map<Item, Integer> more = new HashMap<>();
        for (DeviceRecord depot : data.devices(Type.DEPOT)) {
            if (isNear(beacon, depot, FAR) && isFed(depot)) {
                Map<Item, Integer> there = seen.getOrDefault(id(depot), Map.of());
                goods(depot.dimension()).forEach((item, wanted) -> more.merge(item, Math.max(0, wanted - there.getOrDefault(item, 0)), Integer::sum));
            }
        }
        List<ItemStack> cargo = new ArrayList<>();
        if (data.settings().feeding()) {
            eaten(beacon.dimension()).forEach(ration -> load(cargo, depots, ration.item(), DEPOT_FEED + more.getOrDefault(ration.item(), 0)));
        }
        load(cargo, depots, ModItems.DINOSAUR_MEDICINE.get(), DEPOT_MEDICINE + more.getOrDefault(ModItems.DINOSAUR_MEDICINE.get(), 0));
        load(cargo, depots, ModItems.REPAIR_PARTS.get(), more.getOrDefault(ModItems.REPAIR_PARTS.get(), 0) + (data.devices(Type.WORKBENCH).isEmpty() && !data.settings().lab().costs() ? DEPOT_PARTS : DEPOT_PARTS_WORKSHOP));
        if (data.settings().lab().costs()) {
            load(cargo, depots, Items.GLASS, DEPOT_GLASS);
        }
        if (data.settings().power() && !data.devices(Type.GENERATOR).isEmpty()) {
            load(cargo, depots, Items.COAL, DEPOT_FUEL + more.getOrDefault(Items.COAL, 0));
        }
        return cargo;
    }

    private static void load(List<ItemStack> cargo, List<Container> depots, Item item, int wanted) {
        int missing = wanted - depots.stream().mapToInt(box -> box.countItem(item)).sum();
        while (missing > 0) {
            int count = Math.min(missing, new ItemStack(item).getMaxStackSize());
            cargo.add(new ItemStack(item, count));
            missing -= count;
        }
    }

    /** Everything in a box that belongs to the supplies, by item, in a fixed order. */
    public static Map<Item, Integer> stock(Container box) {
        Map<Item, Integer> stock = new LinkedHashMap<>();
        for (Item item : List.of(ModItems.MEAT_FEED.get(), ModItems.PLANT_FEED.get(), ModItems.FISH_FEED.get(), ModItems.DINOSAUR_MEDICINE.get(), ModItems.REPAIR_PARTS.get(), Items.COAL, Items.GLASS)) {
            int count = box.countItem(item);
            if (count > 0) {
                stock.put(item, count);
            }
        }
        return stock;
    }

    /** For a robot that stands beside a box. */
    public ItemStack fetch(ServerLevel level, BlockPos depot, Item item, int most) {
        ItemStack got = level.getBlockEntity(depot) instanceof Container box ? SupplyBlockEntity.take(box, item, most) : ItemStack.EMPTY;
        changed();
        return got;
    }

    public ItemStack bring(ServerLevel level, BlockPos target, ItemStack cargo) {
        ItemStack left = level.getBlockEntity(target) instanceof Container box ? SupplyBlockEntity.put(box, cargo) : cargo;
        changed();
        return left;
    }
}
