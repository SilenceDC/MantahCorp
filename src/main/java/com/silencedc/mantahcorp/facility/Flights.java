package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.supply.FlightPath;
import com.silencedc.mantahcorp.supply.LandingSite;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Supply flights. When one is due, the plane comes to the first beacon whose surroundings are loaded, and brings what
 * the depots around it lack. The next flight counts from the last delivery, so a plane that got lost is sent again.
 */
public final class Flights {
    public enum Answer { COMING, ALREADY_COMING, DENIED, NO_BEACON, NO_WATER, NO_DEPOT, NOTHING_NEEDED }

    private static final int CHECK_INTERVAL = 40;
    /** If a flight that was due could not start, it is tried again after this long. */
    private static final int RETRY = 1200;
    private static final int DAY = 24000;
    /** Depots this close to the beacon are filled. */
    static final double SERVES = 64;
    private static final int LOST_AFTER = 100;
    private static final int MOST_RESENT = 3;

    private final Facility facility;
    private final FacilityData data;
    @Nullable
    private SeaplaneEntity plane;
    private int seenAge;
    private long movedAt;
    private boolean warned;
    private int resent;

    Flights(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    void tick(long now) {
        if (now % CHECK_INTERVAL != 0) {
            return;
        }
        if (plane != null) {
            if (plane.tickCount != seenAge) {
                seenAge = plane.tickCount;
                movedAt = now;
            }
            if (plane.isRemoved() || now - movedAt > LOST_AFTER) {
                boolean onItsWay = plane.phase() == SeaplaneEntity.Phase.ARRIVING;
                plane.discard();
                plane = null;
                data.changed(Topic.SUPPLY);
                // The world stopped moving around it, so nobody got anything.
                if (onItsWay && resent < MOST_RESENT) {
                    resent++;
                    start();
                }
            }
            return;
        }
        if (data.settings().supplyFlights() && now >= data.nextFlight() && !beacons().isEmpty()) {
            Answer answer = start();
            if (answer != Answer.COMING) {
                data.setNextFlight(now + RETRY);
            }
            if (answer == Answer.NO_WATER && !warned) {
                facility.log(Severity.WARNING, "flight_no_water", "");
            }
            warned = answer == Answer.NO_WATER;
        }
    }

    public Optional<SeaplaneEntity> plane() {
        return Optional.ofNullable(plane).filter(p -> !p.isRemoved());
    }

    List<DeviceRecord> beacons() {
        return data.devices().stream().filter(device -> device.type() == Type.BEACON).toList();
    }

    /** By hand, also when flights by themselves are switched off. */
    public Answer call(ServerPlayer player) {
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            return Answer.DENIED;
        }
        resent = 0;
        return start();
    }

    private Answer start() {
        if (plane().isPresent()) {
            return Answer.ALREADY_COMING;
        }
        if (beacons().isEmpty()) {
            return Answer.NO_BEACON;
        }
        Answer answer = Answer.NO_WATER;
        for (DeviceRecord beacon : beacons()) {
            ServerLevel level = facility.levelOf(beacon.dimension());
            if (level == null || !level.isPositionEntityTicking(beacon.pos())) {
                continue;
            }
            if (facility.supplies().depotsNear(beacon, SERVES).isEmpty()) {
                answer = Answer.NO_DEPOT;
                continue;
            }
            List<ItemStack> cargo = facility.supplies().order(beacon);
            if (cargo.isEmpty()) {
                answer = Answer.NOTHING_NEEDED;
                continue;
            }
            FlightPath path = LandingSite.find(level, beacon.pos()).orElse(null);
            if (path == null) {
                answer = Answer.NO_WATER;
                continue;
            }
            plane = SeaplaneEntity.send(level, path, beacon.pos(), cargo);
            seenAge = -1;
            movedAt = facility.now();
            facility.log(Severity.INFO, "flight_coming", "%d, %d".formatted(beacon.pos().getX(), beacon.pos().getZ()));
            data.changed(Topic.SUPPLY);
            return Answer.COMING;
        }
        return answer;
    }

    public void landed() {
        resent = 0;
        facility.log(Severity.INFO, "flight_landed", "");
        data.changed(Topic.SUPPLY);
    }

    /** Moves one stack into the depots. False once there is nothing left, or no room for what is left. */
    public boolean unload(SeaplaneEntity from, BlockPos beacon) {
        if (!(from.level() instanceof ServerLevel level)) {
            return false;
        }
        DeviceRecord place = facility.devices().at(level, beacon).orElse(null);
        if (place == null) {
            return false;
        }
        for (int i = 0; i < from.cargo().size(); i++) {
            ItemStack stack = from.cargo().get(i);
            for (DeviceRecord depot : facility.supplies().depotsNear(place, SERVES)) {
                if (!(level.getBlockEntity(depot.pos()) instanceof Container box)) {
                    continue;
                }
                ItemStack left = SupplyBlockEntity.put(box, stack);
                if (left.getCount() < stack.getCount()) {
                    if (left.isEmpty()) {
                        from.cargo().remove(i);
                    } else {
                        from.cargo().set(i, left);
                    }
                    level.playSound(null, depot.pos(), ModSounds.CARGO.get(), SoundSource.BLOCKS, 0.8F, 1);
                    data.changed(Topic.SUPPLY);
                    return true;
                }
            }
        }
        return false;
    }

    public void delivered(SeaplaneEntity from) {
        data.setNextFlight(facility.now() + (long) data.settings().supplyDays() * DAY);
        if (from.cargo().isEmpty()) {
            facility.log(Severity.INFO, "flight_delivered", "");
        } else {
            facility.log(Severity.WARNING, "flight_no_room", "");
        }
    }

    /** After the number of days was changed. */
    void reschedule(int before) {
        long last = data.nextFlight() - (long) before * DAY;
        if (data.nextFlight() > facility.now()) {
            data.setNextFlight(Math.max(facility.now(), last + (long) data.settings().supplyDays() * DAY));
        }
    }
}
