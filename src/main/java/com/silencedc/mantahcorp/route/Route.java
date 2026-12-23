package com.silencedc.mantahcorp.route;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** The way from one place to another, as a list of places a body has its middle at, one block apart, and rides between them. */
public record Route(List<Step> steps) {
    /** @param ride where the elevator takes it from here, or null to walk on to the next step */
    public record Step(Vec3 place, Ride ride) {}

    /** @param from,to the heights somebody stands at in the car */
    public record Ride(UUID elevator, int from, int to) {}

    public Vec3 end() {
        return steps.getLast().place();
    }

    public long rides() {
        return steps.stream().filter(step -> step.ride() != null).count();
    }
}
