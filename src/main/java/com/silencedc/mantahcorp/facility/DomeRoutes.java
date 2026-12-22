package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeRoute;
import com.silencedc.mantahcorp.dome.DomeRoute.Kind;
import com.silencedc.mantahcorp.dome.DomeRoute.Step;
import com.silencedc.mantahcorp.dome.DomeRoute.Traveller;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.robot.SecurityRobot;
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

    /** Dinosaurs stop up to two and a half blocks short of where they are sent. Waiting for more would be forever. */
    private static final double IMPRECISE = 3.2;

    private final Facility facility;

    DomeRoutes(Facility facility) {
        this.facility = facility;
    }

    /** What to do next on the way to a place: go there, go somewhere else first, or give up. */
    public Step next(SecurityRobot robot, Vec3 to) {
        return next(robot, to, new Traveller(robot.roomAcross(), robot.roomAlong(), Math.min(robot.getBbHeight(), 7)), false);
    }

    /** Where to lead a dinosaur next. They use only gates, because doors do not open for them. */
    public Vec3 lead(Entity dinosaur, Vec3 to) {
        Step step = next(dinosaur, to, new Traveller(dinosaur.getBbWidth(), dinosaur.getBbWidth(), dinosaur.getBbHeight(), Math.max(IMPRECISE, dinosaur.getBbWidth())), true);
        return step.kind() == Kind.VIA ? step.place() : to;
    }

    private Step next(Entity who, Vec3 to, Traveller size, boolean gatesOnly) {
        for (DomeRecord dome : facility.data().domes()) {
            if (!dome.stands() || !dome.isIn(who.level())) {
                continue;
            }
            DomeRoute route = new DomeRoute(dome.shape(), dome.tunnels(), Domes.AREA_BELOW, dome.dig());
            Step step = route.next(dome.inward(who.position()), dome.inward(to), size, tunnel -> canPass(dome, tunnel, gatesOnly));
            if (step.kind() == Kind.VIA) {
                return new Step(Kind.VIA, inWorld(dome, step.place(), who));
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
    private static Vec3 inWorld(DomeRecord dome, Vec3 place, Entity who) {
        BlockPos center = dome.center();
        double x = center.getX() + 0.5 + place.x;
        double z = center.getZ() + 0.5 + place.z;
        double y = center.getY() + place.y;
        Level level = who.level();
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!dome.dig() && !dome.contains(new Vec3(x, y, z), Domes.AREA_BELOW) && level.isLoaded(pos)) {
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
            if (Math.abs(ground - who.getY()) <= LEVEL_GROUND) {
                y = ground;
            }
        }
        return new Vec3(x, y, z);
    }
}
