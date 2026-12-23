package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Optional;

/**
 * Gets behind an escaped dinosaur and drives it back to its containment area. The incident closes, and
 * the robot is released, once the dinosaur is inside.
 */
final class EscortDinosaurGoal extends Goal {
    private static final double DRIVE_RANGE = 9;
    private static final double RUN_FROM = 5;
    /** Behind a truck, or beside a dinosaur that sleeps. */
    private static final double GUARD = 7;
    private static final double OTHER_FLOOR = 4;
    private static final double SHOOT_RANGE = 14;
    private static final int HOME_INTERVAL = 100;

    private final SecurityRobot robot;
    private final Travel travel;
    private Incident known;
    private Vec3 home;
    private boolean carry;
    private int findHomeAt;
    private final EscortProgress progress;
    /** When the charged pulse leaves, or 0. */
    private int shootAt;

    EscortDinosaurGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        this.progress = new EscortProgress(robot);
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
            home = null;
            findHomeAt = 0;
            progress.reset();
        }
        if (robot.tickCount >= findHomeAt) {
            findHomeAt = robot.tickCount + HOME_INTERVAL;
            home = facility.homeOf(incident.dinosaurId()).orElse(home);
            carry = facility.mustBeCarried(dinosaur, incident, Optional.ofNullable(home));
        }
        robot.getLookControl().setLookAt(dinosaur, 30, robot.getMaxHeadXRot());

        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (dinosaur.isPassenger() || reading.asleep()) {
            // Somebody has to be there until it is home, also when a truck carries it.
            double keep = GUARD + dinosaur.getBbWidth() / 2;
            incident.askForSleep(false);
            boolean otherFloor = Math.abs(dinosaur.getY() - robot.getY()) > OTHER_FLOOR; // Right below it is not with it.
            if (otherFloor || robot.distanceTo(dinosaur) > keep + 2) {
                if (travel.tick(dinosaur.position(), otherFloor ? 1 : keep, true) == Travel.Status.BLOCKED) {
                    travel.reset(); // Perhaps the truck stands in the way.
                }
            } else {
                travel.stop();
            }
            return;
        }
        // The normal B.R.A.D. has nothing to put it to sleep with, so it goes on as usual.
        if (incident.sedate() || robot instanceof BradXEntity
                && (facility.isHunting(dinosaur) || carry || incident.truckRequested() && facility.security().canTransport(incident.dinosaurId()))) {
            // Closer if there is no clear shot from here.
            if (!putToSleep(dinosaur)) {
                go(facility, dinosaur.position(), 4 + dinosaur.getBbWidth() / 2);
            }
            return;
        }
        // Swimmers and fliers cannot be driven. Asleep they at least stay where they are.
        boolean carried = home != null && (progress.isStuck() || incident.sleepWanted()) && facility.security().canTransport(dinosaur.getUUID());
        if ((carried || reading.marine() || reading.flying()) && putToSleep(dinosaur)) {
            return;
        }
        double reach = DRIVE_RANGE + dinosaur.getBbWidth();
        boolean near = robot.distanceTo(dinosaur) < reach;
        boolean close = near && Math.abs(dinosaur.getY() - robot.getY()) <= OTHER_FLOOR;
        Vec3 way = home == null ? null : facility.routes().lead(dinosaur, home);
        boolean driving = near && way != null && facility.gateway().drive(dinosaur, way);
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
            go(facility, dinosaur.position(), Math.abs(dinosaur.getY() - robot.getY()) > OTHER_FLOOR ? 1 : reach - 2);
        }
        if (driving) {
            progress.watch(facility, dinosaur, home);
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
}
