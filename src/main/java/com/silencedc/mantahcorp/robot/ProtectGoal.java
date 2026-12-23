package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;

/**
 * Deals with whatever attacks the person the robot escorts, or the robot itself, and with escaped
 * dinosaurs on the hunt. It never touches
 * players, other robots or pets. Its weapon is the EMP pulse, which puts dinosaurs to sleep unhurt.
 */
final class ProtectGoal extends Goal {
    private static final int SEARCH_INTERVAL = 10;
    private static final double WATCH_RANGE = 16;
    private static final double LEASH = 24;
    private static final int REMEMBER = 100;
    private static final double FIRE_RANGE = 10;
    private static final int COOLDOWN = 12;

    private final BradXEntity robot;
    private final Travel travel;
    private LivingEntity threat;
    private int searchAt;
    private int readyAt;
    /** When the charging pulse goes off, or 0 if none is charging. */
    private int firesAt;

    ProtectGoal(BradXEntity robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (robot.order() == UnitOrder.STANDBY || robot.tickCount < searchAt) {
            return false;
        }
        searchAt = robot.tickCount + SEARCH_INTERVAL;
        threat = findThreat();
        return threat != null;
    }

    @Nullable
    private LivingEntity findThreat() {
        Player person = robot.order() == UnitOrder.FOLLOW ? robot.leader() : null;
        if (person != null) {
            LivingEntity attacker = recentAttacker(person);
            if (attacker != null) {
                return attacker;
            }
            Mob hunter = robot.level().getEntitiesOfClass(Mob.class, person.getBoundingBox().inflate(WATCH_RANGE),
                            mob -> mob.getTarget() == person && isThreat(mob)).stream()
                    .min(Comparator.comparingDouble(person::distanceToSqr)).orElse(null);
            if (hunter != null) {
                return hunter;
            }
        }
        LivingEntity attacker = recentAttacker(robot);
        return attacker != null ? attacker : looseHunter();
    }

    /** An escaped dinosaur nearby that goes for a person, a robot or another dinosaur of the facility. */
    @Nullable
    private LivingEntity looseHunter() {
        Facility facility = robot.facility().orElse(null);
        if (facility == null) {
            return null;
        }
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            if (dinosaur instanceof LivingEntity hunter && isThreat(hunter) && facility.security().incident(hunter.getUUID()).filter(Incident::alarming).isPresent()
                    && facility.isHunting(hunter)) {
                return hunter;
            }
        }
        return null;
    }

    @Nullable
    private LivingEntity recentAttacker(LivingEntity victim) {
        LivingEntity attacker = victim.getLastHurtByMob();
        boolean recent = victim.tickCount - victim.getLastHurtByMobTimestamp() < REMEMBER;
        return attacker != null && recent && isThreat(attacker) ? attacker : null;
    }

    private boolean isThreat(LivingEntity entity) {
        return entity.isAlive() && entity.level() == robot.level() && robot.distanceToSqr(entity) < LEASH * LEASH
                && !BradXEntity.isFriendly(entity) && !robot.isSubdued(entity);
    }

    @Override
    public boolean canContinueToUse() {
        return threat != null && robot.order() != UnitOrder.STANDBY && isThreat(threat);
    }

    @Override
    public void start() {
        travel.reset();
        firesAt = 0;
        robot.setLow(false);
        robot.setAlert(true);
    }

    @Override
    public void stop() {
        travel.stop();
        threat = null;
        firesAt = 0;
        robot.cancelPulse();
        robot.setAlert(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (threat == null) {
            return; // Given up. Minecraft may tick a goal once more before it stops it.
        }
        robot.getLookControl().setLookAt(threat, 30, robot.getMaxHeadXRot());
        if (firesAt > 0) {
            if (robot.tickCount >= firesAt) {
                firesAt = 0;
                readyAt = robot.tickCount + COOLDOWN;
                robot.firePulse(threat);
            }
            return;
        }
        boolean clearShot = robot.distanceTo(threat) < FIRE_RANGE && robot.hasClearShot(threat);
        if (!clearShot) {
            robot.setLow(true); // Now it has to run.
            if (travel.tick(threat.position(), 1.5, true) == Travel.Status.BLOCKED) {
                searchAt = robot.tickCount + REMEMBER;
                threat = null;
            }
        } else {
            travel.stop();
            if (robot.tickCount >= readyAt) {
                firesAt = robot.tickCount + BradXEntity.CHARGE_TICKS;
                robot.chargePulse();
            }
        }
    }
}
