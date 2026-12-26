package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.ControlCommand;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Brings an escaped dinosaur home through the water. The drones swim behind it, left and right, with an energy wall between
 * them, and the dinosaur goes where there is no wall. Buoys let it pass as long as it is led.
 */
final class HerdGoal extends Goal {
    private static final double LEADS_FROM = 14;
    private static final double WALL_FROM = 16;
    private static final int STEER_INTERVAL = 10;
    private static final int HOME_INTERVAL = 60;
    private static final int GIVE_UP_AFTER = 1200;

    private final WaterDroneEntity drone;
    private final Travel travel;
    @Nullable
    private Vec3 home;
    private int findHomeAt;
    private double best;
    private int since;

    HerdGoal(WaterDroneEntity drone) {
        this.drone = drone;
        this.travel = drone.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return drone.mission() != null;
    }

    @Override
    public void start() {
        travel.reset();
        home = null;
        findHomeAt = 0;
        best = Double.MAX_VALUE;
        since = drone.tickCount;
        drone.setAlert(true);
    }

    @Override
    public void stop() {
        travel.stop();
        drone.unlink();
        drone.setAlert(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Incident incident = drone.mission();
        Facility facility = drone.facility().orElse(null);
        if (incident == null || facility == null) {
            return;
        }
        Entity dinosaur = facility.liveDinosaurs().find(incident.dinosaurId()).orElse(null);
        if (dinosaur == null || dinosaur.level() != drone.level()) {
            drone.unlink();
            FacilityPos last = incident.position();
            if (travel.tick(drone.workingPlace(new Vec3(last.x(), last.y(), last.z())), 6, true) == Travel.Status.BLOCKED) {
                facility.security().reportUnreachable(drone, facility.now());
            }
            return;
        }
        DinosaurReading reading = facility.gateway().read(dinosaur);
        drone.getLookControl().setLookAt(dinosaur, 30, 60);
        if (drone.tickCount >= findHomeAt) {
            findHomeAt = drone.tickCount + HOME_INTERVAL;
            home = facility.homeOf(incident.dinosaurId()).map(floor -> inTheMiddle(floor, dinosaur)).orElse(home);
        }
        List<WaterDroneEntity> crew = crew(incident);
        int index = Math.max(0, crew.indexOf(drone));
        Vec3 way = home == null ? dinosaur.getLookAngle() : home.subtract(dinosaur.position());
        way = new Vec3(way.x, 0, way.z);
        way = way.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : way.normalize();
        double side = crew.size() < 2 ? 0 : (index % 2 == 0 ? 1 : -1) * (dinosaur.getBbWidth() / 2 + 2.5);
        double back = dinosaur.getBbWidth() / 2 + 3 + index / 2 * 2;
        Vec3 place = dinosaur.position().add(0, Math.min(1, dinosaur.getBbHeight() / 2), 0).subtract(way.scale(back)).add(way.z * side, 0, -way.x * side);
        double away = drone.distanceTo(dinosaur);
        // Beside a shore there may be no water behind it. Then as close as it gets.
        Vec3 aim = SwimTravel.isWater(drone.level(), place) ? place : drone.workingPlace(dinosaur.position());
        if (travel.tick(aim, 0.8, true) == Travel.Status.BLOCKED && away > LEADS_FROM) {
            facility.security().reportUnreachable(drone, facility.now());
            return;
        }
        if (crew.size() > 1 && index == 0 && away < WALL_FROM && crew.get(1).distanceTo(dinosaur) < WALL_FROM) {
            drone.linkTo(crew.get(1));
        } else {
            drone.unlink();
        }
        if (home == null || reading.asleep() || away > LEADS_FROM) {
            return;
        }
        facility.buoys().lead(incident.dinosaurId());
        double left = home.subtract(dinosaur.position()).horizontalDistance();
        if (left < best - 2) {
            best = left;
            since = drone.tickCount;
        } else if (drone.tickCount - since > GIVE_UP_AFTER) {
            facility.security().reportUnreachable(drone, facility.now());
            return;
        }
        if (drone.tickCount % STEER_INTERVAL == 0 && crew.stream().noneMatch(other -> other != drone && other.distanceTo(dinosaur) < away)) {
            facility.gateway().control(dinosaur, ControlCommand.go(home, 2, true));
        }
    }

    /** Above the ground there and below the surface, as deep as the dinosaur is now if that is possible. */
    private Vec3 inTheMiddle(Vec3 floor, Entity dinosaur) {
        double low = floor.y + 0.5;
        double high = floor.y;
        while (high < floor.y + 60 && SwimTravel.isWater(drone.level(), new Vec3(floor.x, high + 0.5, floor.z))) {
            high++;
        }
        return new Vec3(floor.x, Mth.clamp(dinosaur.getY(), low, Math.max(low, high - dinosaur.getBbHeight() - 0.5)), floor.z);
    }

    private List<WaterDroneEntity> crew(Incident incident) {
        List<WaterDroneEntity> crew = new ArrayList<>();
        for (UUID id : incident.crew()) {
            if (((ServerLevel) drone.level()).getEntity(id) instanceof WaterDroneEntity other && other.mission() == incident) {
                crew.add(other);
            }
        }
        return crew;
    }
}
