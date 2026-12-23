package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.StorageBayBlockEntity;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Robots that wait inside storage bays. They keep their name, their number and their battery, and cost
 * nothing in there. If an incident lacks units, the nearest bays send out what is missing by themselves.
 */
public final class Storage {
    private static final int INTERVAL = 40;
    private static final double HELPS_WITHIN = 128;
    /** Only units with this much charge are sent out by themselves. */
    private static final float READY = 0.3F;
    private static final int REST = 400;
    private static final double BESIDE = 6;

    private record Helper(ServerLevel level, BlockPos bay, long since) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Helper> helpers = new HashMap<>();

    Storage(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    private List<DeviceRecord> bays() {
        return data.devices().stream().filter(device -> device.type() == DeviceRecord.Type.STORAGE).toList();
    }

    /** The name of a bay's record lists who is inside, so that is known even where the world is not loaded. */
    private static List<String> inside(DeviceRecord bay) {
        return bay.name().isEmpty() ? List.of() : Arrays.asList(bay.name().split(","));
    }

    public boolean isStored(UUID unit) {
        return bays().stream().anyMatch(bay -> inside(bay).contains(unit.toString()));
    }

    private void remember(ServerLevel level, BlockPos pos, StorageBayBlockEntity bay) {
        facility.devices().rename(level, pos, String.join(",", bay.units().stream().map(UUID::toString).toList()));
        data.changed(Topic.UNITS);
    }

    /** Returns the last part of the message for the player. */
    public String store(ServerLevel level, BlockPos pos, SecurityRobot robot) {
        if (!(level.getBlockEntity(pos) instanceof StorageBayBlockEntity bay) || robot instanceof TransporterEntity) {
            return "not_this";
        }
        if (bay.isFull()) {
            return "full";
        }
        if (facility.security().assignmentOf(robot.unitId()).isPresent() || robot.isPassenger()) {
            return "busy";
        }
        robot.pack();
        CompoundTag packed = new CompoundTag();
        if (!robot.save(packed)) {
            return "busy";
        }
        facility.stations().release(robot.unitId());
        // Not destroyed, only somewhere else, so the facility keeps its record.
        robot.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        bay.add(packed);
        remember(level, pos, bay);
        level.playSound(null, pos, ModSounds.ROBOT_DOCK.get(), SoundSource.BLOCKS, 1, 0.8F);
        UnitRecord record = data.unit(robot.unitId());
        facility.log(Severity.INFO, "unit_stored", record == null ? "?" : record.name());
        return "stored";
    }

    /** False if it is in no bay, or that one is not loaded. */
    public boolean deploy(UUID unit) {
        for (DeviceRecord device : bays()) {
            ServerLevel level = facility.levelOf(device.dimension());
            if (inside(device).contains(unit.toString()) && level != null && level.isLoaded(device.pos())
                    && level.getBlockEntity(device.pos()) instanceof StorageBayBlockEntity bay) {
                CompoundTag packed = bay.take(unit).orElse(null);
                remember(level, device.pos(), bay);
                return packed != null && unpack(level, device.pos(), packed);
            }
        }
        return false;
    }

    /** Everybody out, also when the bay is broken. */
    public int deployAll(ServerLevel level, BlockPos pos) {
        int out = 0;
        if (level.getBlockEntity(pos) instanceof StorageBayBlockEntity bay) {
            for (UUID unit : bay.units()) {
                out += bay.take(unit).filter(packed -> unpack(level, pos, packed)).isPresent() ? 1 : 0;
            }
            remember(level, pos, bay);
        }
        return out;
    }

    private boolean unpack(ServerLevel level, BlockPos pos, CompoundTag packed) {
        Entity entity = EntityType.loadEntityRecursive(packed, level, loaded -> loaded);
        if (!(entity instanceof SecurityRobot robot)) {
            return false;
        }
        Vec3 place = free(level, pos, robot);
        robot.moveTo(place.x, place.y, place.z, robot.getYRot(), 0);
        robot.setDeltaMovement(Vec3.ZERO);
        robot.order(UnitOrder.STAY, null);
        if (!level.addFreshEntity(robot)) {
            return false;
        }
        robot.connect(); // Now, because an order may follow at once.
        level.playSound(null, pos, ModSounds.ROBOT_POWER_UP.get(), SoundSource.BLOCKS, 1, 1);
        UnitRecord record = data.unit(robot.unitId());
        facility.log(Severity.INFO, "unit_deployed", record == null ? "?" : record.name());
        return true;
    }

    private static Vec3 free(ServerLevel level, BlockPos pos, SecurityRobot robot) {
        double lift = robot instanceof DroneEntity ? 1 : 0;
        for (int distance = 1; distance <= 4; distance++) {
            for (BlockPos spot : BlockPos.betweenClosed(pos.offset(-distance, -1, -distance), pos.offset(distance, 1, distance))) {
                Vec3 place = Vec3.atBottomCenterOf(spot).add(0, lift, 0);
                boolean floor = !level.getBlockState(spot.below()).getCollisionShape(level, spot.below()).isEmpty();
                if (!spot.equals(pos) && floor && level.noCollision(robot, robot.getDimensions(robot.getPose()).makeBoundingBox(place).deflate(0.01))) {
                    return place;
                }
            }
        }
        return Vec3.atBottomCenterOf(pos.above());
    }

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        // Whoever came out to help goes back in when it stands idle beside its bay again.
        helpers.entrySet().removeIf(helper -> goesBack(helper.getKey(), helper.getValue(), now));
        for (Incident incident : data.incidents()) {
            if (incident.state() == Incident.State.RESPONDING) {
                help(incident, now);
            }
        }
    }

    /** True if there is nothing left to do for this one. */
    private boolean goesBack(UUID id, Helper helper, long now) {
        SecurityRobot robot = facility.security().units().stream().filter(unit -> unit.unitId().equals(id) && unit instanceof SecurityRobot)
                .map(SecurityRobot.class::cast).findFirst().orElse(null);
        if (robot == null) {
            return data.unit(id) == null;
        }
        if (robot.order() != UnitOrder.STAY) {
            return true; // Somebody found other work for it.
        }
        boolean idle = now - helper.since > REST && facility.security().assignmentOf(id).isEmpty() && robot.stance() != RobotStance.CHARGING
                && robot.batteryLevel() > READY && robot.level() == helper.level && robot.distanceToSqr(helper.bay.getCenter()) < BESIDE * BESIDE;
        return idle && store(helper.level, helper.bay, robot).equals("stored");
    }

    /** Sends out the kinds of units that an incident is short of. */
    private void help(Incident incident, long now) {
        for (UnitType type : UnitType.values()) {
            for (DeviceRecord bay : incident.vacancies(type) == 0 ? List.<DeviceRecord>of() : bays()) {
                ServerLevel level = facility.levelOf(bay.dimension());
                if (level == null || !bay.dimension().equals(incident.position().dimension())
                        || Math.hypot(bay.pos().getX() - incident.position().x(), bay.pos().getZ() - incident.position().z()) > HELPS_WITHIN) {
                    continue;
                }
                // One at a time from every bay. If that is not enough, the next one follows two seconds later.
                Optional<UUID> unit = inside(bay).stream().map(UUID::fromString)
                        .filter(id -> data.unit(id) != null && data.unit(id).type() == type && data.unit(id).battery() > READY).findFirst();
                if (unit.isPresent() && deploy(unit.get())) {
                    helpers.put(unit.get(), new Helper(level, bay.pos(), now));
                    break;
                }
            }
        }
    }
}
