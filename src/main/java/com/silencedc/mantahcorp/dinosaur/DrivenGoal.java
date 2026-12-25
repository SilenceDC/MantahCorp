package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.core.WideBody;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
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

    private final Mob dinosaur;
    private Vec3 destination = Vec3.ZERO;
    private int until;
    private final Stride stride;

    private DrivenGoal(Mob dinosaur) {
        this.dinosaur = dinosaur;
        this.stride = new Stride(dinosaur);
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

    @Override
    public void tick() {
        dinosaur.setTarget(null);
        if (stride.isBusy(destination)) {
            return;
        }
        if (dinosaur.tickCount % REPATH_INTERVAL == 0) {
            // Paths are planned for the corner of a body, so a large dinosaur would end up beside the place.
            Vec3 aim = WideBody.aim(dinosaur.position(), destination, dinosaur.getBbWidth());
            dinosaur.getNavigation().moveTo(aim.x, aim.y, aim.z, 1);
        }
    }
}
