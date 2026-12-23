package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Surrounds an escaped dinosaur together with the other drones on the incident, raises barriers
 * between them, and moves the ring home with the dinosaur inside, on elevators too.
 *
 * <p>Nobody hands out places. Every drone works out the same ring from the same crew, so when one is
 * lost the others close the gap by themselves. The first of the crew also drives the dinosaur. Putting it
 * to sleep is up to a B.R.A.D.-X. Only where there is none, a drone does it with gas.
 */
final class FormationGoal extends Goal {
    /** Fewer cannot surround anything. */
    private static final int MIN_RING = 3;
    private static final double SPACING = 1.8;
    private static final double ARRIVED = 1.3;
    private static final double LOST = 3;
    private static final int SEDATION = 600;
    /** Enough to reach a dinosaur that runs in circles, which is faster than the drone can follow. */
    private static final double GAS_RANGE = 4.5;
    /** A B.R.A.D.-X this close to the dinosaur deals with it. */
    private static final double SHOOTER_NEAR = 40;
    private static final int SHOOTER_TIME = 300;
    /** On its way through an elevator the ring cannot stay closed, so whoever is closest leads. */
    private static final double LEAD_FROM = 24;
    private static final int HOME_INTERVAL = 100;

    private final DroneEntity drone;
    private final Travel travel;
    private Vec3 home;
    private int findHomeAt;
    private boolean carry;
    /** Since when it should be put to sleep, or 0. */
    private int wantedSince;
    private int lastWanted;
    private int sprayed;
    private final EscortProgress progress;

    FormationGoal(DroneEntity drone) {
        this.drone = drone;
        this.travel = drone.newTravel();
        this.progress = new EscortProgress(drone);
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
        sprayed = 0;
        carry = false;
        wantedSince = 0;
        progress.reset();
        drone.setAlert(true);
    }

    @Override
    public void stop() {
        travel.stop();
        drone.unlink();
        drone.inPlace = false;
        drone.spraying = false;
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
            // While its chunk is unloaded, the last position the network knows is the best lead.
            open();
            FacilityPos last = incident.position();
            if (travel.tick(drone.workingPlace(new Vec3(last.x(), last.y(), last.z())), 4, true) == Travel.Status.BLOCKED) {
                facility.security().reportUnreachable(drone, facility.now());
            }
            return;
        }
        List<DroneEntity> crew = crew(incident);
        DinosaurReading reading = facility.gateway().read(dinosaur);
        drone.watch(dinosaur.position());
        drone.getLookControl().setLookAt(dinosaur, 30, 60);

        boolean first = !crew.isEmpty() && crew.getFirst() == drone;
        // On an elevator any of them may have to lead, so all of them know the way.
        if (drone.tickCount >= findHomeAt) {
            findHomeAt = drone.tickCount + HOME_INTERVAL;
            home = facility.homeOf(incident.dinosaurId()).orElse(home);
            carry = facility.mustBeCarried(dinosaur, incident, Optional.ofNullable(home));
        }
        if (first && home != null && crew.size() < MIN_RING && !reading.asleep()) {
            // Too few to lead it themselves. If the others get nowhere either, it has to be carried.
            progress.watch(facility, dinosaur, home);
            drone.spraying |= progress.isStuck() && facility.security().canTransport(incident.dinosaurId());
        }
        if (!first || reading.asleep()) {
            drone.spraying = false;
        } else if (incident.sedate() || carry || incident.truckRequested() && facility.security().canTransport(incident.dinosaurId()) || facility.isHunting(dinosaur)) {
            drone.spraying = true;
        }
        if (drone.spraying && leaveItToOthers(incident, dinosaur)) {
            drone.spraying = false;
        } else if (drone.tickCount - lastWanted > SHOOTER_TIME) {
            wantedSince = 0;
        }
        if (drone.spraying) {
            open();
            spray(facility, dinosaur, reading);
            return;
        }
        sprayed = 0;
        boolean closed = takePlace(facility, crew, dinosaur, reading);
        boolean riding = facility.guide().isUnderWay(dinosaur.getUUID());
        if (riding ? drone.distanceTo(dinosaur) < LEAD_FROM && crew.stream().allMatch(other -> other.distanceToSqr(dinosaur) >= drone.distanceToSqr(dinosaur))
                : first && closed) {
            lead(facility, incident, dinosaur, reading);
        }
    }

    /** Putting it to sleep is what a B.R.A.D.-X does. A drone only steps in if there is none, or if that takes too long. */
    private boolean leaveItToOthers(Incident incident, Entity dinosaur) {
        if (!hasShooter(incident, dinosaur)) {
            return false;
        }
        incident.askForSleep(true);
        lastWanted = drone.tickCount;
        if (wantedSince == 0) {
            wantedSince = drone.tickCount;
        }
        return drone.tickCount - wantedSince < SHOOTER_TIME;
    }

    /** A B.R.A.D.-X of the crew is there, and puts it to sleep if that has to be. */
    private boolean hasShooter(Incident incident, Entity dinosaur) {
        for (UUID id : incident.crew()) {
            if (((ServerLevel) drone.level()).getEntity(id) instanceof BradXEntity brad && brad.distanceTo(dinosaur) < SHOOTER_NEAR) {
                return true;
            }
        }
        return false;
    }

    private List<DroneEntity> crew(Incident incident) {
        List<DroneEntity> crew = new ArrayList<>();
        for (UUID id : incident.crew()) {
            if (((ServerLevel) drone.level()).getEntity(id) instanceof DroneEntity other && other.mission() == incident) {
                crew.add(other);
            }
        }
        return crew;
    }

    private void open() {
        drone.inPlace = false;
        drone.unlink();
    }

    // --- The ring ---

    /** Flies to its place in the ring. True once the barrier is closed all the way around. */
    private boolean takePlace(Facility facility, List<DroneEntity> crew, Entity dinosaur, DinosaurReading reading) {
        List<DroneEntity> ring = new ArrayList<>(crew);
        ring.removeIf(other -> other.spraying);
        // Going around in the order they already have keeps drones out of each other's way.
        ring.sort(Comparator.comparingDouble(other -> bearing(dinosaur, other)));
        int index = ring.indexOf(drone);
        if (index < 0) {
            return false;
        }
        double height = Mth.clamp(reading.height() * 0.75, 1.6, 6);
        // Heads and tails reach far beyond a dinosaur's hitbox, about as far as it is tall.
        double radius = Math.max(reading.width() / 2, reading.height()) + SPACING;
        Vec3 place = place(dinosaur, index, ring.size(), radius, height);
        double away = drone.position().distanceTo(place);
        drone.inPlace = away < (drone.inPlace ? LOST : ARRIVED);

        Vec3 aim = place;
        if (drone.position().subtract(place).horizontalDistance() > 3) {
            // Comes in from above, so it never has to pass through the dinosaur.
            Vec3 high = new Vec3(place.x, Math.max(place.y, dinosaur.getY() + reading.height() + 1.5), place.z);
            if (drone.level().noBlockCollision(drone, drone.getBoundingBox().move(high.subtract(drone.position())))) {
                aim = high;
            }
        }
        if (travel.tick(aim, 0.2, away > 1.5) == Travel.Status.BLOCKED && drone.distanceTo(dinosaur) > radius + 6) {
            facility.security().reportUnreachable(drone, facility.now());
            return false;
        }
        boolean closed = ring.size() >= MIN_RING && ring.stream().allMatch(other -> other.inPlace);
        if (closed) {
            drone.linkTo(ring.get((index + 1) % ring.size()), (float) Math.max(1, drone.getY() - dinosaur.getY()));
        } else {
            drone.unlink();
        }
        return closed;
    }

    private static double bearing(Entity dinosaur, Entity other) {
        return Math.atan2(other.getZ() - dinosaur.getZ(), other.getX() - dinosaur.getX());
    }

    private Vec3 place(Entity dinosaur, int index, int count, double radius, double height) {
        double angle = -Math.PI + Math.PI * 2 * (index + 0.5) / count;
        Vec3 center = dinosaur.position().add(0, height, 0);
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        // A wall or a tree in the way makes the ring tighter on that side.
        var hit = drone.level().clip(new ClipContext(center, center.add(out.scale(radius + 0.7)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, drone));
        double room = hit.getType() == HitResult.Type.MISS ? radius : hit.getLocation().distanceTo(center) - 0.8;
        return center.add(out.scale(Math.max(dinosaur.getBbWidth() / 2, Math.min(radius, room))));
    }

    // --- The dinosaur ---

    /** Drives the dinosaur home inside the ring, or keeps it where it is if it has no home to go to. */
    private void lead(Facility facility, Incident incident, Entity dinosaur, DinosaurReading reading) {
        if (reading.asleep()) {
            return;
        }
        if (home != null && progress.isStuck() && facility.security().canTransport(dinosaur.getUUID())) {
            drone.spraying = true; // It cannot walk home, so it has to be carried.
            return;
        }
        if (!facility.gateway().drive(dinosaur, home != null ? facility.guide().lead(dinosaur, home) : dinosaur.position())) {
            // Swimmers and fliers cannot be driven. Asleep it at least stays inside the ring.
            drone.spraying = true;
            return;
        }
        progress.watch(facility, dinosaur, home);
    }

    /** Bigger dinosaurs need more gas, so they take longer. */
    private void spray(Facility facility, Entity dinosaur, DinosaurReading reading) {
        Vec3 above = dinosaur.position().add(0, reading.height() + 1, 0);
        travel.tick(above, 0.3, true);
        if (drone.position().subtract(above).horizontalDistance() > GAS_RANGE + reading.width() / 2 || !drone.hasLineOfSight(dinosaur)) {
            return;
        }
        ServerLevel level = (ServerLevel) drone.level();
        Vec3 nozzle = drone.position().add(0, 0.15, 0);
        Vec3 flow = dinosaur.position().add(0, reading.height() * 0.6, 0).subtract(nozzle).normalize().scale(0.22);
        for (int i = 0; i < 3; i++) {
            level.sendParticles(ModEffects.GAS.get(), nozzle.x, nozzle.y, nozzle.z, 0, flow.x + spread(), flow.y + spread() / 2, flow.z + spread(), 1);
        }
        if (sprayed % 20 == 0) {
            drone.playSound(ModSounds.GAS.get(), 0.8F, 1);
        }
        if (++sprayed >= 20 + 10 * Math.max(reading.width(), reading.height())) {
            sprayed = 0;
            drone.spraying = false;
            facility.gateway().tranquilize(dinosaur, drone.sedation(SEDATION));
            facility.warnAbout(drone, "sedated", dinosaur.getDisplayName().getString());
        }
    }

    private double spread() {
        return (drone.getRandom().nextDouble() - 0.5) * 0.16;
    }
}
