package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.UUID;

/** Walks around in a dome or paddock and has a look at every dinosaur in it. It finds its own way, so nobody has to plan a route. */
final class InspectGoal extends Goal {
    private static final double SIGHT = 32;
    private static final int LOOK_INTERVAL = 20;
    private static final int PAUSE = 60;
    private static final int NOWHERE_TO_GO = 100;
    private static final int NO_WAY_PAUSE = 600;
    private static final int WARN_AGAIN = 6000;

    private final SecurityRobot robot;
    private final Travel travel;
    @Nullable
    private Vec3 place;
    private int pause;
    private int warnAt;

    InspectGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return robot.order() == UnitOrder.INSPECT;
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
        Facility facility = robot.facility().orElse(null);
        UUID area = robot.inspects().orElse(null);
        if (facility == null) {
            return;
        }
        if (area == null || facility.data().area(area) == null) {
            robot.order(UnitOrder.STAY, null); // The area is gone.
            return;
        }
        if (robot.tickCount % LOOK_INTERVAL == 0) {
            facility.wayFinder().accompany(robot); // It works also when nobody is near.
            for (Entity dinosaur : facility.liveDinosaurs().all()) {
                if (dinosaur.level() == robot.level() && robot.distanceToSqr(dinosaur) < SIGHT * SIGHT && robot.hasLineOfSight(dinosaur)) {
                    facility.inspections().look(robot, area, dinosaur);
                }
            }
        }
        if (pause > 0) {
            pause--;
            return;
        }
        if (place == null) {
            place = facility.inspections().next(robot, area).map(robot::workingPlace).orElse(null);
            travel.reset();
            if (place == null) {
                pause = NOWHERE_TO_GO;
            }
            return;
        }
        // A place it cannot reach, such as one in a pond, is as good as seen.
        if (travel.tick(place, 2, false) != Travel.Status.MOVING) {
            boolean lost = travel.knowsNoWay() && !isIn(facility, area);
            place = null;
            pause = lost ? NO_WAY_PAUSE : PAUSE;
            if (lost && robot.tickCount >= warnAt) {
                warnAt = robot.tickCount + WARN_AGAIN;
                facility.warnAbout(robot, "inspect_no_way", facility.data().area(area).name());
            }
        }
    }

    private boolean isIn(Facility facility, UUID area) {
        return facility.areas().contains(facility.data().area(area), robot.unitPosition());
    }
}
