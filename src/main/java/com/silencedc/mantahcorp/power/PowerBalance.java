package com.silencedc.mantahcorp.power;

/**
 * One second in the life of a power grid, as plain arithmetic. Energy is counted in units times seconds.
 *
 * @param produced units the generators deliver this second
 * @param stored   what the batteries hold afterwards
 */
public record PowerBalance(int produced, double stored, boolean on) {
    /** What one running generator delivers. */
    public static final int GENERATOR = 100;
    /** What one battery bank holds: two minutes of one generator. */
    public static final int BATTERY = 12000;
    /** Batteries alone switch a dark grid on again only once they last this many seconds, or it would flicker. */
    private static final int RESTART = 20;

    /** @param most what the generators could deliver, if they have fuel */
    public static PowerBalance next(double stored, double capacity, int most, int demand, boolean on) {
        double kept = Math.min(stored, capacity);
        boolean works = on ? most + kept >= demand : most >= demand || kept >= demand * (double) RESTART;
        works &= most > 0 || kept > 0;
        int used = works ? demand : 0;
        int produced = (int) Math.min(most, Math.ceil(used + capacity - kept));
        return new PowerBalance(produced, Math.clamp(kept + produced - used, 0, capacity), works);
    }

    /** How many generators have to run for this. */
    public int running() {
        return (produced + GENERATOR - 1) / GENERATOR;
    }
}
