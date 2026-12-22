package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.world.entity.Entity;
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
    private static final int PROGRESS_CHECK = 400;
    private static final int WARNING_INTERVAL = 6000;

    private final SecurityRobot robot;
    private final Travel travel;
    private Incident known;
    private Vec3 home;
    private double homeDistance;
    private int checkAt;
    private int warnAgainAt;

    EscortDinosaurGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = new Travel(robot);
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
            checkAt = robot.tickCount + PROGRESS_CHECK;
        }
        robot.getLookControl().setLookAt(dinosaur, 30, robot.getMaxHeadXRot());

        double reach = DRIVE_RANGE + dinosaur.getBbWidth();
        boolean close = robot.distanceTo(dinosaur) < reach;
        boolean driving = close && home != null && facility.gateway().drive(dinosaur, home);
        Vec3 behind = dinosaur.position();
        if (home != null) {
            Vec3 away = dinosaur.position().subtract(home).multiply(1, 0, 1).normalize();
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
        if (distance > homeDistance - 2 && robot.tickCount >= warnAgainAt) {
            warnAgainAt = robot.tickCount + WARNING_INTERVAL;
            facility.warnAbout(robot, "escort_stuck");
        }
        homeDistance = Math.min(homeDistance, distance);
    }
}
