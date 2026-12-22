package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.infrastructure.Connection;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Treatment bays: connecting their floors, and finding the equipment that stands around them. */
public final class Bays {
    private static final int CHECK_INTERVAL = 100;
    /** How far the way into a bay is checked. */
    private static final int LOOK_OUT = 8;

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Integer> counted = new HashMap<>();

    Bays(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Collection<BayRecord> all() {
        return data.bays();
    }

    public Optional<BayRecord> bay(UUID id) {
        return Optional.ofNullable(data.bay(id));
    }

    public Optional<BayRecord> at(Level level, BlockPos pos) {
        return data.bays().stream().filter(bay -> bay.floor().isIn(level) && bay.floor().contains(pos)).findFirst();
    }

    // --- Building ---

    public Connection connect(ServerLevel level, BlockPos a, BlockPos b) {
        BlockArea floor = BlockArea.between(level, a, b);
        if (floor.sizeY() > 1) {
            return Connection.NOT_FLAT;
        }
        if (Math.max(floor.sizeX(), floor.sizeZ()) > BayRecord.MAX_SIZE) {
            return Connection.TOO_LARGE;
        }
        if (!BayRecord.fits(floor.sizeX(), floor.sizeZ())) {
            return Connection.TOO_SMALL;
        }
        for (BlockPos pos : floor.blocks()) {
            if (!level.getBlockState(pos).is(ModBlocks.MEDICAL_FLOOR.get())) {
                return Connection.GAPS;
            }
        }
        if (data.bays().stream().anyMatch(bay -> bay.floor().overlaps(floor))) {
            return Connection.ALREADY_USED;
        }
        String name = "";
        for (int number = 1; name.isEmpty(); number++) {
            String candidate = "Bay " + number;
            name = data.bays().stream().anyMatch(bay -> bay.name().equals(candidate)) ? "" : candidate;
        }
        BayRecord bay = new BayRecord(UUID.randomUUID(), name, floor, entry(level, floor));
        data.put(bay);
        facility.log(Severity.INFO, "bay_built", name);
        return Connection.CONNECTED;
    }

    /** The end with the clearest way out. */
    private static Direction entry(ServerLevel level, BlockArea floor) {
        List<Direction> ends = floor.sizeX() > floor.sizeZ() ? List.of(Direction.EAST, Direction.WEST) : List.of(Direction.SOUTH, Direction.NORTH);
        return ends.stream().max(Comparator.comparingInt(end -> clear(level, floor, end))).orElseThrow();
    }

    private static int clear(ServerLevel level, BlockArea floor, Direction end) {
        BlockPos middle = BlockPos.containing(floor.box().getCenter()).atY(floor.max().getY() + 1);
        int half = (end.getAxis() == Direction.Axis.X ? floor.sizeX() : floor.sizeZ()) / 2;
        int free = 0;
        for (int i = 1; i <= LOOK_OUT; i++) {
            for (int across = -2; across <= 2; across++) {
                BlockPos pos = middle.relative(end, half + i).relative(end.getClockWise(), across);
                if (level.isLoaded(pos) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                    free++;
                }
            }
        }
        return free;
    }

    /** Makes the transporters come from the other end. */
    public void turn(UUID id) {
        bay(id).ifPresent(bay -> data.put(bay.entered(bay.entry().getOpposite())));
    }

    public void rename(UUID id, String wanted) {
        String name = Areas.cleanName(wanted);
        if (!name.isEmpty()) {
            bay(id).ifPresent(bay -> data.put(bay.named(name)));
        }
    }

    public void disconnect(UUID id) {
        BayRecord bay = data.bay(id);
        if (bay != null) {
            data.removeBay(id);
            counted.remove(id);
            facility.medical().bayGone(id);
            facility.log(Severity.WARNING, "bay_removed", bay.name());
        }
    }

    void tick(long now) {
        if (now % CHECK_INTERVAL != 0) {
            return;
        }
        for (BayRecord bay : List.copyOf(data.bays())) {
            ServerLevel level = facility.levelOf(bay.floor().dimension());
            if (level == null || !level.isLoaded(bay.floor().min()) || !level.isLoaded(bay.floor().max())) {
                continue;
            }
            for (BlockPos pos : bay.floor().blocks()) {
                if (level.isLoaded(pos) && !level.getBlockState(pos).is(ModBlocks.MEDICAL_FLOOR.get())) {
                    disconnect(bay.id());
                    break;
                }
            }
        }
    }

    // --- Equipment ---

    public List<DeviceRecord> devices(BayRecord bay, Type type) {
        return data.devices().stream().filter(device -> device.type() == type && bay.serves(device.dimension(), device.pos())).toList();
    }

    /** Without an arm there is nothing to treat anybody with. */
    public boolean isEquipped(BayRecord bay) {
        return !devices(bay, Type.ARM).isEmpty();
    }

    public boolean anyEquipped() {
        return data.bays().stream().anyMatch(this::isEquipped);
    }

    public Optional<MedicalCase> patient(UUID bayId) {
        return data.cases().stream().filter(c -> c.bay().filter(bayId::equals).isPresent()).findFirst();
    }

    public boolean isFree(BayRecord bay) {
        return isEquipped(bay) && patient(bay.id()).isEmpty();
    }

    /** Doses in the cabinets of a bay. Far from all players it is the last number known, or -1. */
    public int supplies(BayRecord bay) {
        ServerLevel world = facility.levelOf(bay.floor().dimension());
        if (world == null || !devices(bay, Type.CABINET).stream().allMatch(device -> world.isLoaded(device.pos()))) {
            return counted.getOrDefault(bay.id(), -1);
        }
        int count = count(bay);
        counted.put(bay.id(), count);
        return count;
    }

    private int count(BayRecord bay) {
        ServerLevel level = facility.levelOf(bay.floor().dimension());
        int count = 0;
        for (DeviceRecord device : devices(bay, Type.CABINET)) {
            if (level != null && level.isLoaded(device.pos()) && level.getBlockEntity(device.pos()) instanceof Container cabinet) {
                count += cabinet.countItem(ModItems.DINOSAUR_MEDICINE.get());
            }
        }
        return count;
    }

    /** Takes one dose from a cabinet. False if there is none left. */
    boolean takeDose(BayRecord bay) {
        ServerLevel level = facility.levelOf(bay.floor().dimension());
        for (DeviceRecord device : devices(bay, Type.CABINET)) {
            if (level != null && level.isLoaded(device.pos()) && level.getBlockEntity(device.pos()) instanceof Container cabinet) {
                for (int slot = 0; slot < cabinet.getContainerSize(); slot++) {
                    ItemStack stack = cabinet.getItem(slot);
                    if (stack.is(ModItems.DINOSAUR_MEDICINE.get())) {
                        cabinet.removeItem(slot, 1);
                        cabinet.setChanged();
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
