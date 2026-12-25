package com.silencedc.mantahcorp.dinosaur;

import net.minecraft.world.phys.Vec3;

/** How one dinosaur moves: on foot, through water or through the air. */
interface Steering {
    void go(Vec3 destination, double speed);

    void stop();

    default boolean walks() {
        return true;
    }
}
