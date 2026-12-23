package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Paddocks and other containment areas: their borders, names, doors and lockdowns. */
public final class Areas {
    public enum Plan { CREATED, NAME_TAKEN, TOO_LARGE, TOO_SMALL }

    public static final int MAX_SIZE = 512;
    public static final int MAX_NAME = 32;
    private static final int MIN_SIZE = 3;

    private final Facility facility;
    private final FacilityData data;
    /** Doors of sealed areas and of quarantine. Doors ask several times a second, and it changes hardly ever. */
    private final Set<UUID> sealedDoors = new HashSet<>();
    private boolean anySealed;
    private int known = -1;

    Areas(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
        // Domes from before 0.10.0.
        for (DomeRecord dome : data.domes()) {
            dome.area().ifPresent(area -> dome.doors().forEach(door -> link(area, door, true)));
        }
    }

    // --- Borders ---

    public Plan create(ServerLevel level, BlockPos a, BlockPos b, String wanted) {
        String name = cleanName(wanted);
        if (name.isEmpty() || !isFree(name)) {
            return Plan.NAME_TAKEN;
        }
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), name, level.dimension().location().toString(),
                a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        double least = Math.min(area.box().getXsize(), Math.min(area.box().getYsize(), area.box().getZsize()));
        double most = Math.max(area.box().getXsize(), Math.max(area.box().getYsize(), area.box().getZsize()));
        if (least < MIN_SIZE || most > MAX_SIZE) {
            return least < MIN_SIZE ? Plan.TOO_SMALL : Plan.TOO_LARGE;
        }
        facility.addArea(area);
        return Plan.CREATED;
    }

    /** Areas of domes have the shape of the dome. All others are boxes. */
    public boolean contains(ContainmentArea area, FacilityPos pos) {
        return area.contains(pos) && domeOf(area.id()).map(dome -> dome.contains(new Vec3(pos.x(), pos.y(), pos.z()), Domes.AREA_BELOW)).orElse(true);
    }

    public Optional<DomeRecord> domeOf(UUID areaId) {
        for (DomeRecord dome : data.domes()) {
            if (dome.area().isPresent() && dome.area().get().equals(areaId)) {
                return Optional.of(dome);
            }
        }
        return Optional.empty();
    }

    /** The smallest area at this place, because areas may lie in each other. */
    public Optional<ContainmentArea> at(Level level, Vec3 place) {
        FacilityPos pos = new FacilityPos(level.dimension().location().toString(), place.x, place.y, place.z);
        return data.areas().stream().filter(area -> contains(area, pos))
                .min(Comparator.comparingDouble(area -> area.box().getXsize() * area.box().getYsize() * area.box().getZsize()));
    }

    /** Living dinosaurs that belong here for now, wherever they are. */
    public List<DinosaurRecord> residents(UUID areaId) {
        return data.dinosaurs().stream().filter(d -> d.alive() && facility.areaOf(d).filter(area -> area.id().equals(areaId)).isPresent()).toList();
    }

    // --- Names ---

    public String freeName() {
        for (int number = 1; ; number++) {
            if (isFree("Paddock " + number)) {
                return "Paddock " + number;
            }
        }
    }

    private boolean isFree(String name) {
        return facility.areaByName(name).isEmpty() && facility.domes().byName(name).isEmpty();
    }

    /** Names come from clients, so nothing about them can be relied on. */
    public static String cleanName(String name) {
        String clean = StringUtil.filterText(name).strip();
        return clean.length() > MAX_NAME ? clean.substring(0, MAX_NAME).strip() : clean;
    }

    /** False if the name is empty or in use. A dome is renamed with its area. */
    public boolean rename(UUID areaId, String wanted) {
        ContainmentArea area = data.area(areaId);
        String name = cleanName(wanted);
        if (area == null || name.isEmpty() || !name.equalsIgnoreCase(area.name()) && !isFree(name)) {
            return false;
        }
        data.put(area.named(name));
        domeOf(areaId).ifPresent(dome -> facility.domes().rename(dome.id(), name));
        facility.log(Severity.INFO, "area_renamed", area.name(), name);
        return true;
    }

    // --- Doors ---

    public void link(UUID areaId, UUID door, boolean linked) {
        ContainmentArea area = data.area(areaId);
        if (area != null && area.doors().contains(door) != linked && (!linked || data.door(door) != null)) {
            data.put(linked ? area.withDoor(door) : area.withoutDoor(door));
        }
    }

    /** A new door in the border of an area belongs to it. */
    void adopt(DoorRecord door) {
        List.copyOf(data.areas()).stream().filter(area -> touches(area, door)).forEach(area -> link(area.id(), door.id(), true));
    }

    void adoptDoors(UUID areaId) {
        ContainmentArea area = data.area(areaId);
        List.copyOf(data.doors()).stream().filter(door -> touches(area, door)).forEach(door -> link(areaId, door.id(), true));
    }

    void forgetDoor(UUID door) {
        List.copyOf(data.areas()).forEach(area -> link(area.id(), door, false));
    }

    /** In the border itself or just outside, but not somewhere in the middle. */
    private static boolean touches(ContainmentArea area, DoorRecord door) {
        return area.dimension().equals(door.area().dimension()) && area.box().inflate(1.5).intersects(door.area().box())
                && !(area.minX() + 2 <= door.area().min().getX() && door.area().max().getX() <= area.maxX() - 2
                && area.minZ() + 2 <= door.area().min().getZ() && door.area().max().getZ() <= area.maxZ() - 2);
    }

    /** Whether an area is a paddock, or for dinosaurs that recover or are in quarantine. */
    public void dedicate(UUID areaId, AreaPurpose purpose) {
        ContainmentArea area = data.area(areaId);
        if (area != null && area.purpose() != purpose) {
            data.put(area.with(purpose));
            facility.log(Severity.INFO, "area_purpose", area.name(), purpose.name().toLowerCase(Locale.ROOT));
        }
    }

    // --- Lockdown ---

    /** Shuts the doors of one area for everybody but security staff and the robots. */
    public void seal(UUID areaId, boolean sealed, String by) {
        ContainmentArea area = data.area(areaId);
        if (area == null || area.sealed() == sealed) {
            return;
        }
        data.put(area.withSeal(sealed));
        if (sealed) {
            facility.log(Severity.ALERT, "area_sealed", area.name(), by);
        } else {
            facility.log(Severity.INFO, "area_unsealed", area.name(), by);
        }
    }

    boolean isSealed(UUID door) {
        refresh();
        return sealedDoors.contains(door);
    }

    boolean anySealed() {
        refresh();
        return anySealed;
    }

    private void refresh() {
        int now = data.revision(Topic.AREAS);
        if (now != known) {
            known = now;
            sealedDoors.clear();
            data.areas().stream().filter(area -> area.sealed() || area.purpose() == AreaPurpose.QUARANTINE).forEach(area -> sealedDoors.addAll(area.doors()));
            anySealed = data.areas().stream().anyMatch(ContainmentArea::sealed);
        }
    }
}
