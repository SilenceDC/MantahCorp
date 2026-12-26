package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/** Looks around in the water near its post, and always somewhere else. */
final class SwimRoundsGoal extends Goal {
    private static final int REACH = 40;
    private static final int TRIES = 12;
    private static final int PAUSE = 40;
    private static final int NOTHING_FOUND = 60;

    private final WaterDroneEntity drone;
    private final Travel travel;
    @Nullable
    private Vec3 place;
    private int pause;

    SwimRoundsGoal(WaterDroneEntity drone) {
        this.drone = drone;
        this.travel = drone.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return drone.order() == UnitOrder.ROUNDS;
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
        if (place == null) {
            place = look();
            travel.reset();
            pause = place == null ? NOTHING_FOUND : 0;
        } else if (travel.tick(place, 1.5, false) != Travel.Status.MOVING) {
            place = null;
            pause = PAUSE;
        }
    }

    /** The one of a few places in the water that is farthest from here. */
    @Nullable
    private Vec3 look() {
        BlockPos middle = drone.post() == null ? drone.blockPosition() : drone.post();
        Vec3 best = null;
        for (int i = 0; i < TRIES; i++) {
            Vec3 at = Vec3.atCenterOf(middle.offset(drone.getRandom().nextInt(2 * REACH + 1) - REACH, drone.getRandom().nextInt(17) - 10, drone.getRandom().nextInt(2 * REACH + 1) - REACH));
            if (drone.level().isLoaded(BlockPos.containing(at)) && SwimTravel.isWater(drone.level(), at) && SwimTravel.isWater(drone.level(), at.add(0, 1, 0))
                    && (best == null || at.distanceToSqr(drone.position()) > best.distanceToSqr(drone.position()))) {
                best = at;
            }
        }
        return best;
    }
}
