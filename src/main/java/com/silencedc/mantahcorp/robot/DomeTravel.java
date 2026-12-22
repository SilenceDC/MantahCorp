package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.dome.DomeRoute;
import com.silencedc.mantahcorp.facility.Facility;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Goes through the airlocks of domes, and around domes that are in the way. Like {@link ElevatorTravel} it
 * wraps the robot's usual way of travelling, so no goal has to know about domes.
 */
final class DomeTravel implements Travel {
    private static final int LOOK_INTERVAL = 10;
    private static final double ARRIVED = 1.4;
    /** An airlock can be busy for a while, so one failure means little there. */
    private static final int PATIENCE = 4;

    private final SecurityRobot robot;
    private final Travel feet;
    /** Where to go first, or null if the way is clear. */
    @Nullable
    private Vec3 via;
    private int lookIn;
    private int failures;

    DomeTravel(SecurityRobot robot, Travel feet) {
        this.robot = robot;
        this.feet = feet;
    }

    @Override
    public void reset() {
        feet.reset();
        via = null;
        lookIn = 0;
        failures = 0;
    }

    @Override
    public void stop() {
        feet.stop();
        reset();
    }

    @Override
    public Status tick(Vec3 target, double within, boolean run) {
        Facility facility = robot.facility().orElse(null);
        if (facility == null || robot.position().distanceTo(target) <= within) {
            via = null;
            return feet.tick(target, within, run);
        }
        if (--lookIn <= 0) {
            lookIn = LOOK_INTERVAL;
            DomeRoute.Step step = facility.routes().next(robot, target);
            if (step.kind() == DomeRoute.Kind.SHUT) {
                stop();
                return Status.BLOCKED;
            }
            Vec3 next = step.kind() == DomeRoute.Kind.VIA ? robot.workingPlace(step.place()) : null;
            if (via != null && next == null) {
                failures = 0;
            }
            via = next;
        }
        if (via == null) {
            return feet.tick(target, within, run);
        }
        switch (feet.tick(via, ARRIVED, run)) {
            case ARRIVED -> {
                lookIn = 0;
                failures = 0;
            }
            case BLOCKED -> {
                if (++failures >= PATIENCE) {
                    stop();
                    return Status.BLOCKED;
                }
            }
            case MOVING -> { }
        }
        return Status.MOVING;
    }
}
