package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.core.WideBody;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Makes a dinosaur walk where it is driven. It outranks the dinosaur's own goals without removing any,
 * and it lapses by itself, so natural behavior returns the moment nobody drives it.
 */
final class DrivenGoal extends Goal {
    private static final int PRIORITY = -1;
    private static final int LAPSES_AFTER = 30;
    private static final int REPATH_INTERVAL = 10;
    private static final int LOOK_INTERVAL = 40;
    private static final int ASIDE_FOR = 25;
    private static final double HARDLY_MOVED = 0.4;
    private static final double ARRIVED = 1.5;
    private static final double STRAIGHT = 5;

    private final Mob dinosaur;
    private Vec3 destination = Vec3.ZERO;
    private int until;
    /** Where it was at the last look, and until when it steps aside. */
    private Vec3 last = Vec3.ZERO;
    private int lookAt;
    private int asideUntil;

    private DrivenGoal(Mob dinosaur) {
        this.dinosaur = dinosaur;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    static void drive(Mob dinosaur, Vec3 destination) {
        DrivenGoal goal = of(dinosaur);
        if (goal == null) {
            goal = new DrivenGoal(dinosaur);
            dinosaur.goalSelector.addGoal(PRIORITY, goal);
        }
        goal.destination = destination;
        goal.until = dinosaur.tickCount + LAPSES_AFTER;
    }

    static boolean isDriven(Mob dinosaur) {
        DrivenGoal goal = of(dinosaur);
        return goal != null && goal.canUse();
    }

    @Nullable
    private static DrivenGoal of(Mob dinosaur) {
        for (WrappedGoal wrapped : dinosaur.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof DrivenGoal goal) {
                return goal;
            }
        }
        return null;
    }

    @Override
    public boolean canUse() {
        return dinosaur.tickCount < until;
    }

    @Override
    public void start() {
        // At bedtime this replaces Jurassic Reborn's sleep goal, which puts it to sleep on the spot when it ends.
        FacilityEvents.GATEWAY.wake(dinosaur, false);
    }

    @Override
    public void stop() {
        dinosaur.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    private double away() {
        return destination.subtract(dinosaur.position()).horizontalDistance();
    }

    @Override
    public void tick() {
        dinosaur.setTarget(null);
        if (dinosaur.tickCount >= lookAt) {
            lookAt = dinosaur.tickCount + LOOK_INTERVAL;
            Path path = dinosaur.getNavigation().getPath();
            // It has somewhere to walk and does not get on, so its body is caught on a corner. In front of a shut gate it just waits.
            boolean caught = path != null && (!path.isDone() || path.canReach()) && away() > ARRIVED && dinosaur.position().distanceTo(last) < HARDLY_MOVED;
            last = dinosaur.position();
            Vec3 aside = caught && dinosaur instanceof PathfinderMob walker ? DefaultRandomPos.getPos(walker, 4, 2) : null;
            if (aside != null) {
                asideUntil = dinosaur.tickCount + ASIDE_FOR;
                dinosaur.getNavigation().moveTo(aside.x, aside.y, aside.z, 1);
            }
        }
        if (dinosaur.tickCount < asideUntil) {
            return;
        }
        Path walked = dinosaur.getNavigation().getPath();
        if ((walked == null || walked.isDone() && walked.canReach()) && away() > ARRIVED && away() < STRAIGHT) {
            // Paths can end some blocks short. The rest is straight ahead.
            dinosaur.getMoveControl().setWantedPosition(destination.x, destination.y, destination.z, 1);
        }
        if (dinosaur.tickCount % REPATH_INTERVAL == 0) {
            // Paths are planned for the corner of a body, so a large dinosaur would end up beside the place.
            Vec3 aim = WideBody.aim(dinosaur.position(), destination, dinosaur.getBbWidth());
            dinosaur.getNavigation().moveTo(aim.x, aim.y, aim.z, 1);
        }
    }
}
