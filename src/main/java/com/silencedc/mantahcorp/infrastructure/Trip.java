package com.silencedc.mantahcorp.infrastructure;

/**
 * How an elevator moves from one height to another: it speeds up and slows down gently. Server and
 * client both calculate this, so the car moves equally smoothly for everyone.
 */
public record Trip(float from, float to, float speed) {
    /** Ticks to reach full speed, and to stop again. */
    private static final int RAMP = 20;

    /** In ticks. */
    public int duration() {
        return (int) Math.ceil(distance() / topSpeed()) + RAMP;
    }

    private float distance() {
        return Math.abs(to - from);
    }

    /** Short trips never reach full speed. */
    private float topSpeed() {
        return Math.min(speed, distance() / RAMP);
    }

    public double height(double elapsed) {
        double end = duration();
        double t = Math.clamp(elapsed, 0, end);
        if (distance() == 0) {
            return to;
        }
        double top = distance() / (end - RAMP);
        double gone;
        if (t < RAMP) {
            gone = top * t * t / (2 * RAMP);
        } else if (t <= end - RAMP) {
            gone = top * (t - RAMP / 2.0);
        } else {
            double left = end - t;
            gone = distance() - top * left * left / (2 * RAMP);
        }
        return from + Math.signum(to - from) * gone;
    }
}
