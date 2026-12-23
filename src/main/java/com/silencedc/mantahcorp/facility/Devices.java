package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.infrastructure.AlarmBlock;
import com.silencedc.mantahcorp.infrastructure.ControlPanelBlock;
import com.silencedc.mantahcorp.infrastructure.ControlPanelBlock.Screen;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Control panels, floor markers, warning lights and emergency buttons. */
public final class Devices {
    private static final int INTERVAL = 10;
    private static final int SIREN_INTERVAL = 40;
    private static final int SIREN_FOR_ESCAPE = 300;
    /** A new panel takes the nearest door or elevator this close. */
    private static final double AUTO_CONNECT = 4;

    private final Facility facility;
    private final FacilityData data;

    Devices(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Optional<DeviceRecord> at(Level level, BlockPos pos) {
        return data.devices().stream().filter(device -> device.isAt(level, pos)).findFirst();
    }

    List<DeviceRecord> floors() {
        return data.devices().stream().filter(device -> device.type() == Type.FLOOR).toList();
    }

    public void add(Type type, Level level, BlockPos pos, String name) {
        data.devices().removeIf(device -> device.isAt(level, pos));
        Optional<UUID> target = type == Type.PANEL ? nearest(level, pos) : Optional.empty();
        data.devices().add(new DeviceRecord(type, level.dimension().location().toString(), pos.immutable(), target, name));
        data.changed(Topic.INFRASTRUCTURE);
    }

    public void remove(Level level, BlockPos pos) {
        if (data.devices().removeIf(device -> device.isAt(level, pos))) {
            data.changed(Topic.INFRASTRUCTURE);
        }
    }

    public void rename(Level level, BlockPos pos, String name) {
        data.devices().replaceAll(device -> device.isAt(level, pos) ? device.named(name) : device);
        data.changed(Topic.INFRASTRUCTURE);
    }

    public void control(Level level, BlockPos pos, UUID target) {
        data.devices().replaceAll(device -> device.isAt(level, pos) ? device.controlling(Optional.of(target)) : device);
        data.changed(Topic.INFRASTRUCTURE);
    }

    /** A door or elevator is gone. */
    void forget(UUID target) {
        data.devices().replaceAll(device -> device.target().filter(target::equals).isPresent() ? device.controlling(Optional.empty()) : device);
    }

    /** An elevator took the devices in its car along. */
    void carry(BlockArea from, BlockArea to) {
        int up = to.min().getY() - from.min().getY();
        data.devices().replaceAll(device -> device.dimension().equals(from.dimension()) && from.contains(device.pos()) ? device.at(device.pos().above(up)) : device);
        data.changed(Topic.INFRASTRUCTURE);
    }

    private Optional<UUID> nearest(Level level, BlockPos pos) {
        UUID best = null;
        double bestDistance = AUTO_CONNECT * AUTO_CONNECT;
        for (DoorRecord door : data.doors()) {
            double distance = door.area().isIn(level) ? door.area().box().distanceToSqr(pos.getCenter()) : Double.MAX_VALUE;
            if (distance < bestDistance) {
                best = door.id();
                bestDistance = distance;
            }
        }
        for (ElevatorRecord elevator : data.elevators()) {
            if (!elevator.car().isIn(level)) {
                continue;
            }
            // Beside the shaft, at any height, and before any door if it is inside the car.
            double distance = elevator.car().contains(pos) ? -1 : elevator.car().atHeight(pos.getY()).box().distanceToSqr(pos.getCenter());
            if (distance < bestDistance && facility.elevators().floors(elevator).stream().anyMatch(floor -> Math.abs(floor.pos().getY() - pos.getY()) < 4)
                    || distance < 0) {
                best = elevator.id();
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    public void press(ServerPlayer player, BlockPos pos) {
        UUID target = at(player.level(), pos).flatMap(DeviceRecord::target).orElse(null);
        ElevatorRecord elevator = target == null ? null : data.elevator(target);
        if (elevator != null) {
            facility.elevators().press(player, elevator, pos);
            return;
        }
        String answer = target == null ? "blank" : facility.doors().press(player, target);
        String name = target == null ? "" : facility.doors().door(target).map(DoorRecord::name).orElse("");
        player.displayClientMessage(Component.translatable("message.mantahcorp.door." + answer, name), true);
    }

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        boolean escape = data.incidents().stream().anyMatch(Incident::alarming);
        boolean blackout = facility.power().anyBlackout();
        boolean siren = now % SIREN_INTERVAL == 0 && (data.lockdown()
                || data.incidents().stream().anyMatch(incident -> incident.alarming() && now - incident.openedAt() < SIREN_FOR_ESCAPE));
        for (DeviceRecord device : List.copyOf(data.devices())) {
            ServerLevel level = device.type() == Type.FLOOR ? null : facility.levelOf(device.dimension());
            if (level == null || !level.isLoaded(device.pos())) {
                continue;
            }
            BlockState state = level.getBlockState(device.pos());
            BlockState shown = state;
            if (state.getBlock() instanceof ControlPanelBlock) {
                shown = state.setValue(ControlPanelBlock.SCREEN, screen(device));
            } else if (state.getBlock() instanceof AlarmBlock) {
                shown = state.setValue(AlarmBlock.LIT, data.lockdown() || escape || blackout || facility.areas().anySealed());
                if (siren) {
                    level.playSound(null, device.pos(), ModSounds.SIREN.get(), SoundSource.BLOCKS, 2, 1);
                }
            }
            if (shown != state) {
                level.setBlock(device.pos(), shown, Block.UPDATE_CLIENTS);
            }
        }
    }

    private Screen screen(DeviceRecord panel) {
        UUID target = panel.target().orElse(null);
        if (target == null) {
            return Screen.BLANK;
        }
        DoorRecord door = data.door(target);
        if (door == null) {
            return data.elevator(target) == null ? Screen.BLANK : Screen.ELEVATOR;
        }
        if (facility.doors().isOpen(target)) {
            return Screen.OPEN;
        }
        return door.mode() == DoorMode.LOCKED || facility.doors().isRestricted(door) ? Screen.LOCKED : Screen.SHUT;
    }
}
