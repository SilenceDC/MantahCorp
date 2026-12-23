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

    /** What a solar panel delivers at noon under a clear sky. */
    public static final int PANEL = 10;

    /**
     * Sunlight is used first. Where there is some, generators fill the batteries only halfway, so that there is room for it.
     *
     * @param sun  what the solar panels deliver, which costs nothing
     * @param most what the generators could deliver, if they have fuel
     */
    public static PowerBalance next(double stored, double capacity, int sun, boolean panels, int most, int demand, boolean on) {
        double kept = Math.min(stored, capacity);
        boolean works = on ? sun + most + kept >= demand : sun + most >= demand || kept >= demand * (double) RESTART;
        works &= sun > 0 || most > 0 || kept > 0;
        int used = works ? demand : 0;
        int produced = (int) Math.clamp(Math.ceil(used - sun + Math.max(0, (panels ? capacity / 2 : capacity) - kept)), 0, most);
        return new PowerBalance(produced, Math.clamp(kept + sun + produced - used, 0, capacity), works);
    }

    /** How many generators have to run for this. */
    public int running() {
        return (produced + GENERATOR - 1) / GENERATOR;
    }
}
