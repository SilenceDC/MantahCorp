package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.power.GridRecord;
import com.silencedc.mantahcorp.power.GridRecord.State;
import com.silencedc.mantahcorp.power.PowerBalance;
import com.silencedc.mantahcorp.power.PowerNodeBlock;
import com.silencedc.mantahcorp.power.PowerPart;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Power for the facility, if this world wants it. Generators, battery banks and distributors on the same cables are one
 * grid, and a distributor supplies everything around it. While the setting is off, everything has power and nothing
 * here costs anything.
 */
public final class Power {
    private static final int INTERVAL = 20;
    /** Chunks come and go, so grids are looked at again now and then. */
    private static final int REWIRE = 200;
    private static final int MOST_CABLES = 20000;
    /** A generator gets this much out of what would burn for one second in a furnace. */
    private static final double THRIFT = 4;
    private static final int OUTAGE = 1200;
    private static final int SOUND_EVERY = 40;

    private static final int DOOR = 1;
    private static final int GATE = 2;
    private static final int ELEVATOR = 4;
    private static final int CAMERA = 1;
    private static final int STATION = 3;

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Long> outages = new HashMap<>();
    private boolean rewired = true;
    private int shown;

    Power(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    // --- Who has power ---

    public boolean isOn(String dimension, Vec3 at, double extra) {
        return !data.settings().power() || data.grids().stream().anyMatch(grid -> grid.state().on() && grid.reaches(dimension, at, extra));
    }

    public boolean isOn(Level level, BlockPos pos) {
        return !data.settings().power() || isOn(level.dimension().location().toString(), pos.getCenter(), 0);
    }

    public boolean isOn(DeviceRecord device) {
        return isOn(device.dimension(), device.pos().getCenter(), 0);
    }

    public boolean isOn(DoorRecord door) {
        return isOn(door.area().dimension(), door.area().box().getCenter(), 0);
    }

    public boolean isOn(ElevatorRecord elevator) {
        return isOn(elevator.car().dimension(), elevator.car().box().getCenter(), 0);
    }

    public boolean isOn(CameraRecord camera) {
        return isOn(camera.dimension(), camera.pos().getCenter(), 0);
    }

    /** A distributor near its wall is enough. */
    public boolean isOn(DomeRecord dome) {
        return isOn(dome.dimension(), dome.center().getCenter(), dome.shape().radius());
    }

    /** Some grid is dark that should not be. */
    public boolean anyBlackout() {
        return data.settings().power() && data.grids().stream().anyMatch(grid -> !grid.state().on() && !grid.distributors().isEmpty());
    }

    public Collection<GridRecord> grids() {
        return data.grids();
    }

    // --- Every second ---

    public void rewired() {
        rewired = true;
    }

    /** Switches a grid off for a minute, to see what happens. */
    public boolean blackout(UUID grid, String by) {
        GridRecord found = data.grids().stream().filter(g -> g.id().equals(grid)).findFirst().orElse(null);
        if (found == null || !data.settings().power()) {
            return false;
        }
        if (outages.remove(grid) == null) {
            outages.put(grid, facility.now() + OUTAGE);
            facility.log(Severity.WARNING, "power_test", by, Integer.toString(found.number()));
        }
        return true;
    }

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        boolean wired = !data.grids().isEmpty() || data.devices().stream().anyMatch(Power::isNode);
        if (wired && (rewired || now % REWIRE == 0)) {
            rewired = false;
            rewire();
        }
        if (data.settings().power()) {
            Map<UUID, Integer> demand = demand();
            List<GridRecord> after = new ArrayList<>();
            for (GridRecord grid : data.grids()) {
                GridRecord next = run(grid, demand.getOrDefault(grid.id(), 0), now);
                if (next.state().on() != grid.state().on() && !grid.distributors().isEmpty()) {
                    announce(next);
                }
                after.add(next);
            }
            data.setGrids(after);
        }
        show(now);
    }

    private GridRecord run(GridRecord grid, int demand, long now) {
        ServerLevel level = facility.levelOf(grid.dimension());
        State before = grid.state();
        int fuelled = 0;
        boolean allSeen = true;
        for (BlockPos pos : grid.generators()) {
            if (level != null && level.isLoaded(pos)) {
                fuelled += hasFuel(level, pos) ? 1 : 0;
            } else {
                allSeen = false;
            }
        }
        if (!allSeen) {
            fuelled = Math.max(fuelled, before.fuelled()); // Far from everybody it goes on as it was.
        }
        int open = 0;
        boolean allPanels = true;
        for (BlockPos pos : grid.panels()) {
            if (level != null && level.isLoaded(pos)) {
                open += level.canSeeSky(pos.above()) ? 1 : 0;
            } else {
                allPanels = false;
            }
        }
        if (!allPanels) {
            open = Math.max(open, Math.min(before.open(), grid.panels().size()));
        }
        int sun = level == null ? 0 : (int) Math.round(open * PowerBalance.PANEL * sunlight(level));
        int able = before.fuel() > 0 ? Math.max(fuelled, Math.min(1, grid.generators().size())) : fuelled;
        if (outages.getOrDefault(grid.id(), 0L) > now) {
            return grid.with(new State(before.stored(), before.fuel(), fuelled, false, 0, demand, open, sun));
        }
        outages.remove(grid.id());
        PowerBalance balance = PowerBalance.next(before.stored(), grid.capacity(), sun, !grid.panels().isEmpty(), able * PowerBalance.GENERATOR, demand, before.on());
        double fuel = before.fuel();
        if (balance.produced() > 0) {
            fuel -= balance.produced() / (double) PowerBalance.GENERATOR;
            if (fuel < 0 && level != null) {
                fuel += burn(level, grid);
            }
            if (!allSeen) {
                fuel = Math.max(0, fuel);
            }
            smoke(level, grid, balance.running(), now);
        }
        return grid.with(new State(balance.stored(), Math.max(0, fuel), fuelled, balance.on(), balance.produced() + sun, demand, open, sun));
    }

    /** From nothing at night to 1 around noon. Clouds leave a third of it. */
    static double sunlight(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) {
            return 0;
        }
        double height = Math.cos(level.getTimeOfDay(1) * 2 * Math.PI);
        return Math.clamp(height * 1.8, 0, 1) * (level.isRaining() ? 1 / 3.0 : 1);
    }

    private static boolean hasFuel(ServerLevel level, BlockPos generator) {
        if (level.getBlockEntity(generator) instanceof Container box) {
            for (int slot = 0; slot < box.getContainerSize(); slot++) {
                if (box.getItem(slot).getBurnTime(null) > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Takes one piece of fuel out of one of the generators, and says how many seconds it lasts. */
    private double burn(ServerLevel level, GridRecord grid) {
        for (BlockPos pos : grid.generators()) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof Container box)) {
                continue;
            }
            for (int slot = 0; slot < box.getContainerSize(); slot++) {
                ItemStack stack = box.getItem(slot);
                int ticks = stack.getBurnTime(null);
                if (ticks > 0) {
                    ItemStack left = stack.getCraftingRemainingItem();
                    box.removeItem(slot, 1);
                    if (!left.isEmpty() && box.getItem(slot).isEmpty()) {
                        box.setItem(slot, left);
                    }
                    box.setChanged();
                    data.changed(Topic.SUPPLY);
                    return ticks * THRIFT / 20;
                }
            }
        }
        return 0;
    }

    private static void smoke(ServerLevel level, GridRecord grid, int running, long now) {
        int left = running;
        for (BlockPos pos : grid.generators()) {
            if (left-- <= 0 || level == null) {
                return;
            }
            if (level.isLoaded(pos) && hasFuel(level, pos)) {
                level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 4, 0.08, 0.05, 0.08, 0.02);
                if (now % SOUND_EVERY == 0) {
                    level.playSound(null, pos, ModSounds.GENERATOR.get(), SoundSource.BLOCKS, 0.5F, 1);
                }
            }
        }
    }

    private void announce(GridRecord grid) {
        String number = Integer.toString(grid.number());
        if (grid.state().on()) {
            facility.log(Severity.INFO, "power_on", number);
        } else {
            facility.log(Severity.ALERT, "power_off", number);
        }
        ServerLevel level = facility.levelOf(grid.dimension());
        for (BlockPos pos : grid.distributors()) {
            if (level != null && level.isLoaded(pos)) {
                level.playSound(null, pos, grid.state().on() ? ModSounds.POWER_UP.get() : ModSounds.POWER_DOWN.get(), SoundSource.BLOCKS, 2, 1);
            }
        }
    }

    // --- What needs power ---

    private Map<UUID, Integer> demand() {
        Map<UUID, Integer> demand = new HashMap<>();
        data.doors().forEach(door -> need(demand, door.area().dimension(), door.area().box().getCenter(), 0, door.width() > 3 ? GATE : DOOR));
        data.elevators().forEach(e -> need(demand, e.car().dimension(), e.car().box().getCenter(), 0, ELEVATOR));
        data.cameras().forEach(camera -> need(demand, camera.dimension(), camera.pos().getCenter(), 0, CAMERA));
        data.domes().stream().filter(DomeRecord::stands).forEach(dome -> need(demand, dome.dimension(), dome.center().getCenter(), dome.shape().radius(), dome.shape().radius() / 2));
        facility.stations().all().forEach(s -> need(demand, s.dimension(), new Vec3(s.x() + 0.5, s.y(), s.z() + 0.5), 0, STATION));
        for (DeviceRecord device : data.devices()) {
            int units = switch (device.type()) {
                case SCREEN -> 4;
                case ARM -> 3;
                case ANALYZER, WORKBENCH -> 2;
                case CONSOLE, MONITOR, STORAGE -> 1;
                default -> 0;
            };
            if (units > 0) {
                need(demand, device.dimension(), device.pos().getCenter(), 0, units);
            }
        }
        return demand;
    }

    private void need(Map<UUID, Integer> demand, String dimension, Vec3 at, double extra, int units) {
        data.grids().stream().filter(grid -> grid.reaches(dimension, at, extra)).findFirst().ifPresent(grid -> demand.merge(grid.id(), units, Integer::sum));
    }

    // --- What people see ---

    private void show(long now) {
        int state = data.settings().power() ? 1 : 0;
        for (GridRecord grid : data.grids()) {
            state = state * 31 + grid.id().hashCode() + (grid.state().on() ? 1 : 0);
            ServerLevel level = facility.levelOf(grid.dimension());
            if (level != null) {
                boolean on = grid.state().on() && data.settings().power();
                int charge = grid.state().stored() <= 0 ? 0 : Math.clamp(1 + grid.percent() * PowerNodeBlock.FULL / 100, 1, PowerNodeBlock.FULL);
                grid.batteries().forEach(pos -> light(level, pos, charge));
                grid.distributors().forEach(pos -> light(level, pos, on ? PowerNodeBlock.FULL : 0));
            }
        }
        for (DeviceRecord device : data.devices(Type.SCREEN)) {
            ServerLevel level = facility.levelOf(device.dimension());
            if (level != null && level.isLoaded(device.pos()) && level.getBlockEntity(device.pos()) instanceof ScreenBlockEntity screen) {
                screen.power(isOn(device));
            }
        }
        if (state != shown) {
            shown = state;
            facility.domes().powerChanged();
            data.changed(Topic.CAMERAS);
            data.changed(Topic.POWER);
        } else if (now % (5 * INTERVAL) == 0 && data.settings().power() && !data.grids().isEmpty()) {
            data.changed(Topic.POWER);
        }
    }

    private static void light(ServerLevel level, BlockPos pos, int charge) {
        if (level.isLoaded(pos)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof PowerNodeBlock && state.getValue(PowerNodeBlock.CHARGE) != charge) {
                level.setBlock(pos, state.setValue(PowerNodeBlock.CHARGE, charge), Block.UPDATE_CLIENTS);
            }
        }
    }

    // --- Cables ---

    private static boolean isNode(DeviceRecord device) {
        return device.type() == Type.GENERATOR || device.type() == Type.BATTERY || device.type() == Type.DISTRIBUTOR || device.type() == Type.PANEL_SOLAR;
    }

    /** Follows the cables from every part that is loaded. What cannot be seen right now stays as it was. */
    private void rewire() {
        List<DeviceRecord> nodes = data.devices().stream().filter(Power::isNode).toList();
        List<GridRecord> old = List.copyOf(data.grids());
        List<GridRecord> grids = new ArrayList<>();
        Set<DeviceRecord> done = new HashSet<>();
        for (DeviceRecord node : nodes) {
            if (done.contains(node)) {
                continue;
            }
            ServerLevel level = facility.levelOf(node.dimension());
            Set<BlockPos> found = new HashSet<>();
            boolean complete = level != null && level.isLoaded(node.pos()) && follow(level, node.pos(), found);
            if (!complete) {
                found.add(node.pos());
                old.stream().filter(grid -> grid.dimension().equals(node.dimension()) && grid.nodes().anyMatch(found::contains))
                        .flatMap(GridRecord::nodes).toList().forEach(found::add);
            }
            List<DeviceRecord> members = nodes.stream().filter(other -> other.dimension().equals(node.dimension()) && found.contains(other.pos()) && !done.contains(other)).toList();
            done.addAll(members);
            grids.add(grid(members, old, grids));
        }
        if (!grids.equals(old)) {
            data.setGrids(grids);
            data.changed(Topic.POWER);
        }
    }

    private static GridRecord grid(List<DeviceRecord> members, List<GridRecord> old, List<GridRecord> made) {
        String dimension = members.getFirst().dimension();
        List<BlockPos> batteries = positions(members, Type.BATTERY);
        Set<BlockPos> all = new HashSet<>();
        members.forEach(member -> all.add(member.pos()));
        double stored = 0;
        double fuel = 0;
        int fuelled = 0;
        boolean on = false;
        GridRecord same = null;
        for (GridRecord before : old) {
            if (!before.dimension().equals(dimension) || before.nodes().noneMatch(all::contains)) {
                continue;
            }
            // Every battery takes its share along when a grid is cut in two.
            long shared = before.batteries().stream().filter(batteries::contains).count();
            stored += before.batteries().isEmpty() ? 0 : before.state().stored() * shared / before.batteries().size();
            if (before.generators().stream().anyMatch(all::contains)) {
                fuel += before.state().fuel();
                fuelled += before.state().fuelled();
            }
            on |= before.state().on();
            if (same == null && made.stream().noneMatch(grid -> grid.id().equals(before.id()))) {
                same = before;
            }
        }
        int number = same != null ? same.number() : 1;
        while (same == null && taken(number, old, made)) {
            number++;
        }
        State state = new State(stored, fuel, fuelled, on, same == null ? 0 : same.state().supply(), same == null ? 0 : same.state().demand(),
                (int) members.stream().filter(member -> member.type() == Type.PANEL_SOLAR).count(), same == null ? 0 : same.state().sun());
        return new GridRecord(same == null ? UUID.randomUUID() : same.id(), number, dimension, positions(members, Type.GENERATOR), batteries, positions(members, Type.DISTRIBUTOR), positions(members, Type.PANEL_SOLAR), state);
    }

    private static boolean taken(int number, List<GridRecord> old, List<GridRecord> made) {
        return old.stream().anyMatch(grid -> grid.number() == number) || made.stream().anyMatch(grid -> grid.number() == number);
    }

    private static List<BlockPos> positions(List<DeviceRecord> members, Type type) {
        return members.stream().filter(member -> member.type() == type).map(DeviceRecord::pos).toList();
    }

    /** False if the cables lead into chunks that are not loaded. */
    private static boolean follow(ServerLevel level, BlockPos from, Set<BlockPos> found) {
        Deque<BlockPos> open = new ArrayDeque<>();
        open.add(from);
        found.add(from);
        boolean complete = true;
        while (!open.isEmpty() && found.size() < MOST_CABLES) {
            BlockPos pos = open.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (!level.isLoaded(next)) {
                    complete = false;
                } else if (PowerPart.connects(level.getBlockState(next)) && found.add(next)) {
                    open.add(next);
                }
            }
        }
        return complete;
    }
}
