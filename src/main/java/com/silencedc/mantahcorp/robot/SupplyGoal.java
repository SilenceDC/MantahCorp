package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.Rounds;
import com.silencedc.mantahcorp.facility.Supplies.Job;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Between its other duties a robot carries supplies from a depot to wherever they run short. An incident interrupts
 * it at any time; it keeps what it carries and goes on afterwards.
 */
final class SupplyGoal extends Goal {
    private static final int LOOK_INTERVAL = 60;
    private static final int RETRY_AFTER_FAILURE = 2400;
    private static final int HANDLING = 25;
    private static final int ACCOMPANY_INTERVAL = 40;
    private static final double BESIDE = 1.6;

    private final SecurityRobot robot;
    private final Travel travel;
    @Nullable
    private Job job;
    /** Where it stands to reach the box. */
    @Nullable
    private Vec3 place;
    private int handling;
    private int lookAt;
    private int accompanyAt;

    SupplyGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    private boolean isFree() {
        UnitOrder order = robot.order();
        return (order == UnitOrder.STAY || order == UnitOrder.PATROL || order == UnitOrder.ROUNDS) && !robot.isPassenger()
                && !(robot instanceof BradEntity brad && brad.isDriver());
    }

    @Override
    public boolean canUse() {
        if (robot.tickCount < lookAt || !isFree() || robot.batteryLevel() < SecurityRobot.LOW_BATTERY) {
            return false;
        }
        lookAt = robot.tickCount + LOOK_INTERVAL;
        job = robot.facility().flatMap(facility -> facility.supplies().next(robot, robot.post() == null ? robot.blockPosition() : robot.post())).orElse(null);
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
        handling = 0;
    }

    @Override
    public void stop() {
        travel.stop();
        job = null;
        robot.facility().ifPresent(facility -> facility.supplies().release(robot.unitId()));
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
        boolean fetching = robot.carried().isEmpty();
        BlockPos box = fetching ? job.depot().orElse(null) : job.target();
        if (box == null) {
            job = null;
            return;
        }
        // The way may be long, through land where nobody is.
        if (robot.tickCount >= accompanyAt) {
            accompanyAt = robot.tickCount + ACCOMPANY_INTERVAL;
            facility.wayFinder().accompany(robot);
            facility.wayFinder().keep(level, box);
        }
        if (!level.isLoaded(box)) {
            if (travel.tick(Vec3.atBottomCenterOf(box), BESIDE, false) == Travel.Status.BLOCKED) {
                giveUp(facility);
            }
            return;
        }
        if (handling > 0) {
            robot.getLookControl().setLookAt(box.getCenter());
            if (--handling == 0) {
                handle(facility, level, box, fetching);
            }
            return;
        }
        if (place == null) {
            place = Rounds.beside(level, box).map(spot -> robot.workingPlace(Vec3.atBottomCenterOf(spot))).orElse(null);
            travel.reset();
            if (place == null) {
                giveUp(facility);
                return;
            }
        }
        switch (travel.tick(place, BESIDE, false)) {
            case ARRIVED -> handling = HANDLING;
            case BLOCKED -> giveUp(facility);
            case MOVING -> { }
        }
    }

    private void handle(Facility facility, ServerLevel level, BlockPos box, boolean fetching) {
        if (fetching) {
            robot.setCarried(facility.supplies().fetch(level, box, job.item(), job.amount()));
            if (robot.carried().isEmpty()) {
                job = null; // Somebody else took the last ones.
            }
        } else {
            ItemStack left = facility.supplies().bring(level, box, robot.carried());
            robot.setCarried(left);
            job = null; // What did not fit finds another place next time.
        }
        robot.playSound(ModSounds.CARGO.get(), 0.7F, fetching ? 1.1F : 0.9F);
        place = null;
    }

    private void giveUp(Facility facility) {
        lookAt = robot.tickCount + RETRY_AFTER_FAILURE;
        facility.warnAbout(robot, "unit_blocked_supply");
        job = null;
    }
}
