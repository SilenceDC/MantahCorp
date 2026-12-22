package com.silencedc.mantahcorp.dinosaur;

import net.minecraft.world.entity.Entity;

/**
 * The only door between MantahCorp and Jurassic Reborn. Everything else works with this interface,
 * so a Jurassic Reborn update can only ever break its one implementation.
 */
public interface DinosaurGateway {
    /** True for a living dinosaur or its carcass; false for fossils and skeleton displays. */
    boolean isDinosaur(Entity entity);

    /** Callers must have checked {@link #isDinosaur}. */
    DinosaurReading read(Entity entity);

    /** Puts the dinosaur to sleep for at least this many ticks. */
    void tranquilize(Entity entity, int ticks);
}
