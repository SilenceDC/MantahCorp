package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeBuilder;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeRecord.Stage;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.infrastructure.Connection;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.network.DomePayloads;
import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** All biome domes: planning, building and removing them, and their climates. Skies are drawn by the clients alone. */
public final class Domes {
    public enum Plan { STARTED, TOO_SMALL, TOO_LARGE, OUT_OF_WORLD, OVERLAPS, NAME_TAKEN }

    /** How far under the floor the containment area reaches, for ground that is not level. */
    static final int AREA_BELOW = 4;
    private static final int WAITING_CHECK = 40;
    /** Watchers see a dome grow this often. */
    private static final int SHOW_WORK_INTERVAL = 4;

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, DomeBuilder> builders = new HashMap<>();
    private long shownAt;

    Domes(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Collection<DomeRecord> all() {
        return data.domes();
    }

    public Optional<DomeRecord> dome(UUID id) {
        return Optional.ofNullable(data.dome(id));
    }

    public Optional<DomeRecord> byName(String name) {
        return data.domes().stream().filter(dome -> dome.name().equalsIgnoreCase(name)).findFirst();
    }

    /** The dome a place is in, or the nearest one within reach of its wall. */
    public Optional<DomeRecord> near(Level level, Vec3 place, double reach) {
        return data.domes().stream().filter(dome -> dome.isIn(level) && distance(dome, place) <= reach)
                .min(Comparator.comparingDouble(dome -> distance(dome, place)));
    }

    /** Blocks from the wall, and less than nothing inside. */
    private static double distance(DomeRecord dome, Vec3 place) {
        Vec3 in = dome.inward(place);
        return Math.max(in.horizontalDistance() - dome.shape().radius(), Math.abs(in.y) - dome.shape().height());
    }

    public String freeName() {
        for (int number = 1; ; number++) {
            String name = "Dome " + number;
            if (byName(name).isEmpty() && facility.areaByName(name).isEmpty()) {
                return name;
            }
        }
    }

    // --- Building ---

    public Plan check(ServerLevel level, BlockPos center, String name, DomeShape shape, DomeEntrances entrances, boolean dig) {
        if (shape.radius() < DomeShape.MIN_RADIUS || shape.height() < DomeShape.MIN_HEIGHT || !shape.fits(entrances)) {
            return Plan.TOO_SMALL;
        }
        if (shape.radius() > (dig ? DomeShape.MAX_DUG_RADIUS : DomeShape.MAX_RADIUS) || shape.height() > (dig ? DomeShape.MAX_DUG_RADIUS : DomeShape.MAX_HEIGHT)) {
            return Plan.TOO_LARGE;
        }
        if (center.getY() - 1 < level.getMinBuildHeight() || center.getY() + shape.height() + DomeShape.GAP + 1 >= level.getMaxBuildHeight()) {
            return Plan.OUT_OF_WORLD;
        }
        if (name.isBlank() || byName(name).isPresent() || facility.areaByName(name).isPresent()) {
            return Plan.NAME_TAKEN;
        }
        for (DomeRecord other : data.domes()) {
            double apart = Vec3.atLowerCornerOf(other.center().subtract(center)).horizontalDistance();
            boolean stacked = center.getY() > other.center().getY() + other.shape().height() + 6 || other.center().getY() > center.getY() + shape.height() + 6;
            if (other.isIn(level) && !stacked && apart < other.shape().radius() + shape.radius() + 2 * DomeShape.GAP + 1) {
                return Plan.OVERLAPS;
            }
        }
        return Plan.STARTED;
    }

    public Plan build(ServerLevel level, BlockPos center, String name, DomeShape shape, Direction facing, DomeEntrances entrances, boolean dig, boolean supports) {
        return build(level, center, name, shape, facing, entrances, dig, supports, false);
    }

    /** @param net an aviary under the real sky. That makes no sense in the ground */
    public Plan build(ServerLevel level, BlockPos center, String name, DomeShape shape, Direction facing, DomeEntrances entrances, boolean intoGround, boolean bars, boolean net) {
        boolean dig = intoGround && !net;
        boolean supports = bars || net;
        Plan plan = check(level, center, name, shape, entrances, dig);
        if (plan == Plan.STARTED) {
            Direction front = facing.getAxis().isHorizontal() ? facing : Direction.SOUTH;
            data.put(new DomeRecord(UUID.randomUUID(), name.trim(), level.dimension().location().toString(), center.immutable(), shape, front, entrances, dig, supports,
                    Stage.BUILDING, 0, !net, Climate.of(ClimatePreset.TROPICAL), Optional.empty(), List.of(), !net, net));
            facility.log(Severity.INFO, "dome_started", name.trim());
            tellClients();
        }
        return plan;
    }

    /** Takes a dome down. What stands inside stays. */
    public boolean remove(UUID id) {
        DomeRecord dome = data.dome(id);
        if (dome == null || dome.stage() == Stage.REMOVING) {
            return false;
        }
        builders.remove(id);
        dome.doors().forEach(facility.doors()::disconnect);
        dome.area().ifPresent(facility::removeArea);
        data.put(dome.withDoors(List.of()).withArea(Optional.empty()).at(Stage.REMOVING, 0));
        facility.log(Severity.WARNING, "dome_removing", dome.name());
        tellClients();
        return true;
    }

    /** Forgets a dome and leaves its blocks standing, for example when they are gone already. */
    public void forget(UUID id) {
        DomeRecord dome = data.dome(id);
        if (dome != null) {
            builders.remove(id);
            dome.area().ifPresent(facility::removeArea);
            data.removeDome(id);
            tellClients();
        }
    }

    void tick(long now) {
        for (DomeRecord dome : List.copyOf(data.domes())) {
            if (dome.stage() != Stage.READY) {
                work(dome, now);
            }
        }
    }

    private void work(DomeRecord dome, long now) {
        ServerLevel level = facility.levelOf(dome.dimension());
        if (level == null) {
            return;
        }
        DomeBuilder builder = builders.get(dome.id());
        if (builder == null) {
            // Nobody near it: look again a little later.
            if (!level.isLoaded(dome.center()) && now % WAITING_CHECK != 0) {
                return;
            }
            builder = new DomeBuilder(level, dome);
            builders.put(dome.id(), builder);
        }
        builder.tick();
        if (builder.isDone()) {
            builders.remove(dome.id());
            if (dome.stage() == Stage.BUILDING) {
                finish(level, dome);
            } else if (dome.stage() == Stage.REFITTING) {
                data.put(dome.at(Stage.READY, 0));
            } else {
                data.removeDome(dome.id());
                facility.log(Severity.INFO, "dome_removed", dome.name());
            }
            tellClients();
        } else if (builder.step() != dome.step()) {
            data.put(dome.at(dome.stage(), builder.step()));
            if (now - shownAt >= SHOW_WORK_INTERVAL) {
                shownAt = now;
                tellClients();
            }
        }
    }

    /** True while its work rests because nobody is near enough to load all of it. */
    public int progress(DomeRecord dome) {
        return Math.min(99, dome.step() * 100 / DomeBuilder.steps(dome));
    }

    private void finish(ServerLevel level, DomeRecord dome) {
        List<UUID> doors = new ArrayList<>();
        for (DomeShape.Entrance entrance : dome.tunnels()) {
            Optional<UUID> inner = door(level, dome, entrance, entrance.from(), "inner");
            Optional<UUID> outer = door(level, dome, entrance, entrance.to(), "outer");
            if (inner.isPresent() && outer.isPresent()) {
                facility.doors().pair(inner.get(), outer.get());
            } else {
                facility.log(Severity.WARNING, "dome_entrance_blocked", dome.name());
            }
            inner.ifPresent(doors::add);
            outer.ifPresent(doors::add);
            Direction side = entrance.direction().getClockWise();
            inner.ifPresent(id -> panel(level, dome, entrance.at(entrance.from() + 2, entrance.half(), 1), side.getOpposite(), id));
            outer.ifPresent(id -> {
                panel(level, dome, entrance.at(entrance.to() - 2, entrance.half(), 1), side.getOpposite(), id);
                panel(level, dome, entrance.at(entrance.to() + 1, entrance.half() + 1, 1), entrance.direction(), id);
            });
        }
        BlockPos center = dome.center();
        int reach = dome.shape().radius();
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), dome.name(), dome.dimension(),
                center.getX() - reach, center.getY() - AREA_BELOW, center.getZ() - reach,
                center.getX() + reach, center.getY() + dome.shape().height(), center.getZ() + reach);
        boolean added = facility.addArea(area);
        doors.forEach(door -> facility.areas().link(area.id(), door, true));
        data.put(dome.withDoors(doors).withArea(added ? Optional.of(area.id()) : Optional.empty()).at(Stage.READY, 0));
        facility.log(Severity.INFO, "dome_ready", dome.name());
    }

    /** Hangs a panel on a wall of the tunnel. */
    private void panel(ServerLevel level, DomeRecord dome, BlockPos in, Direction facing, UUID door) {
        BlockPos pos = dome.center().offset(in);
        if (level.getBlockState(pos).canBeReplaced()) {
            level.setBlockAndUpdate(pos, ModBlocks.CONTROL_PANEL.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing));
            facility.devices().control(level, pos, door);
        }
    }

    private Optional<UUID> door(ServerLevel level, DomeRecord dome, DomeShape.Entrance entrance, int along, String place) {
        BlockPos low = dome.center().offset(entrance.at(along, -entrance.half(), 0));
        BlockPos high = dome.center().offset(entrance.at(along, entrance.half(), entrance.height() - 1));
        if (facility.doors().connect(level, low, high) != Connection.CONNECTED) {
            return Optional.empty();
        }
        Optional<DoorRecord> door = facility.doors().at(level, low);
        door.ifPresent(d -> facility.doors().rename(d.id(), dome.name() + (entrance.gate() ? " large " : " ") + place + " door"));
        return door.map(DoorRecord::id);
    }

    /**
     * True for the inner doors of domes. From the dome they look like a piece of sky, so they wait for a
     * hand on them, or on the panel in the tunnel. All other doors notice people by themselves.
     */
    public boolean waitsForHand(DoorRecord door) {
        return data.domes().stream().anyMatch(dome -> dome.doors().contains(door.id())
                && dome.inward(door.area().box().getCenter()).horizontalDistance() < dome.shape().radius() + 1);
    }

    // --- Climate ---

    public boolean setClimate(UUID id, Climate climate, String by) {
        DomeRecord dome = data.dome(id);
        if (dome == null || dome.net() || dome.climate().equals(climate)) {
            return false;
        }
        data.put(dome.with(climate));
        if (dome.climate().preset() != climate.preset() || dome.climate().weather() != climate.weather()) {
            facility.log(Severity.INFO, "dome_climate", dome.name(), climate.preset().name().toLowerCase(), climate.weather().name().toLowerCase(), by);
        }
        tellClients();
        return true;
    }

    /** Puts metal bars into the glass, or takes them out again. False while other work goes on. */
    public boolean setSupports(UUID id, boolean supports) {
        DomeRecord dome = data.dome(id);
        if (dome == null || dome.net() || dome.supports() == supports || dome.stage() != Stage.READY) {
            return false;
        }
        data.put(dome.withSupports(supports).at(Stage.REFITTING, 0));
        tellClients();
        return true;
    }

    public void setSky(UUID id, boolean on) {
        DomeRecord dome = data.dome(id);
        if (dome != null && !dome.net() && dome.sky() != on) {
            data.put(dome.withSky(on));
            tellClients();
        }
    }

    public void setHolograms(UUID id, boolean on) {
        DomeRecord dome = data.dome(id);
        if (dome != null && !dome.net() && dome.holograms() != on) {
            data.put(dome.withHolograms(on));
            tellClients();
        }
    }

    void rename(UUID id, String name) {
        dome(id).ifPresent(dome -> {
            data.put(dome.named(name));
            tellClients();
        });
    }

    /** Clients know every dome, because only they draw the skies. */
    /** What clients are told. Without power the sky goes out, but nobody has to switch it on again afterwards. */
    public List<DomeRecord> shown() {
        return data.domes().stream().map(dome -> dome.sky() && !facility.power().isOn(dome) ? dome.withSky(false) : dome).toList();
    }

    void powerChanged() {
        if (!data.domes().isEmpty()) {
            tellClients();
        }
    }

    private void tellClients() {
        DomePayloads.sendToAll(facility.server(), shown());
    }
}
