package com.silencedc.mantahcorp.dinosaur;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** What a controlled dinosaur does right now. */
public record ControlCommand(Kind kind, Vec3 destination, double within, boolean hurry, @Nullable LivingEntity target) {
    public enum Kind { HOLD, GO, ATTACK }

    public static final ControlCommand HOLD = new ControlCommand(Kind.HOLD, Vec3.ZERO, 0, false, null);

    public static ControlCommand go(Vec3 destination, double within, boolean hurry) {
        return new ControlCommand(Kind.GO, destination, within, hurry, null);
    }

    public static ControlCommand attack(LivingEntity target) {
        return new ControlCommand(Kind.ATTACK, target.position(), 0, true, target);
    }
}
