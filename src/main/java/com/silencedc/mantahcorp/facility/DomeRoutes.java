package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeRoute;
import com.silencedc.mantahcorp.dome.DomeRoute.Kind;
import com.silencedc.mantahcorp.dome.DomeRoute.Step;
import com.silencedc.mantahcorp.dome.DomeRoute.Traveller;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/** Shows robots and guided dinosaurs the way into, out of and around domes. */
public final class DomeRoutes {
    /** Ground that differs more than this from where one stands is probably a roof or a ravine. */
    private static final int LEVEL_GROUND = 12;

    private static final int ROOF = 3;

    /** Dinosaurs stop up to two and a half blocks short of where they are sent. Waiting for more would be forever. */
    private static final double IMPRECISE = 3.2;

    /** Going out of one dome and into another, in blocks of way. */
    private static final double THROUGH_ANOTHER = 64;

    private final Facility facility;

    DomeRoutes(Facility facility) {
        this.facility = facility;
    }

    /** What to do next on the way to a place: go there, go somewhere else first, or give up. */
    public Step next(SecurityRobot robot, Vec3 to) {
        return next(robot, to, sizeOf(robot), false);
    }

    /** Where to lead a dinosaur next. They use only gates, because doors do not open for them. */
    Vec3 lead(Entity dinosaur, Vec3 to) {
        Step step = next(dinosaur, to, sizeOf(dinosaur), true);
        return step.kind() == Kind.VIA ? step.place() : to;
    }

    static Traveller sizeOf(Entity who) {
        if (who instanceof VehicleEntity vehicle) {
            return new Traveller(vehicle.getBbWidth(), vehicle.model().length(), vehicle.getBbHeight());
        }
        return who instanceof SecurityRobot robot ? new Traveller(robot.roomAcross(), robot.roomAlong(), Math.min(robot.getBbHeight(), 7))
                : new Traveller(who.getBbWidth(), who.getBbWidth(), who.getBbHeight(), Math.max(IMPRECISE, who.getBbWidth()));
    }

    /** How far it is from one place to another for somebody who has to use the airlocks. */
    double distance(Entity who, Vec3 from, Vec3 to) {
        double length = from.distanceTo(to);
        for (DomeRecord dome : facility.data().domes()) {
            if (!dome.stands() || !dome.isIn(who.level())) {
                continue;
            }
            boolean starts = dome.contains(from, 1);
            if (starts == dome.contains(to, 1)) {
                continue;
            }
            if (starts) {
                length += THROUGH_ANOTHER;
                continue;
            }
            Traveller size = sizeOf(who);
            double best = Double.MAX_VALUE;
            for (int i = 0; i < dome.tunnels().size(); i++) {
                DomeShape.Entrance e = dome.tunnels().get(i);
                if (size.width() <= 2 * e.half() + 1 && size.height() <= e.height() && canPass(dome, i, !(who instanceof SecurityRobot))) {
                    Vec3 gate = Vec3.atBottomCenterOf(dome.center().offset(e.at(e.to() + 1, 0, 0)));
                    best = Math.min(best, from.distanceTo(gate) + gate.distanceTo(to));
                }
            }
            length = best == Double.MAX_VALUE ? length + THROUGH_ANOTHER : best;
        }
        return length;
    }

    /** Whether there is a roof over it. Then it is in a corridor, a hall or a lobby, and not on open ground. */
    private static boolean isIndoors(Entity who) {
        return who.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, who.getBlockX(), who.getBlockZ()) > who.getY() + who.getBbHeight() + 0.5;
    }

    private Step next(Entity who, Vec3 to, Traveller size, boolean gatesOnly) {
        boolean indoors = isIndoors(who);
        for (DomeRecord dome : facility.data().domes()) {
            if (!dome.stands() || !dome.isIn(who.level())) {
                continue;
            }
            DomeRoute route = new DomeRoute(dome.shape(), dome.tunnels(), Domes.AREA_BELOW, dome.dig() || indoors);
            Step step = route.next(dome.inward(who.position()), dome.inward(to), size, tunnel -> canPass(dome, tunnel, gatesOnly));
            if (step.kind() == Kind.VIA) {
                return new Step(Kind.VIA, inWorld(dome, step, who));
            }
            if (step.kind() == Kind.SHUT) {
                return step;
            }
        }
        return new Step(Kind.DIRECT, to);
    }

    /** Doors are listed tunnel by tunnel. One that somebody took out is no obstacle. */
    private boolean canPass(DomeRecord dome, int tunnel, boolean gatesOnly) {
        if (gatesOnly && !dome.tunnels().get(tunnel).gate()) {
            return false;
        }
        if (dome.doors().size() != dome.tunnels().size() * 2) {
            return true;
        }
        for (UUID id : dome.doors().subList(tunnel * 2, tunnel * 2 + 2)) {
            Optional<DoorRecord> door = facility.doors().door(id);
            if (door.filter(d -> d.mode() == DoorMode.LOCKED || gatesOnly && d.kind() != DoorKind.GATE).isPresent()) {
                return false;
            }
        }
        return true;
    }

    /** Places in front of doors are level with the floor of the dome. Around it the ground may rise and fall. */
    private static Vec3 inWorld(DomeRecord dome, Step step, Entity who) {
        Vec3 place = step.place();
        BlockPos center = dome.center();
        double x = center.getX() + 0.5 + place.x;
        double z = center.getZ() + 0.5 + place.z;
        double y = center.getY() + place.y;
        Level level = who.level();
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!dome.dig() && !dome.contains(new Vec3(x, y, z), Domes.AREA_BELOW) && level.isLoaded(pos)) {
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
            // Far above a gate is the roof of a lobby, and not the ground.
            boolean roof = step.gate() && ground > y + ROOF;
            if (!roof && Math.abs(ground - who.getY()) <= LEVEL_GROUND) {
                y = ground;
            }
        }
        return new Vec3(x, y, z);
    }
}
