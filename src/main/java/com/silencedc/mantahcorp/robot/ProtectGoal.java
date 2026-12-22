package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;

/**
 * Deals with whatever attacks the person the robot escorts, or the robot itself. It never touches
 * players, other robots or pets. Dinosaurs are put to sleep, not hurt.
 */
final class ProtectGoal extends Goal {
    private static final int SEARCH_INTERVAL = 10;
    private static final double WATCH_RANGE = 16;
    private static final double LEASH = 24;
    private static final int REMEMBER = 100;
    private static final int STRIKE_INTERVAL = 25;
    /** The blow lands when the arm does. */
    private static final int WIND_UP = 6;

    private final BradXEntity robot;
    private final Travel travel;
    private LivingEntity threat;
    private int searchAt;
    private int nextStrike;
    private int landsAt;

    ProtectGoal(BradXEntity robot) {
        this.robot = robot;
        this.travel = new Travel(robot);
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
        return recentAttacker(robot);
    }

    @Nullable
    private LivingEntity recentAttacker(LivingEntity victim) {
        LivingEntity attacker = victim.getLastHurtByMob();
        boolean recent = victim.tickCount - victim.getLastHurtByMobTimestamp() < REMEMBER;
        return attacker != null && recent && isThreat(attacker) ? attacker : null;
    }

    private boolean isThreat(LivingEntity entity) {
        return entity.isAlive() && entity.level() == robot.level() && robot.distanceToSqr(entity) < LEASH * LEASH
                && !(entity instanceof Player) && !(entity instanceof SecurityRobot)
                && !(entity instanceof OwnableEntity pet && pet.getOwnerUUID() != null)
                && !robot.isSubdued(entity);
    }

    @Override
    public boolean canContinueToUse() {
        return landsAt > 0 || threat != null && robot.order() != UnitOrder.STANDBY && isThreat(threat);
    }

    @Override
    public void start() {
        travel.reset();
        landsAt = 0;
        robot.setAlert(true);
    }

    @Override
    public void stop() {
        travel.stop();
        threat = null;
        landsAt = 0;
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
        double reach = 1.8 + threat.getBbWidth() / 2;
        double distance = robot.distanceTo(threat);
        if (landsAt > 0) {
            if (robot.tickCount >= landsAt) {
                landsAt = 0;
                if (threat.isAlive() && distance < reach + 1.5) {
                    robot.subdue(threat);
                }
            }
            return;
        }
        if (distance > reach) {
            if (travel.tick(threat.position(), reach * 0.8, true) == Travel.Status.BLOCKED) {
                searchAt = robot.tickCount + REMEMBER;
                threat = null;
            }
        } else if (robot.tickCount >= nextStrike) {
            travel.stop();
            nextStrike = robot.tickCount + STRIKE_INTERVAL;
            landsAt = robot.tickCount + WIND_UP;
            robot.playStrike();
        }
    }
}
