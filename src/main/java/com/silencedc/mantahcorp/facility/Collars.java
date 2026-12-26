package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.ControlCommand;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Shock collars: a dinosaur may walk or fly freely around its home. Close to the border the collar beeps. At the border
 * there is one shock, and the dinosaur turns back by itself. The next one comes only after it has healed; until then it is
 * turned back earlier.
 */
public final class Collars {
    public enum Result { PUT_ON, TAKEN_OFF, NOT_A_DINOSAUR, AWAKE, ALREADY_ON, NONE }

    private static final int INTERVAL = 10;
    private static final double WARNS_FROM = 0.9;
    private static final double BACK_AT = 0.6;
    private static final float HEALED = 0.95F;
    /** After that it counts as escaped, and the robots have to help. */
    private static final int RETURNS_WITHIN = 2400;

    private final Facility facility;
    private final FacilityData data;
    /** Since when they are on their way back. */
    private final Map<UUID, Long> returning = new HashMap<>();
    private final Map<UUID, Long> warned = new HashMap<>();

    Collars(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Optional<CollarRecord> collar(UUID dinosaur) {
        return Optional.ofNullable(data.collar(dinosaur));
    }

    /** Needs a sleeping dinosaur, unless forced. It also registers the dinosaur. Its home is its area, or else this place. */
    public Result putOn(Entity dinosaur, boolean force) {
        if (!facility.gateway().isDinosaur(dinosaur) || facility.gateway().read(dinosaur).carcass()) {
            return Result.NOT_A_DINOSAUR;
        }
        UUID id = dinosaur.getUUID();
        if (data.collar(id) != null) {
            return Result.ALREADY_ON;
        }
        if (!force && !facility.gateway().read(dinosaur).asleep()) {
            return Result.AWAKE;
        }
        facility.register(dinosaur, "");
        FacilityPos here = data.dinosaur(id).lastPosition();
        CollarRecord fresh = new CollarRecord(id, here, CollarRecord.USUAL, true, false);
        data.put(areaHome(id).map(home -> new CollarRecord(id, home.pos, home.radius, true, false)).orElse(fresh));
        facility.log(Severity.INFO, "collar_on", nameOf(id));
        return Result.PUT_ON;
    }

    public Result takeOff(Entity dinosaur, boolean force) {
        if (data.collar(dinosaur.getUUID()) == null) {
            return Result.NONE;
        }
        if (!force && !facility.gateway().read(dinosaur).asleep()) {
            return Result.AWAKE;
        }
        forget(dinosaur.getUUID());
        facility.log(Severity.INFO, "collar_off", nameOf(dinosaur.getUUID()));
        return Result.TAKEN_OFF;
    }

    void forget(UUID dinosaur) {
        returning.remove(dinosaur);
        warned.remove(dinosaur);
        data.removeCollar(dinosaur);
    }

    private record Home(FacilityPos pos, int radius) {}

    private Optional<Home> areaHome(UUID dinosaur) {
        DinosaurRecord record = data.dinosaur(dinosaur);
        return record == null ? Optional.empty() : facility.areaOf(record).map((ContainmentArea a) -> {
            double x = (a.minX() + a.maxX() + 1) / 2.0;
            double z = (a.minZ() + a.maxZ() + 1) / 2.0;
            double y = facility.homeOf(dinosaur).map(Vec3::y).orElse((double) a.minY());
            int wide = (int) Math.ceil(Math.hypot(a.maxX() - x, a.maxZ() - z));
            return new Home(new FacilityPos(a.dimension(), x, y, z), Mth.clamp(wide + 32, CollarRecord.LEAST, CollarRecord.MOST));
        });
    }

    /** @param home a new middle, or null for the old one */
    public void change(UUID dinosaur, int radius, boolean on, FacilityPos home) {
        CollarRecord old = data.collar(dinosaur);
        if (old != null) {
            returning.remove(dinosaur);
            data.put(new CollarRecord(dinosaur, home == null ? old.home() : home, Mth.clamp(radius, CollarRecord.LEAST, CollarRecord.MOST), on, old.hurting()));
        }
    }

    public void homeIsItsArea(UUID dinosaur) {
        CollarRecord old = data.collar(dinosaur);
        if (old != null) {
            areaHome(dinosaur).ifPresent(home -> change(dinosaur, old.radius(), old.on(), home.pos));
        }
    }

    /** It turns back right now, without a shock. False if it cannot. */
    public boolean callBack(UUID dinosaur) {
        CollarRecord collar = data.collar(dinosaur);
        if (collar == null || !collar.on() || facility.liveDinosaurs().find(dinosaur).isEmpty()) {
            return false;
        }
        returning.put(dinosaur, facility.now());
        return true;
    }

    public boolean isReturning(UUID dinosaur) {
        return returning.containsKey(dinosaur);
    }

    /** Whether the collar looks after it, so it has not escaped although it is outside its area. */
    public boolean covers(UUID dinosaur, FacilityPos place) {
        CollarRecord collar = data.collar(dinosaur);
        if (collar == null || !collar.on()) {
            return false;
        }
        Long since = returning.get(dinosaur);
        return since != null ? facility.now() - since < RETURNS_WITHIN : collar.away(place) <= collar.radius() + 8;
    }

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        for (CollarRecord collar : List.copyOf(data.collars())) {
            facility.liveDinosaurs().find(collar.dinosaur()).filter(LivingEntity.class::isInstance).ifPresent(dinosaur -> watch(collar, (LivingEntity) dinosaur, now));
        }
    }

    private void watch(CollarRecord collar, LivingEntity dinosaur, long now) {
        UUID id = collar.dinosaur();
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.carcass()) {
            forget(id);
            return;
        }
        if (collar.hurting() && reading.health() >= reading.maxHealth() * HEALED) {
            collar = collar.hurting(false);
            data.put(collar);
        }
        // Whoever carries, leads or commands it is responsible for it.
        boolean led = dinosaur.isPassenger() || facility.mindControl().isCommanded(id) || facility.security().incident(id).filter(i -> i.ordered() || i.care().isPresent()).isPresent();
        if (!collar.on() || reading.asleep() || led) {
            returning.remove(id);
            return;
        }
        double away = collar.away(reading.position());
        if (away == Double.MAX_VALUE) {
            return;
        }
        if (returning.containsKey(id)) {
            if (away <= collar.radius() * BACK_AT) {
                returning.remove(id);
            } else {
                lead(collar, dinosaur);
            }
            return;
        }
        if (away > collar.border()) {
            if (!collar.hurting()) {
                shock(collar, dinosaur);
            }
            returning.put(id, now);
            lead(collar, dinosaur);
        } else if (away > collar.border() * WARNS_FROM && now - warned.getOrDefault(id, 0L) >= 30) {
            warned.put(id, now);
            dinosaur.level().playSound(null, dinosaur.blockPosition(), ModSounds.SCAN_TICK.get(), SoundSource.NEUTRAL, 1.5F, 1.6F);
        }
    }

    private void shock(CollarRecord collar, LivingEntity dinosaur) {
        data.put(collar.hurting(true));
        ServerLevel level = (ServerLevel) dinosaur.level();
        float strength = CollarRecord.shock(dinosaur.getHealth(), dinosaur.getMaxHealth());
        if (strength > 0) {
            float before = dinosaur.getHealth();
            dinosaur.hurt(level.damageSources().generic(), strength);
            // Whatever else a hit does to it, the collar takes no more than that.
            dinosaur.setHealth(Math.max(dinosaur.getHealth(), before - strength));
        }
        dinosaur.setLastHurtByMob(null);
        double wide = dinosaur.getBbWidth() * 0.4;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, dinosaur.getX(), dinosaur.getY(0.8), dinosaur.getZ(), 40, wide, dinosaur.getBbHeight() * 0.15, wide, 0.3);
        level.playSound(null, dinosaur.blockPosition(), ModSounds.EMP_HIT.get(), SoundSource.NEUTRAL, 1, 1.5F);
        facility.log(Severity.INFO, "collar_shock", nameOf(collar.dinosaur()));
    }

    /** Toward home, through the gates of a dome if one is in the way. */
    private void lead(CollarRecord collar, LivingEntity dinosaur) {
        FacilityPos home = collar.home();
        Vec3 middle = new Vec3(home.x(), home.y(), home.z());
        Vec3 way = dinosaur.position().subtract(middle).multiply(1, 0, 1);
        Vec3 to = middle.add(way.scale(collar.radius() * BACK_AT * 0.7 / Math.max(1, way.length())));
        ServerLevel level = (ServerLevel) dinosaur.level();
        Vec3 ground = level.isLoaded(BlockPos.containing(to)) ? facility.errands().ground(level, Mth.floor(to.x), Mth.floor(to.z)).orElse(to) : new Vec3(to.x, dinosaur.getY(), to.z);
        Vec3 next = facility.guide().lead(dinosaur, ground);
        facility.gateway().control(dinosaur, ControlCommand.go(next, next == ground ? 2 : 1, false));
    }

    private String nameOf(UUID dinosaur) {
        DinosaurRecord record = data.dinosaur(dinosaur);
        return record == null ? "?" : record.name();
    }
}
