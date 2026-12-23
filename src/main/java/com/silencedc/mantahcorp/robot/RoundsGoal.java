package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** Looks after the facility. The facility knows which place was left alone the longest, so units do not follow each other. */
final class RoundsGoal extends Goal {
    /** It has a look around at every place. */
    private static final int PAUSE = 80;
    private static final int NOTHING_TO_DO = 200;

    private final SecurityRobot robot;
    private final Travel travel;
    @Nullable
    private Vec3 place;
    private int pause;

    RoundsGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return robot.order() == UnitOrder.ROUNDS;
    }

    @Override
    public void start() {
        travel.reset();
        place = null;
        pause = 0;
    }

    @Override
    public void stop() {
        travel.stop();
        place = null;
        robot.facility().ifPresent(facility -> facility.rounds().release(robot.unitId()));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (pause > 0) {
            pause--;
            return;
        }
        Facility facility = robot.facility().orElse(null);
        if (facility == null) {
            return;
        }
        if (place == null) {
            place = facility.rounds().next(robot, robot.post() == null ? robot.blockPosition() : robot.post()).map(robot::workingPlace).orElse(null);
            travel.reset();
            if (place == null) {
                pause = NOTHING_TO_DO;
            }
            return;
        }
        // Also a place it cannot reach counts as seen, or it would try again and again.
        if (travel.tick(place, 1.5, false) != Travel.Status.MOVING) {
            facility.rounds().seen(robot.unitId());
            place = null;
            pause = PAUSE;
        }
    }
}
