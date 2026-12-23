package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The places a facility wants looked after: both sides of every door, cameras, consoles and panels, and the
 * outside of every paddock. Units on their rounds share them. Each goes to the place nobody has seen for the
 * longest time, not counting those another unit is on its way to.
 */
public final class Rounds {
    private static final double REACH = 80;
    /** Places are looked up again this often, because people build. */
    private static final int REFRESH = 400;
    /** A block of way counts as much as this many ticks since the last visit. */
    private static final double TICKS_PER_BLOCK = 20;
    private static final int NEVER = 1_000_000;
    private static final int FORGET = 72000;

    private record Places(long at, List<BlockPos> all) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<String, Places> places = new HashMap<>();
    private final Map<BlockPos, Long> visited = new HashMap<>();
    private final Map<UUID, BlockPos> claims = new HashMap<>();

    Rounds(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    /** Where to go next, no farther than 80 blocks from where the unit is based. */
    public Optional<Vec3> next(SecurityRobot unit, BlockPos home) {
        if (!(unit.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        long now = facility.now();
        claims.remove(unit.unitId());
        visited.values().removeIf(time -> now - time > FORGET);
        Optional<BlockPos> best = places(level, now).stream()
                .filter(place -> place.closerThan(home, REACH) && !claims.containsValue(place) && level.isLoaded(place) && !place.closerThan(unit.blockPosition(), 3))
                .max(Comparator.comparingDouble(place -> (visited.containsKey(place) ? now - visited.get(place) : NEVER)
                        - Math.sqrt(place.distSqr(unit.blockPosition())) * TICKS_PER_BLOCK));
        best.ifPresent(place -> claims.put(unit.unitId(), place));
        return best.map(Vec3::atBottomCenterOf);
    }

    public void seen(UUID unit) {
        BlockPos place = claims.remove(unit);
        if (place != null) {
            visited.put(place, facility.now());
        }
    }

    public void release(UUID unit) {
        claims.remove(unit);
    }

    /** How many of the known places somebody has seen, for tests. */
    public int visited() {
        return visited.size();
    }

    private List<BlockPos> places(ServerLevel level, long now) {
        String dimension = level.dimension().location().toString();
        Places known = places.get(dimension);
        if (known == null || now - known.at > REFRESH || now < known.at) {
            known = new Places(now, find(level));
            places.put(dimension, known);
        }
        return known.all;
    }

    private List<BlockPos> find(ServerLevel level) {
        List<BlockPos> found = new ArrayList<>();
        for (DoorRecord door : data.doors()) {
            BlockArea area = door.area();
            if (area.isIn(level)) {
                boolean alongX = area.sizeX() >= area.sizeZ();
                BlockPos middle = new BlockPos((area.min().getX() + area.max().getX()) / 2, area.min().getY(), (area.min().getZ() + area.max().getZ()) / 2);
                for (int side : new int[]{-4, 4}) {
                    stand(level, middle.offset(alongX ? 0 : side, 0, alongX ? side : 0)).ifPresent(found::add);
                }
            }
        }
        data.cameras().stream().filter(camera -> camera.dimension().equals(level.dimension().location().toString()))
                .forEach(camera -> beside(level, camera.pos()).ifPresent(found::add));
        for (DeviceRecord device : data.devices()) {
            boolean worth = device.type() == DeviceRecord.Type.PANEL || device.type() == DeviceRecord.Type.CONSOLE || device.type() == DeviceRecord.Type.CABINET;
            if (worth && device.isIn(level)) {
                beside(level, device.pos()).ifPresent(found::add);
            }
        }
        for (ContainmentArea area : data.areas()) {
            if (area.dimension().equals(level.dimension().location().toString())) {
                int x = (area.minX() + area.maxX()) / 2;
                int z = (area.minZ() + area.maxZ()) / 2;
                for (int[] spot : new int[][]{{x, area.minZ() - 4}, {x, area.maxZ() + 4}, {area.minX() - 4, z}, {area.maxX() + 4, z}}) {
                    if (level.isLoaded(new BlockPos(spot[0], 0, spot[1]))) {
                        facility.errands().ground(level, spot[0], spot[1]).map(BlockPos::containing).ifPresent(found::add);
                    }
                }
            }
        }
        return found.stream().distinct().toList();
    }

    private static Optional<BlockPos> beside(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Optional<BlockPos> place = stand(level, pos.relative(side, 2));
            if (place.isPresent() && level.getBlockState(pos.relative(side)).getCollisionShape(level, pos.relative(side)).isEmpty()) {
                return place;
            }
        }
        return Optional.empty();
    }

    /** The floor at or below a place, if there is room above it. */
    private static Optional<BlockPos> stand(ServerLevel level, BlockPos from) {
        if (!level.isLoaded(from)) {
            return Optional.empty();
        }
        for (int down = -1; down <= 8; down++) {
            BlockPos pos = from.below(down);
            if (isFree(level, pos) && isFree(level, pos.above()) && isFree(level, pos.above(2)) && !isFree(level, pos.below())) {
                return Optional.of(pos);
            }
        }
        return Optional.empty();
    }

    private static boolean isFree(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
    }
}
