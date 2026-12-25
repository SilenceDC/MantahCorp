package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Carries out the orders of a control chip. It outranks every goal of the dinosaur without removing
 * any. When orders stop coming, it holds the dinosaur calm for a moment and then lets go, so control
 * ends smoothly and natural behavior always returns.
 */
final class ControlledGoal extends Goal {
    private static final int PRIORITY = -2;
    private static final int LAPSES_AFTER = 30;
    private static final int CALM = 60;
    private static final int STEER_INTERVAL = 10;
    private static final int BITE_INTERVAL = 25;
    private static final double HURRY = 1.4;

    private final Mob dinosaur;
    private final Steering steering;
    private final Stride stride;
    private ControlCommand command = ControlCommand.HOLD;
    private int until;
    private int nextBite;

    private ControlledGoal(Mob dinosaur, Steering steering) {
        this.dinosaur = dinosaur;
        this.steering = steering;
        this.stride = new Stride(dinosaur);
        setFlags(EnumSet.allOf(Flag.class));
    }

    static void command(Mob dinosaur, Steering steering, ControlCommand command) {
        ControlledGoal goal = of(dinosaur);
        if (goal == null) {
            goal = new ControlledGoal(dinosaur, steering);
            dinosaur.goalSelector.addGoal(PRIORITY, goal);
        }
        goal.command = command;
        goal.until = dinosaur.tickCount + LAPSES_AFTER;
    }

    static boolean controls(Mob dinosaur) {
        ControlledGoal goal = of(dinosaur);
        return goal != null && dinosaur.tickCount < goal.until;
    }

    @Nullable
    private static ControlledGoal of(Mob dinosaur) {
        for (WrappedGoal wrapped : dinosaur.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof ControlledGoal goal) {
                return goal;
            }
        }
        return null;
    }

    @Override
    public boolean canUse() {
        return dinosaur.tickCount < until + CALM;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public void start() {
        // At bedtime this replaces Jurassic Reborn's sleep goal, which puts it to sleep on the spot when it ends.
        FacilityEvents.GATEWAY.wake(dinosaur, false);
        steering.stop();
    }

    @Override
    public void stop() {
        steering.stop();
        dinosaur.setTarget(null);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        // Its own instincts keep choosing prey, which must not carry over into the next order.
        dinosaur.setTarget(null);
        if (dinosaur.isSleeping()) {
            return;
        }
        if (dinosaur.tickCount >= until) {
            command = ControlCommand.HOLD;
        }
        boolean steer = dinosaur.tickCount % STEER_INTERVAL == 0;
        if (command.kind() == ControlCommand.Kind.GO && steering.walks() && dinosaur.onGround()
                && dinosaur.position().distanceTo(command.destination()) > command.within() && stride.isBusy(command.destination())) {
            return;
        }
        switch (command.kind()) {
            case HOLD -> {
                if (steer) {
                    steering.stop();
                }
            }
            case GO -> {
                if (steer) {
                    if (dinosaur.position().distanceTo(command.destination()) <= command.within()) {
                        steering.stop();
                    } else {
                        steering.go(command.destination(), command.hurry() ? HURRY : 1);
                    }
                }
            }
            case ATTACK -> attack(command.target(), steer);
        }
    }

    private void attack(@Nullable LivingEntity target, boolean steer) {
        if (target == null || !target.isAlive()) {
            return;
        }
        dinosaur.getLookControl().setLookAt(target, 30, dinosaur.getMaxHeadXRot());
        // The same reach Jurassic Reborn gives its own attacks.
        double reach = dinosaur.getBbWidth() * 0.9 + target.getBbWidth() + 0.5;
        if (dinosaur.distanceTo(target) <= reach || dinosaur.getBoundingBox().inflate(0.25).intersects(target.getBoundingBox())) {
            if (dinosaur.tickCount >= nextBite) {
                nextBite = dinosaur.tickCount + BITE_INTERVAL;
                steering.stop();
                dinosaur.doHurtTarget(target);
            }
        } else if (steer) {
            steering.go(target.position(), HURRY);
        }
    }
}
