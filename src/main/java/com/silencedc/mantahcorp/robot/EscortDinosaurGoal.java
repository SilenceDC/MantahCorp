package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Gets behind an escaped dinosaur and drives it back to its containment area. The incident closes, and
 * the robot is released, once the dinosaur is inside.
 */
final class EscortDinosaurGoal extends Goal {
    private static final double DRIVE_RANGE = 9;
    private static final double RUN_FROM = 5;
    private static final double OTHER_LEVEL = 4;
    private static final double SHOOT_RANGE = 14;
    private static final int PROGRESS_CHECK = 400;
    private static final int WARNING_INTERVAL = 6000;

    private final SecurityRobot robot;
    private final Travel travel;
    private Incident known;
    private Vec3 home;
    private double homeDistance;
    private int checkAt;
    private int warnAgainAt;
    private boolean stuck;
    /** When the charged pulse leaves, or 0. */
    private int shootAt;

    EscortDinosaurGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return robot.mission() != null;
    }

    @Override
    public void start() {
        travel.reset();
        known = null;
        shootAt = 0;
        robot.setAlert(true);
    }

    @Override
    public void stop() {
        travel.stop();
        robot.setAlert(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Incident incident = robot.mission();
        Facility facility = robot.facility().orElse(null);
        if (incident == null || facility == null) {
            return;
        }
        Entity dinosaur = facility.liveDinosaurs().find(incident.dinosaurId()).orElse(null);
        if (dinosaur == null) {
            FacilityPos last = incident.position();
            go(facility, new Vec3(last.x(), last.y(), last.z()), 4);
            return;
        }
        if (known != incident) {
            known = incident;
            home = facility.homeOf(incident.dinosaurId()).orElse(null);
            homeDistance = Double.MAX_VALUE;
            stuck = false;
            checkAt = robot.tickCount + PROGRESS_CHECK;
        }
        robot.getLookControl().setLookAt(dinosaur, 30, robot.getMaxHeadXRot());

        // The normal B.R.A.D. has nothing to put it to sleep with, so it goes on as usual.
        if (incident.sedate() || robot instanceof BradXEntity
                && (facility.isHunting(dinosaur) || incident.truckRequested() && facility.security().canTransport(incident.dinosaurId()))) {
            // Closer if there is no clear shot from here.
            if (!facility.gateway().read(dinosaur).asleep() && !putToSleep(dinosaur)) {
                go(facility, dinosaur.position(), 4 + dinosaur.getBbWidth() / 2);
            }
            return;
        }
        if (home != null && (stuck || Math.abs(home.y - dinosaur.getY()) > OTHER_LEVEL)
                && facility.security().canTransport(dinosaur.getUUID()) && putToSleep(dinosaur)) {
            return;
        }
        double reach = DRIVE_RANGE + dinosaur.getBbWidth();
        boolean close = robot.distanceTo(dinosaur) < reach;
        Vec3 way = home == null ? null : facility.routes().lead(dinosaur, home);
        boolean driving = close && way != null && facility.gateway().drive(dinosaur, way);
        Vec3 behind = dinosaur.position();
        if (way != null) {
            Vec3 away = dinosaur.position().subtract(way).multiply(1, 0, 1).normalize();
            behind = behind.add(away.scale(2.5 + dinosaur.getBbWidth() / 2));
        }
        if (close && robot.position().distanceTo(behind) < 2) {
            travel.stop();
        } else if (close) {
            // Exactly behind may be inside a wall. Being near is enough, so a failure here is no problem.
            travel.tick(behind, 1.2, robot.position().distanceTo(behind) > RUN_FROM);
        } else {
            go(facility, dinosaur.position(), reach - 2);
        }
        if (driving) {
            watchProgress(facility, dinosaur);
        }
    }

    /** By order, or because it cannot walk home and has to be carried. True while it aims. */
    private boolean putToSleep(Entity dinosaur) {
        if (!(robot instanceof BradXEntity shooter) || !(dinosaur instanceof LivingEntity target)
                || shooter.isSubdued(target)) {
            return false;
        }
        if (shootAt == 0) {
            if (robot.distanceTo(dinosaur) > SHOOT_RANGE || !shooter.hasClearShot(target)) {
                return false;
            }
            travel.stop();
            shooter.setLow(false);
            shooter.chargePulse();
            shootAt = robot.tickCount + BradXEntity.CHARGE_TICKS;
        } else if (robot.tickCount >= shootAt) {
            shooter.firePulse(target);
            shootAt = 0;
            return false;
        }
        return true;
    }

    private void go(Facility facility, Vec3 target, double within) {
        if (travel.tick(target, within, true) == Travel.Status.BLOCKED) {
            facility.security().reportUnreachable(robot, facility.now());
        }
    }

    /** A dinosaur that gets no closer is probably facing a closed gate. A person has to know. */
    private void watchProgress(Facility facility, Entity dinosaur) {
        if (robot.tickCount < checkAt) {
            return;
        }
        checkAt = robot.tickCount + PROGRESS_CHECK;
        double distance = dinosaur.position().distanceTo(home);
        stuck = distance > homeDistance - 2;
        if (stuck && robot.tickCount >= warnAgainAt) {
            warnAgainAt = robot.tickCount + WARNING_INTERVAL;
            facility.warnAbout(robot, "escort_stuck");
        }
        homeDistance = Math.min(homeDistance, distance);
    }
}
