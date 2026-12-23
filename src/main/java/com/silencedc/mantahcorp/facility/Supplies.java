package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dome.DomePrice;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.supply.Ration;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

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

    private record Claim(BlockPos target, Item item) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Claim> claims = new HashMap<>();
    private final Map<UUID, Set<Ration>> diets = new HashMap<>();
    private List<Need> needs = List.of();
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
        }
        return needs;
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
                wanted(device).forEach(ration -> want(found, device, box, ration.item(), STATION_LOW, STATION_FULL));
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
            double distance = at.distSqr(robot.blockPosition());
            if (!need.place.isIn(robot.level()) || !at.closerThan(home, REACH) || distance >= bestDistance
                    || !cargo.isEmpty() && !cargo.is(need.item) || claims.containsValue(new Claim(at, need.item))) {
                continue;
            }
            DeviceRecord depot = cargo.isEmpty() ? depotsNear(need.place, REACH).stream()
                    .filter(d -> d.pos().closerThan(home, REACH) && box(d).filter(box -> box.countItem(need.item) > 0).isPresent()).findFirst().orElse(null) : null;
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
        if (cargo.isEmpty()) {
            return Optional.empty();
        }
        // Nobody needs it any more, so it goes back.
        String dimension = robot.level().dimension().location().toString();
        return data.devices().stream().filter(d -> d.type() == Type.DEPOT && d.dimension().equals(dimension) && d.pos().closerThan(home, REACH) && box(d).isPresent())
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
        Set<Ration> eaten = EnumSet.noneOf(Ration.class);
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            if (beacon.isIn(dinosaur.level()) && data.dinosaur(dinosaur.getUUID()) != null) {
                eaten.addAll(diet(dinosaur));
            }
        }
        if (eaten.isEmpty()) {
            eaten = EnumSet.allOf(Ration.class); // Nobody has moved in yet.
        }
        List<ItemStack> cargo = new ArrayList<>();
        if (data.settings().feeding()) {
            eaten.forEach(ration -> load(cargo, depots, ration.item(), DEPOT_FEED));
        }
        load(cargo, depots, ModItems.DINOSAUR_MEDICINE.get(), DEPOT_MEDICINE);
        load(cargo, depots, ModItems.REPAIR_PARTS.get(), data.devices(Type.WORKBENCH).isEmpty() && !data.settings().lab().costs() ? DEPOT_PARTS : DEPOT_PARTS_WORKSHOP);
        if (data.settings().lab().costs()) {
            load(cargo, depots, Items.GLASS, DEPOT_GLASS);
        }
        if (data.settings().power() && !data.devices(Type.GENERATOR).isEmpty()) {
            load(cargo, depots, Items.COAL, DEPOT_FUEL);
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
