package com.silencedc.mantahcorp.core;

import net.minecraft.world.phys.Vec3;

/** Minecraft plans ways for the corner of a body, not for its middle. For something as wide as a truck that matters. */
public final class WideBody {
    /**
     * What to plan for, so that something wide ends up at the target. Ways end half a body early. On the way to the
     * south and east that makes up for the corner, and only to the north and west it adds up.
     */
    public static Vec3 aim(Vec3 from, Vec3 target, double width) {
        double corner = (int) (width + 1) * 0.5 - 0.5;
        return corner <= 0 ? target : new Vec3(target.x - (target.x < from.x + 1 ? corner : 0), target.y, target.z - (target.z < from.z + 1 ? corner : 0));
    }

    private WideBody() {}
}
