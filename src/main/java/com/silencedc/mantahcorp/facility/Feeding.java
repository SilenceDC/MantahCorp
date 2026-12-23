package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.supply.Ration;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Hungry dinosaurs walk to a feeding station of their own area, and thirsty ones to a trough. They are led like by a
 * robot, but that does not count for doors: no gate opens because somebody goes to eat.
 */
public final class Feeding {
    private static final int INTERVAL = 10;
    /** Looking for food is done less often than following somebody who found it. */
    private static final int LOOK_EVERY = 40;
    private static final int HUNGRY = 60;
    private static final int SATED = 95;
    private static final int EATING = 60;
    /** It gets there in this time or tries again later. */
    private static final int PATIENCE = 1200;
    private static final int SULKING = 2400;
    private static final double FAR = 64;
    /** Those who swim or fly cannot be led. What they eat is thrown to them. */
    private static final double THROW = 20;

    private static final class Meal {
        final DeviceRecord place;
        final long since;
        long eatingSince = -1;

        Meal(DeviceRecord place, long since) {
            this.place = place;
            this.since = since;
        }
    }

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Meal> meals = new HashMap<>();
    private final Map<UUID, Long> waiting = new HashMap<>();

    Feeding(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    void tick(long now) {
        if (!data.settings().feeding() || data.devices().stream().noneMatch(Feeding::isFood)) {
            meals.clear();
            return;
        }
        for (Entity dinosaur : List.copyOf(facility.liveDinosaurs().all())) {
            if ((now + dinosaur.getId()) % INTERVAL == 0) {
                look(dinosaur, now);
            }
        }
        if (now % PATIENCE == 0) {
            meals.keySet().removeIf(id -> facility.liveDinosaurs().find(id).isEmpty());
            waiting.values().removeIf(until -> until < now);
        }
    }

    private static boolean isFood(DeviceRecord device) {
        return device.type() == Type.FEEDER || device.type() == Type.TROUGH;
    }

    /** Whether it is on its way to a meal, which must not open a gate for it. */
    public boolean isEating(UUID dinosaur) {
        return meals.containsKey(dinosaur);
    }

    private void look(Entity dinosaur, long now) {
        UUID id = dinosaur.getUUID();
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.carcass() || reading.asleep() || dinosaur.getVehicle() != null || !(dinosaur.level() instanceof ServerLevel level)
                || facility.mindControl().isCommanded(id) || facility.security().incident(id).isPresent()) {
            meals.remove(id);
            return;
        }
        Meal meal = meals.get(id);
        if (meal == null) {
            if ((now + dinosaur.getId()) % LOOK_EVERY == 0 && waiting.getOrDefault(id, 0L) <= now) {
                choose(dinosaur, reading).ifPresent(place -> meals.put(id, new Meal(place, now)));
            }
            return;
        }
        if (!data.devices().contains(meal.place) || !level.isLoaded(meal.place.pos())) {
            meals.remove(id);
            return;
        }
        Vec3 place = Vec3.atBottomCenterOf(meal.place.pos());
        boolean led = !reading.marine() && !reading.flying();
        double reach = led ? reading.width() / 2 + 2 : THROW;
        if (meal.eatingSince >= 0 || dinosaur.position().distanceTo(place) <= reach) {
            if (meal.eatingSince < 0) {
                meal.eatingSince = now;
            }
            if (led) {
                facility.gateway().drive(dinosaur, dinosaur.position()); // It stands still.
            }
            if (now - meal.eatingSince >= EATING) {
                serve(level, dinosaur, reading, meal.place);
                meals.remove(id);
            }
        } else if (now - meal.since > PATIENCE || !led) {
            waiting.put(id, now + SULKING);
            meals.remove(id);
        } else {
            facility.gateway().drive(dinosaur, place);
        }
    }

    private Optional<DeviceRecord> choose(Entity dinosaur, DinosaurReading reading) {
        Vitals vitals = facility.gateway().vitals(dinosaur);
        boolean thirsty = vitals.water() < HUNGRY;
        boolean hungry = vitals.energy() < HUNGRY;
        if (!thirsty && !hungry) {
            return Optional.empty();
        }
        double far = reading.marine() || reading.flying() ? THROW : FAR;
        Comparator<DeviceRecord> nearest = Comparator.comparingDouble(device -> device.pos().distToCenterSqr(dinosaur.position()));
        List<DeviceRecord> open = data.devices().stream().filter(device -> isFood(device) && device.isIn(dinosaur.level())
                && device.pos().closerToCenterThan(dinosaur.position(), far) && facility.supplies().serves(device, dinosaur)).sorted(nearest).toList();
        Optional<DeviceRecord> water = thirsty ? open.stream().filter(device -> device.type() == Type.TROUGH).findFirst() : Optional.empty();
        Optional<DeviceRecord> food = hungry ? open.stream().filter(device -> device.type() == Type.FEEDER
                && facility.supplies().box(device).filter(box -> ration(box, dinosaur).isPresent()).isPresent()).findFirst() : Optional.empty();
        return vitals.water() <= vitals.energy() ? water.or(() -> food) : food.or(() -> water);
    }

    /** Something in this box that it eats. */
    private Optional<Ration> ration(Container box, Entity dinosaur) {
        return facility.supplies().diet(dinosaur).stream().filter(ration -> box.countItem(ration.item()) > 0).findFirst();
    }

    private void serve(ServerLevel level, Entity dinosaur, DinosaurReading reading, DeviceRecord place) {
        Vec3 at = place.pos().getCenter();
        if (place.type() == Type.TROUGH) {
            facility.gateway().water(dinosaur, SATED);
            level.playSound(null, place.pos(), ModSounds.DRINK.get(), SoundSource.NEUTRAL, 0.8F, 1);
            level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.3, at.z, 16, 0.3, 0.1, 0.3, 0.1);
            return;
        }
        Container box = facility.supplies().box(place).orElse(null);
        Ration ration = box == null ? null : ration(box, dinosaur).orElse(null);
        if (ration == null) {
            return; // Somebody else was faster.
        }
        int full = Ration.portions(reading.width(), data.settings().foodUse().factor);
        ItemStack eaten = SupplyBlockEntity.take(box, ration.item(), full);
        int energy = facility.gateway().vitals(dinosaur).energy();
        facility.gateway().feed(dinosaur, Math.min(SATED, energy + (int) Math.ceil(SATED * (double) eaten.getCount() / full)));
        facility.supplies().changed();
        level.playSound(null, place.pos(), ModSounds.EAT.get(), SoundSource.NEUTRAL, 1, reading.width() > 2 ? 0.7F : 1);
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, eaten), at.x, at.y + 0.3, at.z, 20, 0.3, 0.1, 0.3, 0.08);
    }
}
