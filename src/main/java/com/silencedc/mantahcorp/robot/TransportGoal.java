package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.MedicalCase.Stage;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.UUID;

/** Fetches a sleeping dinosaur, takes it home, treats it if it is hurt, and puts it down. */
final class TransportGoal extends Goal {
    private static final double AT_HOME = 2.5;
    /** It is well enough to be left alone. */
    private static final float HEALTHY = 0.9F;
    private static final int TREAT_FOR_AT_MOST = 2400;
    private static final int RETRY_INTERVAL = 100;
    private static final int WARNING_INTERVAL = 6000;
    /** Blocks beside the middle line of a bay. */
    private static final double IN_LINE = 0.9;
    private static final double OUT_OF_LINE = 1.3;
    private static final double BESIDE = 4;
    private static final double SAME_FLOOR = 2;
    private static final int BACK_OUT_AT_MOST = 200;
    private static final int REVERSE_AT_MOST = 300;
    private static final double OTHER_FLOOR = 4;
    private static final double ESCORT_NEAR = 40;
    private static final int WAIT_FOR_ESCORT = 600;

    private final TransporterEntity truck;
    private final Travel travel;
    private int retryAt;
    private int waitingSince;
    private int treatedSince;
    private int warnAgainAt;
    /** It stands in line with the bay and only has to roll straight in. */
    private boolean linedUp;
    private int reverseSince;
    private int backingSince;
    private BayRecord leaving;

    TransportGoal(TransporterEntity truck) {
        this.truck = truck;
        this.travel = truck.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return truck.mission() != null;
    }

    @Override
    public void start() {
        travel.reset();
        retryAt = 0;
        waitingSince = 0;
        treatedSince = 0;
        linedUp = false;
        reverseSince = 0;
        backingSince = 0;
        truck.setAlert(true);
    }

    @Override
    public void stop() {
        travel.stop();
        truck.setAlert(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Incident incident = truck.mission();
        Facility facility = truck.facility().orElse(null);
        if (incident == null || facility == null || truck.isWinching()) {
            return;
        }
        UUID id = incident.dinosaurId();
        LivingEntity cargo = truck.cargo().orElse(null);
        if (cargo != null && cargo.getUUID().equals(id)) {
            BayRecord bay = facility.medical().bayFor(id).orElse(null);
            if (bay != null) {
                park(bay);
            } else if (facility.medical().caseOf(id).filter(c -> c.stage() == Stage.TRANSPORT).isPresent() && incident.care().isPresent()) {
                travel.stop(); // Waits for a free bay.
            } else if (!leaveBay(facility)) {
                bringHome(facility, cargo);
            }
            return;
        }
        Entity dinosaur = facility.liveDinosaurs().find(id).orElse(null);
        if (dinosaur != null && truck.isInReach(dinosaur)) {
            travel.stop();
            truck.load(dinosaur); // Refused while it is awake. Then the others deal with it.
            return;
        }
        FacilityPos known = incident.position();
        Vec3 target = dinosaur != null ? dinosaur.position() : new Vec3(known.x(), known.y(), known.z());
        double within = TransporterEntity.WINCH_REACH - 0.5 + (dinosaur != null ? dinosaur.getBbWidth() / 2 : 0);
        if (travel.tick(target, within, true) == Travel.Status.BLOCKED) {
            facility.security().reportUnreachable(truck, facility.now());
        }
    }

    /** How far the nearest door is. A dinosaur that wakes up next to a gate keeps it shut, and the truck inside. */
    private double fromDoors(Facility facility, Vec3 place) {
        return Math.sqrt(facility.data().doors().stream().filter(door -> door.area().isIn(truck.level()))
                .mapToDouble(door -> door.area().box().distanceToSqr(place)).min().orElse(0));
    }

    /** Lines up in front of the bay, rolls in, and stands still. The deck is the operating table. */
    private void park(BayRecord bay) {
        reverseSince = 0;
        if (truck.isDockedAt(bay)) {
            travel.stop();
            truck.setAlert(false);
            truck.settle(bay.dock(), bay.yaw());
            return;
        }
        truck.setAlert(true);
        Vec3 out = Vec3.atLowerCornerOf(bay.entry().getNormal());
        Vec3 from = truck.position().subtract(bay.dock());
        double along = from.dot(out);
        double across = from.dot(Vec3.atLowerCornerOf(bay.entry().getClockWise().getNormal()));
        double run = bay.approach().distanceTo(bay.dock());
        // On another floor it may well stand right below the bay, or above it.
        boolean sameFloor = Math.abs(from.y) < SAME_FLOOR;
        if (!sameFloor) {
            linedUp = false;
        }
        if (linedUp && (Math.abs(across) > OUT_OF_LINE || along > run + 3 || along < -2)) {
            linedUp = false;
        }
        if (!linedUp) {
            if (sameFloor && along > 0 && along < run + 1.5 && Math.abs(across) < IN_LINE) {
                travel.stop();
                linedUp = true;
                backingSince = 0;
            } else if (sameFloor && along > 0 && along < run + 1 && Math.abs(across) < BESIDE && backOut(bay, across)) {
                travel.stop();
            } else if (truck.tickCount >= retryAt && travel.tick(bay.approach(), IN_LINE, false) == Travel.Status.BLOCKED) {
                retryAt = truck.tickCount + RETRY_INTERVAL;
                truck.facility().ifPresent(this::warnStuck);
            }
            return;
        }
        // Back to the middle line on the way in, by a few degrees.
        float correction = (float) Mth.clamp(across * 14, -14, 14) * (along > 1.5 ? 1 : 0);
        truck.creep(along > 0.05 ? 0.7F : along < -0.3 ? -0.5F : 0, bay.yaw() + correction);
        if (Math.abs(along) <= 0.4) {
            truck.settle(bay.dock(), bay.yaw());
        }
    }

    /** Too close to drive a curve: it steers back to the middle line while it reverses. False if that leads nowhere. */
    private boolean backOut(BayRecord bay, double across) {
        if (backingSince == 0) {
            backingSince = truck.tickCount;
        }
        int time = truck.tickCount - backingSince;
        if (time > BACK_OUT_AT_MOST) {
            if (time > 2 * BACK_OUT_AT_MOST) {
                backingSince = 0;
            }
            return false;
        }
        truck.creep(-0.7F, bay.yaw() - (float) Mth.clamp(across * 14, -20, 20));
        return true;
    }

    /** Backs out of a bay before it turns. True while it does. */
    private boolean leaveBay(Facility facility) {
        BayRecord bay = facility.bays().at(truck.level(), BlockPos.containing(truck.position().subtract(0, 0.5, 0))).orElse(null);
        if (bay == null && reverseSince == 0) {
            return false;
        }
        if (bay != null && reverseSince == 0) {
            reverseSince = truck.tickCount;
            leaving = bay;
            truck.setAlert(true);
        }
        Vec3 from = truck.position().subtract(leaving.dock());
        double along = from.dot(Vec3.atLowerCornerOf(leaving.entry().getNormal()));
        if (along >= leaving.approach().distanceTo(leaving.dock()) - 1 || truck.tickCount - reverseSince > REVERSE_AT_MOST) {
            reverseSince = 0;
            linedUp = false;
            return false;
        }
        travel.stop();
        truck.creep(-0.7F, leaving.yaw());
        return true;
    }

    private void warnStuck(Facility facility) {
        if (truck.tickCount >= warnAgainAt) {
            warnAgainAt = truck.tickCount + WARNING_INTERVAL;
            boolean tooSmall = truck.cargo().flatMap(cargo -> facility.homeOf(cargo.getUUID())).filter(home -> facility.elevators().isTooSmall(truck, home)).isPresent();
            facility.warnAbout(truck, tooSmall ? "elevator_too_small" : "transport_stuck");
        }
    }

    /** They do not all fit into one car, so at the other end it waits for those who go along, but not forever. */
    private boolean waitsForEscort(Facility facility) {
        Incident incident = truck.mission();
        boolean behind = incident != null && facility.security().units().stream().anyMatch(unit -> unit != truck && incident.crew().contains(unit.unitId())
                && unit instanceof SecurityRobot robot && robot.level() == truck.level() && Math.abs(robot.getY() - truck.getY()) > OTHER_FLOOR && robot.distanceTo(truck) < ESCORT_NEAR);
        if (!behind) {
            waitingSince = 0;
            return false;
        }
        if (!facility.elevators().isClear(truck)) {
            return false;
        }
        if (waitingSince == 0) {
            waitingSince = truck.tickCount;
        }
        return truck.tickCount - waitingSince < WAIT_FOR_ESCORT;
    }

    private void bringHome(Facility facility, LivingEntity cargo) {
        UUID id = cargo.getUUID();
        Vec3 home = facility.homeOf(id).orElse(null);
        if (home == null || truck.tickCount < retryAt) {
            return;
        }
        if (waitsForEscort(facility)) {
            travel.stop();
            return;
        }
        boolean arrived = false;
        switch (travel.tick(home, AT_HOME, false)) {
            case ARRIVED -> arrived = true;
            // Inside but not in the middle is good enough. Anywhere else it waits and tries again,
            // because a gate stays shut while another dinosaur is close to it.
            case BLOCKED -> {
                arrived = facility.isAtHome(id, truck.position());
                retryAt = truck.tickCount + RETRY_INTERVAL;
                if (!arrived) {
                    warnStuck(facility);
                }
            }
            case MOVING -> { }
        }
        if (!arrived) {
            return;
        }
        if (treatedSince == 0) {
            treatedSince = truck.tickCount;
        }
        boolean hurt = cargo.getHealth() < cargo.getMaxHealth() * Math.min(HEALTHY, truck.healsUpTo());
        if (hurt && truck.tickCount - treatedSince < TREAT_FOR_AT_MOST) {
            return;
        }
        if (!truck.unload(place -> facility.isAtHome(id, place), place -> fromDoors(facility, place))) {
            retryAt = truck.tickCount + RETRY_INTERVAL;
        }
    }
}
