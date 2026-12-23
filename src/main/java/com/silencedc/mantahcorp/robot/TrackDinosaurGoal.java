package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.security.Incident;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

/**
 * Hurries to the escaped dinosaur and shadows it at a safe distance, keeping it in sight, until the
 * security network releases the robot. When a truck carries it, that means all the way home. A patient it goes up to, and scans. Herding it home needs the other units and comes with them.
 */
final class TrackDinosaurGoal extends Goal {
    private static final double SLACK = 2;
    private static final double RUN_FROM = 6;
    private static final double OTHER_FLOOR = 4;

    private final SecurityRobot robot;
    private final Travel travel;

    TrackDinosaurGoal(SecurityRobot robot) {
        this.robot = robot;
        this.travel = robot.newTravel();
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return robot.mission() != null;
    }

    @Override
    public void start() {
        travel.reset();
        robot.setAlert(robot.mission() == null || robot.mission().care().isEmpty());
    }

    @Override
    public void stop() {
        travel.stop();
        robot.setAlert(false);
        scan(null);
    }

    /** A patient is scanned as long as it is close enough. */
    private void scan(@Nullable Entity patient) {
        if (robot instanceof BradEntity brad) {
            brad.scan(patient);
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Incident incident = robot.mission();
        if (incident == null) {
            return;
        }
        Entity dinosaur = robot.facility().flatMap(f -> f.liveDinosaurs().find(incident.dinosaurId())).orElse(null);
        // While its chunk is unloaded, the last position the network knows is the best lead.
        FacilityPos known = incident.position();
        Vec3 target = dinosaur != null ? dinosaur.position() : new Vec3(known.x(), known.y(), known.z());
        boolean patient = incident.care().isPresent();
        double keep = (dinosaur != null && dinosaur.isPassenger() ? 7 : patient ? 2.5 : 5) + (dinosaur != null ? dinosaur.getBbWidth() / 2 : 0);
        double distance = robot.position().distanceTo(target);
        boolean otherFloor = Math.abs(target.y - robot.getY()) > OTHER_FLOOR; // Right below it is not with it.

        if (dinosaur != null) {
            robot.getLookControl().setLookAt(dinosaur, 30, robot.getMaxHeadXRot());
        }
        scan(patient && dinosaur != null && distance < keep + SLACK + 1 ? dinosaur : null);
        if (distance > keep + SLACK || otherFloor && incident.quiet()) {
            if (travel.tick(target, otherFloor ? 1 : keep, distance > keep + RUN_FROM) == Travel.Status.BLOCKED) {
                if (incident.quiet()) {
                    travel.reset(); // Perhaps the truck stands in the way. Nobody else is needed, so it goes on trying.
                } else {
                    robot.facility().ifPresent(f -> f.security().reportUnreachable(robot, f.now()));
                }
            }
        } else if (distance < keep - SLACK) {
            Vec3 away = robot.position().subtract(target).multiply(1, 0, 1).normalize().scale(4);
            travel.tick(robot.position().add(away), 0.5, true);
        } else {
            travel.stop();
        }
    }
}
