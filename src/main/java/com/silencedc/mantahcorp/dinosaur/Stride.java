package com.silencedc.mantahcorp.dinosaur;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Helps a dinosaur that is sent somewhere over what Minecraft's paths do badly: corners, and the last blocks. */
final class Stride {
    private static final int LOOK_INTERVAL = 40;
    private static final int ASIDE_FOR = 25;
    private static final double HARDLY_MOVED = 0.4;
    private static final double ARRIVED = 1.5;
    private static final double STRAIGHT = 5;

    private final Mob dinosaur;
    private Vec3 last = Vec3.ZERO;
    private int lookAt;
    private int asideUntil;

    Stride(Mob dinosaur) {
        this.dinosaur = dinosaur;
    }

    /** Call it every tick. While it is true, the dinosaur steps aside, and nobody else should steer. */
    boolean isBusy(Vec3 destination) {
        double away = destination.subtract(dinosaur.position()).horizontalDistance();
        Path path = dinosaur.getNavigation().getPath();
        if (dinosaur.tickCount >= lookAt) {
            lookAt = dinosaur.tickCount + LOOK_INTERVAL;
            // It has somewhere to walk and does not get on, so its body is caught on a corner. In front of a shut gate it just waits.
            boolean caught = path != null && (!path.isDone() || path.canReach()) && away > ARRIVED && dinosaur.position().distanceTo(last) < HARDLY_MOVED;
            last = dinosaur.position();
            Vec3 aside = caught && dinosaur instanceof PathfinderMob walker ? DefaultRandomPos.getPos(walker, 4, 2) : null;
            if (aside != null) {
                asideUntil = dinosaur.tickCount + ASIDE_FOR;
                dinosaur.getNavigation().moveTo(aside.x, aside.y, aside.z, 1);
            }
        }
        if (dinosaur.tickCount < asideUntil) {
            return true;
        }
        if ((path == null || path.isDone() && path.canReach()) && away > ARRIVED && away < STRAIGHT) {
            // Paths can end some blocks short. The rest is straight ahead.
            dinosaur.getMoveControl().setWantedPosition(destination.x, destination.y, destination.z, 1);
        }
        return false;
    }
}
