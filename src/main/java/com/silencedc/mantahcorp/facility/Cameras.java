package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.center.CameraBlockEntity;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.CameraRecord.Alert;
import com.silencedc.mantahcorp.center.Contact;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Security cameras: where they hang, where they look, and whom they see. Once a second each loaded one goes
 * through the dinosaurs, units and players the facility knows anyway. The world is never searched.
 */
public final class Cameras {
    private static final int INTERVAL = 20;
    /** Out of view for this long, a dinosaur is news again. */
    private static final int FORGET = 400;
    private static final int FIRST_RANGE = 24;
    private static final int FIRST_PITCH = 25;

    private record Sighting(UUID camera, UUID dinosaur) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, List<Contact>> contacts = new HashMap<>();
    private final Map<Sighting, Long> seen = new HashMap<>();

    Cameras(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Optional<CameraRecord> at(Level level, BlockPos pos) {
        String dimension = level.dimension().location().toString();
        return data.cameras().stream().filter(camera -> camera.pos().equals(pos) && camera.dimension().equals(dimension)).findFirst();
    }

    public void add(ServerLevel level, BlockPos pos, Direction mount) {
        if (at(level, pos).isPresent()) {
            return;
        }
        String name = "";
        for (int number = 1; name.isEmpty(); number++) {
            String candidate = "Camera " + number;
            name = data.cameras().stream().anyMatch(camera -> camera.name().equals(candidate)) ? "" : candidate;
        }
        int yaw = mount.getAxis().isHorizontal() ? (int) mount.toYRot() : 0;
        put(new CameraRecord(UUID.randomUUID(), name, level.dimension().location().toString(), pos.immutable(), mount, yaw, FIRST_PITCH, FIRST_RANGE, Alert.STRAYS)
                .turned(yaw, FIRST_PITCH));
        facility.log(Severity.INFO, "camera_added", name);
    }

    public void remove(Level level, BlockPos pos) {
        at(level, pos).ifPresent(camera -> {
            data.removeCamera(camera.id());
            contacts.remove(camera.id());
            facility.log(Severity.WARNING, "camera_removed", camera.name());
        });
    }

    /** Saves a camera and turns its head in the world. */
    public void put(CameraRecord camera) {
        data.put(camera);
        ServerLevel level = facility.levelOf(camera.dimension());
        if (level != null && level.isLoaded(camera.pos()) && level.getBlockEntity(camera.pos()) instanceof CameraBlockEntity head) {
            head.turn(camera.yaw(), camera.pitch());
        }
    }

    public void rename(UUID id, String wanted) {
        CameraRecord camera = data.camera(id);
        String name = Areas.cleanName(wanted);
        if (camera != null && !name.isEmpty()) {
            put(camera.named(name));
        }
    }

    /** Without the chunks around it there is no signal. Nothing is loaded for a camera. */
    public boolean isOnline(CameraRecord camera) {
        ServerLevel level = facility.levelOf(camera.dimension());
        return level != null && level.isLoaded(camera.pos()) && facility.power().isOn(camera);
    }

    public List<Contact> contacts(UUID camera) {
        return contacts.getOrDefault(camera, List.of());
    }

    void tick(long now) {
        if (now % INTERVAL != 0 || data.cameras().isEmpty()) {
            return;
        }
        for (CameraRecord camera : List.copyOf(data.cameras())) {
            ServerLevel level = facility.levelOf(camera.dimension());
            List<Contact> visible = isOnline(camera) ? look(level, camera, now) : List.of();
            if (!visible.equals(contacts.put(camera.id(), visible))) {
                data.changed(Topic.CAMERAS);
            }
        }
        seen.values().removeIf(time -> now - time > FORGET);
    }

    private List<Contact> look(ServerLevel level, CameraRecord camera, long now) {
        List<Contact> visible = new ArrayList<>();
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            if (dinosaur.level() != level || !sees(level, camera, dinosaur)) {
                continue;
            }
            DinosaurRecord record = data.dinosaur(dinosaur.getUUID());
            DinosaurReading reading = facility.gateway().read(dinosaur);
            boolean stray = !reading.carcass() && isStray(record, reading.position());
            visible.add(new Contact(dinosaur.getUUID(), Contact.Kind.DINOSAUR, record == null ? reading.speciesName() : record.name(),
                    dinosaur.getX(), dinosaur.getY(), dinosaur.getZ(), stray));
            boolean wanted = camera.alert() == Alert.ALL || camera.alert() == Alert.STRAYS && stray;
            Sighting sighting = new Sighting(camera.id(), dinosaur.getUUID());
            if (wanted && !reading.carcass() && !seen.containsKey(sighting)) {
                facility.log(stray ? Severity.ALERT : Severity.INFO, record == null ? "camera_stranger" : stray ? "camera_stray" : "camera_seen",
                        camera.name(), record == null ? reading.speciesName() : record.name());
            }
            if (wanted) {
                seen.put(sighting, now);
            }
        }
        for (SecurityUnit unit : facility.security().units()) {
            if (unit instanceof Entity entity && entity.level() == level && sees(level, camera, entity)) {
                UnitRecord record = data.unit(unit.unitId());
                visible.add(new Contact(unit.unitId(), Contact.Kind.UNIT, record == null ? "?" : record.name(), entity.getX(), entity.getY(), entity.getZ(), false));
            }
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && sees(level, camera, player)) {
                visible.add(new Contact(player.getUUID(), Contact.Kind.PERSON, player.getGameProfile().getName(), player.getX(), player.getY(), player.getZ(), false));
            }
        }
        return List.copyOf(visible);
    }

    /** Not registered, or registered and not where it belongs. One that is being moved by order is fine. */
    private boolean isStray(DinosaurRecord record, FacilityPos position) {
        if (record == null) {
            return true;
        }
        ContainmentArea area = facility.areaOf(record).orElse(null);
        return area != null && !record.away() && !facility.areas().contains(area, position)
                && facility.security().incident(record.id()).filter(incident -> incident.ordered()).isEmpty();
    }

    private static boolean sees(ServerLevel level, CameraRecord camera, Entity entity) {
        Vec3 middle = entity.position().add(0, entity.getBbHeight() * 0.6, 0);
        if (!camera.covers(middle)) {
            return false;
        }
        HitResult wall = level.clip(new ClipContext(camera.eye(), middle, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return wall.getType() == HitResult.Type.MISS || wall.getLocation().distanceTo(middle) < entity.getBbWidth() / 2 + 0.5;
    }
}
