package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.supply.Ration;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.Set;

/**
 * The only door between MantahCorp and Jurassic Reborn. Everything else works with this interface,
 * so a Jurassic Reborn update can only ever break its one implementation.
 */
public interface DinosaurGateway {
    /** True for a living dinosaur or its carcass; false for fossils and skeleton displays. */
    boolean isDinosaur(Entity entity);

    /** Callers must have checked {@link #isDinosaur}. */
    DinosaurReading read(Entity entity);

    /**
     * Makes the dinosaur walk toward a place. Must be repeated to keep it going; about a second and a
     * half after the last call it does as it likes again. False if it cannot be driven, because it is
     * asleep, dead, a swimmer or a flier.
     */
    boolean drive(Entity entity, Vec3 destination);

    /** Whom the dinosaur is attacking or hunting. */
    Optional<LivingEntity> prey(Entity entity);

    /** True while a robot drives it. */
    boolean isDriven(Entity entity);

    /**
     * Takes over the dinosaur's body. Must be repeated to keep control; when it stops, the dinosaur
     * stands calm for a few seconds and then does as it likes. False for a carcass.
     */
    boolean control(Entity entity, ControlCommand command);

    /** Everything a scan shows. */
    Vitals vitals(Entity entity);

    /** Ends poison and other harmful effects. */
    void cure(Entity entity);

    /** What it can eat. Never empty: something that eats nothing we know gets meat. */
    Set<Ration> diet(Entity entity);

    /** A meal. Afterwards it is at least this well fed, in percent. */
    void feed(Entity entity, int percent);

    /** Afterwards it has drunk at least this much, in percent. */
    void water(Entity entity, int percent);

    /** Food and water through a tube. */
    void nourish(Entity entity);

    /** How many others of its kind it wants to have around. */
    int company(Entity entity);

    /** Lets it call, with its own voice. */
    void call(Entity entity);

    /** Wakes the dinosaur. Drugged sleep is ended only when forced. */
    void wake(Entity entity, boolean force);

    /** Puts the dinosaur to sleep for at least this many ticks. */
    void tranquilize(Entity entity, int ticks);
}
