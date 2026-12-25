package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlOrder;
import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.facility.Elevators.Landing;
import com.silencedc.mantahcorp.infrastructure.Connection;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorBlockEntity;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Connects door blocks to doors, and opens and closes them. A door looks for people on the player list
 * and for robots on the unit list, so it never searches the world. Unloaded doors cost nothing.
 *
 * <p>A door that lets something out is worse than a door that stays shut. So it does not open by itself
 * while a dinosaur that nobody controls is close, it never closes on anyone, and the two doors of an
 * airlock are never open together.
 */
public final class Doors {
    /** Ticks that the sounds of a gate and a door last. */
    private static final int GATE_SOUND = 52;
    private static final int DOOR_SOUND = 20;
    private static final int INTERVAL = 4;
    /** Barriers rise for an escape this close. */
    private static final double BARRIER_ALERT = 96;
    private static final double DOOR_REACH = 3;
    private static final double GATE_REACH = 6;
    private static final double DANGER = 5;
    private static final double SAME_FLOOR = 1.5;
    private static final int HOLD = 100;
    private static final int KEEP_SHUT = 60;
    private static final int FORCED = 200;
    /** They are faster than anybody on foot. */
    private static final double CAR_REACH = 5;

    private static final class Motion {
        /** Where it is going, and since when. */
        boolean open;
        long since;
        /** Whether its blocks let things through right now. */
        boolean passable;
        long heldUntil;
        long shutUntil;
    }

    private record Place(String dimension, BlockPos pos) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Motion> motions = new HashMap<>();
    private final Map<Place, UUID> index = new HashMap<>();
    /** While blocks are being changed, their removal is not somebody breaking them. */
    private boolean working;

    Doors(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
        data.doors().forEach(this::enter);
    }

    private void enter(DoorRecord door) {
        door.area().blocks().forEach(pos -> index.put(new Place(door.area().dimension(), pos.immutable()), door.id()));
    }

    public Collection<DoorRecord> all() {
        return data.doors();
    }

    public Optional<DoorRecord> door(UUID id) {
        return Optional.ofNullable(data.door(id));
    }

    public Optional<DoorRecord> at(Level level, BlockPos pos) {
        return Optional.ofNullable(index.get(new Place(level.dimension().location().toString(), pos))).map(data::door);
    }

    /** True while anything could pass, or soon can. */
    public boolean isOpen(UUID id) {
        Motion motion = motions.get(id);
        return motion != null && (motion.open || motion.passable);
    }

    public boolean isPassable(UUID id) {
        Motion motion = motions.get(id);
        return motion != null && motion.passable;
    }

    // --- Building ---

    /** Turns all blocks between two corners into one door. */
    public Connection connect(ServerLevel level, BlockPos a, BlockPos b) {
        BlockArea area = BlockArea.between(level, a, b);
        if (!(level.getBlockState(a).getBlock() instanceof DoorBlock block)) {
            return Connection.GAPS;
        }
        DoorKind kind = block.kind();
        if (area.sizeX() > 1 && area.sizeZ() > 1) {
            return Connection.NOT_FLAT;
        }
        if (Math.max(area.sizeX(), area.sizeZ()) > kind.maxWidth() || area.sizeY() > kind.maxHeight()) {
            return Connection.TOO_LARGE;
        }
        for (BlockPos pos : area.blocks()) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(block)) {
                return Connection.GAPS;
            }
            if (state.getValue(DoorBlock.PHASE) != DoorPhase.LOOSE) {
                return Connection.ALREADY_USED;
            }
        }
        Direction.Axis axis = area.sizeX() > 1 ? Direction.Axis.X : area.sizeZ() > 1 ? Direction.Axis.Z
                : level.getBlockState(a).getValue(DoorBlock.AXIS);
        DoorRecord door = new DoorRecord(UUID.randomUUID(), freeName(kind), kind, area, AccessLevel.STAFF, DoorMode.AUTOMATIC, Optional.empty());
        data.put(door);
        enter(door);
        working = true;
        for (BlockPos pos : area.blocks()) {
            level.setBlock(pos, block.defaultBlockState().setValue(DoorBlock.AXIS, axis).setValue(DoorBlock.PHASE, DoorPhase.CLOSED)
                    .setValue(DoorBlock.CORNER, pos.equals(area.min())), Block.UPDATE_ALL);
        }
        working = false;
        if (level.getBlockEntity(area.min()) instanceof DoorBlockEntity entity) {
            entity.resize(door.width(), area.sizeY());
            entity.show(false, false);
            level.sendBlockUpdated(area.min(), entity.getBlockState(), entity.getBlockState(), Block.UPDATE_CLIENTS);
        }
        facility.areas().adopt(door);
        facility.log(Severity.INFO, "door_built", door.name());
        return Connection.CONNECTED;
    }

    private String freeName(DoorKind kind) {
        for (int number = 1; ; number++) {
            String name = (switch (kind) {
                case DOOR -> "Door ";
                case GATE -> "Gate ";
                case BARRIER -> "Barrier ";
            }) + number;
            if (data.doors().stream().noneMatch(door -> door.name().equals(name))) {
                return name;
            }
        }
    }

    /** Turns a door back into single blocks. */
    public void disconnect(UUID id) {
        DoorRecord door = data.door(id);
        if (door == null) {
            return;
        }
        door.airlock().map(data::door).ifPresent(other -> data.put(other.withAirlock(Optional.empty())));
        data.removeDoor(id);
        motions.remove(id);
        index.values().removeIf(id::equals);
        ServerLevel level = facility.levelOf(door.area().dimension());
        if (level != null) {
            working = true;
            level.removeBlockEntity(door.area().min());
            for (BlockPos pos : door.area().blocks()) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof DoorBlock) {
                    level.setBlock(pos, state.setValue(DoorBlock.PHASE, DoorPhase.LOOSE).setValue(DoorBlock.CORNER, false), Block.UPDATE_ALL);
                }
            }
            working = false;
        }
        facility.devices().forget(id);
        facility.areas().forgetDoor(id);
        facility.log(Severity.WARNING, "door_removed", door.name());
    }

    /** Called when one of its blocks is gone. */
    public void broken(Level level, BlockPos pos) {
        if (!working) {
            at(level, pos).ifPresent(door -> disconnect(door.id()));
        }
    }

    /** Makes two doors an airlock, or separates them if they already are one. False if it is one and the same door. */
    public boolean pair(UUID first, UUID second) {
        DoorRecord a = data.door(first);
        DoorRecord b = data.door(second);
        if (a == null || b == null || a == b) {
            return false;
        }
        boolean separate = a.airlock().filter(second::equals).isPresent();
        for (DoorRecord door : List.of(a, b)) {
            door.airlock().map(data::door).ifPresent(old -> data.put(old.withAirlock(Optional.empty())));
        }
        data.put(data.door(first).withAirlock(separate ? Optional.empty() : Optional.of(second)));
        data.put(data.door(second).withAirlock(separate ? Optional.empty() : Optional.of(first)));
        facility.log(Severity.INFO, separate ? "airlock_removed" : "airlock_built", a.name(), b.name());
        return true;
    }

    public void rename(UUID id, String name) {
        door(id).ifPresent(door -> data.put(door.named(name)));
    }

    // --- Orders ---

    public void setMode(UUID id, DoorMode mode) {
        DoorRecord door = data.door(id);
        if (door == null || door.mode() == mode) {
            return;
        }
        data.put(door.with(mode));
        Motion motion = motions.get(id);
        if (motion != null) {
            motion.heldUntil = 0;
        }
        ServerLevel level = facility.levelOf(door.area().dimension());
        if (level != null && level.isLoaded(door.area().min()) && !isPassable(id)) {
            setPhase(level, data.door(id), closedPhase(data.door(id)));
        }
        facility.log(Severity.INFO, "door_" + mode.name().toLowerCase(Locale.ROOT), door.name());
    }

    public void setAccess(UUID id, AccessLevel access) {
        door(id).ifPresent(door -> {
            data.put(door.with(access));
            facility.log(Severity.INFO, "door_access", door.name(), access.name().toLowerCase(Locale.ROOT));
        });
    }

    /** During a lockdown of the facility, or of an area the door belongs to. */
    public boolean isRestricted(DoorRecord door) {
        return data.lockdown() || facility.areas().isSealed(door.id());
    }

    AccessLevel required(DoorRecord door) {
        return isRestricted(door) && !door.access().allows(AccessLevel.SECURITY) ? AccessLevel.SECURITY : door.access();
    }

    /** A person puts a hand on a door. Empty if it is not one that waits for that. */
    public Optional<String> touch(ServerPlayer player, UUID id) {
        if (door(id).filter(door -> facility.domes().waitsForHand(door) || !facility.power().isOn(door)).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(isOpen(id) ? "opening" : press(player, id));
    }

    /** A person uses a control panel. Returns what to tell them. */
    public String press(ServerPlayer player, UUID id) {
        DoorRecord door = data.door(id);
        if (door == null) {
            return "blank";
        }
        AccessLevel clearance = facility.clearanceOf(player);
        if (player.isSecondaryUseActive()) {
            if (!clearance.allows(AccessLevel.SECURITY)) {
                return "denied";
            }
            setMode(id, door.mode() == DoorMode.LOCKED ? DoorMode.AUTOMATIC : DoorMode.LOCKED);
            return data.door(id).mode() == DoorMode.LOCKED ? "locked" : "unlocked";
        }
        if (!clearance.allows(required(door))) {
            return "denied";
        }
        if (door.mode() == DoorMode.LOCKED) {
            return "is_locked";
        }
        if (facility.elevators().landing(door) == Landing.SHUT) {
            return "no_elevator";
        }
        Motion motion = motions.get(id);
        if (motion == null) {
            return "blank";
        }
        long now = facility.now();
        if (motion.open) {
            if (door.mode() == DoorMode.OPEN) {
                setMode(id, DoorMode.AUTOMATIC);
            }
            motion.heldUntil = 0;
            motion.shutUntil = now + KEEP_SHUT;
            return "closing";
        }
        if (partnerBusy(door)) {
            return "airlock_busy";
        }
        motion.shutUntil = 0;
        motion.heldUntil = now + HOLD + door.kind().duration(door.width());
        return "opening";
    }

    /** A dinosaur got it open. It stays open for some seconds, and then its motors close it again. */
    void force(UUID id) {
        Motion motion = motions.get(id);
        if (motion != null) {
            motion.shutUntil = 0;
            motion.heldUntil = facility.now() + FORCED;
        }
    }

    // --- Operation ---

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        for (DoorRecord door : List.copyOf(data.doors())) {
            ServerLevel level = facility.levelOf(door.area().dimension());
            if (level != null && level.isLoaded(door.area().min()) && level.isLoaded(door.area().max())) {
                operate(level, door, now);
            }
        }
    }

    private void operate(ServerLevel level, DoorRecord door, long now) {
        BlockState corner = level.getBlockState(door.area().min());
        if (!(corner.getBlock() instanceof DoorBlock)) {
            disconnect(door.id()); // Removed by something that did not tell us, such as a world editor.
            return;
        }
        Motion motion = motions.computeIfAbsent(door.id(), id -> {
            Motion fresh = new Motion();
            fresh.passable = corner.getValue(DoorBlock.PHASE) == DoorPhase.OPEN;
            fresh.open = fresh.passable;
            return fresh;
        });
        boolean wanted = isWanted(level, door, motion, now);
        if (wanted && !motion.open && !partnerBusy(door)) {
            move(level, door, motion, true, now);
        } else if (!wanted && motion.open && !isOccupied(level, door)) {
            move(level, door, motion, false, now);
        }
        int duration = door.kind().duration(door.width());
        if (motion.open && !motion.passable && now - motion.since >= duration * 0.7) {
            motion.passable = true;
            setPhase(level, door, DoorPhase.OPEN);
        } else if (!motion.open && motion.passable && now - motion.since >= duration) {
            if (isOccupied(level, door)) {
                move(level, door, motion, true, now);
            } else {
                motion.passable = false;
                setPhase(level, door, closedPhase(door));
            }
        }
        if (level.getBlockEntity(door.area().min()) instanceof DoorBlockEntity entity) {
            entity.show(motion.open, door.mode() == DoorMode.LOCKED || isRestricted(door));
        }
    }

    private void move(ServerLevel level, DoorRecord door, Motion motion, boolean open, long now) {
        motion.open = open;
        motion.since = now;
        Vec3 middle = door.area().box().getCenter();
        if (door.kind() == DoorKind.BARRIER) {
            level.playSound(null, middle.x, middle.y, middle.z, open ? ModSounds.BARRIER_OFF.get() : ModSounds.BARRIER_ON.get(), SoundSource.BLOCKS, 1.2F, 0.9F);
            data.changed(Topic.INFRASTRUCTURE);
            return;
        }
        boolean gate = door.kind() == DoorKind.GATE;
        // Wide ones take longer, and sound deeper so that sound and movement end together.
        float pitch = Math.clamp((gate ? GATE_SOUND : DOOR_SOUND) / (float) door.kind().duration(door.width()), 0.6F, 1.2F);
        level.playSound(null, middle.x, middle.y, middle.z, gate ? open ? ModSounds.GATE_OPEN.get() : ModSounds.GATE_CLOSE.get()
                : open ? ModSounds.DOOR_OPEN.get() : ModSounds.DOOR_CLOSE.get(), SoundSource.BLOCKS, gate ? 2 : 0.8F, pitch);
        data.changed(Topic.INFRASTRUCTURE);
    }

    private static DoorPhase closedPhase(DoorRecord door) {
        return door.mode() == DoorMode.LOCKED ? DoorPhase.LOCKED : DoorPhase.CLOSED;
    }

    private void setPhase(ServerLevel level, DoorRecord door, DoorPhase phase) {
        working = true;
        for (BlockPos pos : door.area().blocks()) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock) {
                level.setBlock(pos, state.setValue(DoorBlock.PHASE, phase), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        working = false;
    }

    private boolean partnerBusy(DoorRecord door) {
        return door.airlock().filter(this::isOpen).isPresent();
    }

    private static boolean isOccupied(ServerLevel level, DoorRecord door) {
        return !level.getEntitiesOfClass(LivingEntity.class, door.area().box().deflate(0.05),
                entity -> entity.isAlive() && !entity.isSpectator()).isEmpty()
                || !level.getEntitiesOfClass(VehicleEntity.class, door.area().box().inflate(0.8, 0, 0.8)).isEmpty();
    }

    /** For tests and for looking into a problem: what a door does, and who is why. */
    public String describe(UUID id) {
        DoorRecord door = data.door(id);
        ServerLevel level = door == null ? null : facility.levelOf(door.area().dimension());
        Motion motion = motions.get(id);
        if (level == null || motion == null) {
            return "?";
        }
        StringBuilder text = new StringBuilder(motion.open ? motion.passable ? "open" : "opening" : motion.passable ? "closing" : "shut");
        level.getEntitiesOfClass(LivingEntity.class, door.area().box().deflate(0.05)).forEach(e -> text.append(" in:").append(e.getType().toShortString()));
        AABB zone = around(door, GATE_REACH);
        facility.liveDinosaurs().all().stream().filter(d -> d.level() == level && around(door, DANGER + d.getBbWidth() / 2).intersects(d.getBoundingBox()))
                .forEach(d -> text.append(!isGuided(d) ? " loose:" : isCloser(door, d) ? " guided:" : " passed:").append(d.getType().toShortString()));
        facility.security().units().stream().filter(unit -> unit instanceof SecurityRobot robot && robot.level() == level && robot.isTravelling() && isNear(door, zone, robot))
                .forEach(unit -> text.append(" comes:").append(unit.unitType()));
        return text.toString();
    }

    // --- Who may pass ---

    private boolean isWanted(ServerLevel level, DoorRecord door, Motion motion, long now) {
        if (door.kind() == DoorKind.BARRIER && !facility.power().isOn(door)) {
            return true; // A field without power is no field, locked or not.
        }
        Landing landing = facility.elevators().landing(door);
        if (door.mode() == DoorMode.LOCKED || landing == Landing.SHUT || now < motion.shutUntil) {
            return false;
        }
        if (!facility.power().isOn(door)) {
            return now < motion.heldUntil; // Motors stand still, and only hands move what is left.
        }
        if (door.kind() == DoorKind.BARRIER && !isNeeded(door)) {
            return true;
        }
        if (now < motion.heldUntil || landing == Landing.ARRIVED) {
            return true;
        }
        return door.mode() == DoorMode.OPEN && !isRestricted(door) || someoneComes(level, door);
    }

    /** Whether a barrier has a reason to be up. */
    private boolean isNeeded(DoorRecord door) {
        return isRestricted(door) || data.incidents().stream().anyMatch(incident -> incident.alarming() && incident.position().dimension().equals(door.area().dimension())
                && door.area().box().distanceToSqr(new Vec3(incident.position().x(), incident.position().y(), incident.position().z())) < BARRIER_ALERT * BARRIER_ALERT);
    }

    /** In front of it and behind it. Whoever walks around on the floor below is not coming through. */
    private static AABB around(DoorRecord door, double reach) {
        return door.area().box().inflate(reach, SAME_FLOOR, reach);
    }

    private boolean someoneComes(ServerLevel level, DoorRecord door) {
        AABB zone = around(door, door.kind() == DoorKind.DOOR ? DOOR_REACH : GATE_REACH);
        boolean guided = false;
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            if (dinosaur.level() != level || !around(door, DANGER + dinosaur.getBbWidth() / 2).intersects(dinosaur.getBoundingBox())) {
                continue;
            }
            DinosaurReading reading = facility.gateway().read(dinosaur);
            if (reading.asleep() || reading.carcass()) {
                continue;
            }
            if (!isGuided(dinosaur)) {
                return false;
            }
            // In an airlock only the closer gate is for it, or the one behind it would never close.
            guided |= isCloser(door, dinosaur);
        }
        if (guided && door.kind() != DoorKind.DOOR) {
            return true;
        }
        AccessLevel required = required(door);
        for (ServerPlayer player : facility.domes().waitsForHand(door) ? List.<ServerPlayer>of() : level.players()) {
            if (!player.isSpectator() && player.isAlive() && isNear(door, zone, player) && facility.clearanceOf(player).allows(required)) {
                return true;
            }
        }
        for (SecurityUnit unit : facility.security().units()) {
            if (unit instanceof SecurityRobot robot && robot.level() == level && robot.isTravelling()
                    && isNear(door, zone.inflate((robot.roomAlong() - robot.getBbWidth()) / 2, 0, (robot.roomAlong() - robot.getBbWidth()) / 2), robot)) {
                return true;
            }
        }
        // Cars that drive by themselves come through like robots, and those with somebody at the wheel like that person.
        for (VehicleEntity vehicle : level.getEntitiesOfClass(VehicleEntity.class, zone.inflate(CAR_REACH, 0, CAR_REACH), VehicleEntity::isRunning)) {
            boolean may = vehicle.goal().isPresent() || vehicle.getFirstPassenger() instanceof ServerPlayer driver && facility.clearanceOf(driver).allows(required);
            if (may && isCloser(door, vehicle)) {
                return true;
            }
        }
        return false;
    }

    /** On its way somewhere because a robot or a control chip says so. */
    private boolean isGuided(Entity dinosaur) {
        return facility.gateway().isDriven(dinosaur) && !facility.feeding().isEating(dinosaur.getUUID()) && !facility.behavior().isPacing(dinosaur.getUUID()) || facility.mindControl().chip(dinosaur.getUUID())
                .filter(chip -> chip.active() && (chip.order() == ControlOrder.MOVE || chip.order() == ControlOrder.FOLLOW)).isPresent();
    }

    /** In an airlock, only the closer door counts, so the one behind can close. */
    private boolean isNear(DoorRecord door, AABB zone, Entity entity) {
        if (!zone.intersects(entity.getBoundingBox())) {
            return false;
        }
        return isCloser(door, entity);
    }

    /** Closer than the other door of its airlock, if it belongs to one. */
    private boolean isCloser(DoorRecord door, Entity entity) {
        DoorRecord other = door.airlock().map(data::door).orElse(null);
        return other == null || distance(door, entity) <= distance(other, entity);
    }

    private static double distance(DoorRecord door, Entity entity) {
        return door.area().box().distanceToSqr(entity.position());
    }
}
