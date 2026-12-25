package com.silencedc.mantahcorp.vehicle;

import net.minecraft.util.Mth;

/**
 * How a vehicle speeds up, brakes and turns.
 *
 * @param top    blocks per tick
 * @param push   how much faster it gets in one tick
 * @param radius of its tightest turn, in blocks
 */
public record Motor(double top, double push, double radius, double hard, double earth, double snow) {
    public enum Ground { HARD, EARTH, SNOW }

    private static final double BRAKE = 0.06;
    private static final double ROLL = 0.008;
    private static final double REVERSE = 0.3;
    private static final double MOST_TURN = 6;
    private static final double PIVOT = 3;

    public double top(Ground ground) {
        return top * switch (ground) {
            case HARD -> hard;
            case EARTH -> earth;
            case SNOW -> snow;
        };
    }

    /** @param throttle more than 0 ahead, less than 0 to brake and then to go back, 0 to roll out */
    public double next(double speed, double throttle, double top) {
        if (throttle > 0) {
            if (speed > top) {
                return Math.max(top, speed - BRAKE / 2);
            }
            // The faster it is, the less is left to gain.
            return speed < 0 ? Math.min(0, speed + BRAKE) : Math.min(top, speed + push * (1.15 - speed / Math.max(top, 0.01)));
        }
        if (throttle < 0) {
            return speed > 0 ? Math.max(0, speed - BRAKE) : Math.max(-REVERSE * top, speed - push);
        }
        return speed > 0 ? Math.max(0, speed - ROLL) : Math.min(0, speed + ROLL);
    }

    /** To a wanted speed, for driving by itself. */
    public double approach(double speed, double wanted) {
        return speed < wanted ? Math.min(wanted, speed + push) : Math.max(wanted, speed - BRAKE);
    }

    /** Degrees in one tick, with the wheel all the way over. Tracks can also turn on the spot. */
    public double turn(double speed, boolean pivots) {
        double turn = Math.min(MOST_TURN, Math.abs(speed) / radius * Mth.RAD_TO_DEG);
        return pivots ? Math.max(PIVOT, turn) : turn;
    }
}
