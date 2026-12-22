package com.silencedc.mantahcorp.robot;

import net.minecraft.world.phys.Vec3;

/** Gets a robot to a place, on foot or through the air. Each goal has its own. */
interface Travel {
    enum Status { MOVING, ARRIVED, BLOCKED }

    /** Call when a goal starts, or picks a different destination. */
    void reset();

    void stop();

    /** Call every tick while travelling. */
    Status tick(Vec3 target, double within, boolean run);
}
