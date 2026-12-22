package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.Incident;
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

    private final TransporterEntity truck;
    private final Travel travel;
    private int retryAt;
    private int treatedSince;
    private int warnAgainAt;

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
        treatedSince = 0;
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
            bringHome(facility, cargo);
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

    private void bringHome(Facility facility, LivingEntity cargo) {
        UUID id = cargo.getUUID();
        Vec3 home = facility.homeOf(id).orElse(null);
        if (home == null || truck.tickCount < retryAt) {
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
                if (!arrived && truck.tickCount >= warnAgainAt) {
                    warnAgainAt = truck.tickCount + WARNING_INTERVAL;
                    facility.warnAbout(truck, "transport_stuck");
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
        boolean hurt = cargo.getHealth() < cargo.getMaxHealth() * HEALTHY;
        if (hurt && truck.tickCount - treatedSince < TREAT_FOR_AT_MOST) {
            return;
        }
        if (!truck.unload(place -> facility.isAtHome(id, place))) {
            retryAt = truck.tickCount + RETRY_INTERVAL;
        }
    }
}
