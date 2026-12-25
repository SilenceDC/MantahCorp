package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.Rounds;
import com.silencedc.mantahcorp.facility.Workshop.Job;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** Goes to a workbench when it is damaged or worn, or when somebody ordered an upgrade, and then back to its order. */
final class WorkshopGoal extends Goal {
    private static final int LOOK_INTERVAL = 60;
    private static final int RETRY_AFTER_FAILURE = 1200;
    private static final int REPAIR = 100;
    private static final int UPGRADE = 200;
    private static final int SPARKS = 12;
    private static final int NOISE = 25;
    private static final double BESIDE = 1.6;

    private final SecurityRobot robot;
    private final Travel travel;
    @Nullable
    private Job job;
    @Nullable
    private Vec3 place;
    private boolean working;
    private int left;
    private int lookAt;

    WorkshopGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    private boolean isFree() {
        UnitOrder order = robot.order();
        return (order == UnitOrder.STAY || order == UnitOrder.PATROL || order == UnitOrder.ROUNDS || order == UnitOrder.INSPECT)
                && !robot.isPassenger() && !robot.isVehicle() && !(robot instanceof BradEntity brad && brad.isDriver());
    }

    @Override
    public boolean canUse() {
        if (robot.tickCount < lookAt || !isFree() || robot.batteryLevel() < SecurityRobot.LOW_BATTERY) {
            return false;
        }
        lookAt = robot.tickCount + LOOK_INTERVAL;
        job = robot.facility().flatMap(facility -> facility.workshop().next(robot)).orElse(null);
        return job != null;
    }

    @Override
    public boolean canContinueToUse() {
        return job != null && isFree();
    }

    @Override
    public void start() {
        travel.reset();
        place = null;
        working = false;
    }

    @Override
    public void stop() {
        travel.stop();
        job = null;
        robot.setInWorkshop(false);
        robot.facility().ifPresent(facility -> facility.workshop().release(robot.unitId()));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Facility facility = robot.facility().orElse(null);
        if (job == null || facility == null || !(robot.level() instanceof ServerLevel level)) {
            return;
        }
        if (working) {
            work(facility, level, job);
            return;
        }
        // A bench far away comes into view on the way.
        if (place == null && level.isLoaded(job.bench())) {
            place = Rounds.beside(level, job.bench()).map(spot -> robot.workingPlace(Vec3.atBottomCenterOf(spot))).orElse(null);
            travel.reset();
            if (place == null) {
                giveUp(facility);
                return;
            }
        }
        // A truck stops where its nose is at the bench.
        switch (travel.tick(place == null ? Vec3.atBottomCenterOf(job.bench()) : place, BESIDE + Math.max(0, robot.roomAlong() / 2 - 1), false)) {
            case ARRIVED -> {
                working = true;
                left = job.upgrade().isPresent() ? UPGRADE : REPAIR;
                robot.setInWorkshop(true);
            }
            case BLOCKED -> giveUp(facility);
            case MOVING -> { }
        }
    }

    private void work(Facility facility, ServerLevel level, Job job) {
        robot.getLookControl().setLookAt(job.bench().getCenter());
        if (!facility.power().isOn(level, job.bench())) {
            return; // It waits for the light to come back.
        }
        if (left % SPARKS == 0) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, robot.getX(), robot.getY(0.7), robot.getZ(), 6, robot.getBbWidth() / 3, robot.getBbHeight() / 5, robot.getBbWidth() / 3, 0.1);
        }
        if (left % NOISE == 0) {
            robot.playSound(ModSounds.TOOL_MARK.get(), 0.6F, 0.8F + robot.getRandom().nextFloat() * 0.3F);
        }
        if (--left <= 0) {
            if (!facility.workshop().finish(robot, job)) {
                lookAt = robot.tickCount + LOOK_INTERVAL;
            }
            this.job = null;
        }
    }

    private void giveUp(Facility facility) {
        lookAt = robot.tickCount + RETRY_AFTER_FAILURE;
        facility.warnAbout(robot, "unit_blocked_workshop");
        job = null;
    }
}
