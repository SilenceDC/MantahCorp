package com.silencedc.mantahcorp.containment;

/**
 * Turns a stream of inside/outside samples for one dinosaur into escape and return events. A change
 * must hold for several samples, so brushing against the boundary raises no alarm.
 */
public final class ContainmentMonitor {
    public static final int SAMPLES_TO_CONFIRM = 3;

    public enum Change { NONE, ESCAPED, RETURNED }

    private boolean escaped;
    private int disagreeing;

    public ContainmentMonitor(boolean escaped) {
        this.escaped = escaped;
    }

    public Change sample(boolean inside) {
        if (inside != escaped) {
            disagreeing = 0;
            return Change.NONE;
        }
        if (++disagreeing < SAMPLES_TO_CONFIRM) {
            return Change.NONE;
        }
        disagreeing = 0;
        escaped = !inside;
        return escaped ? Change.ESCAPED : Change.RETURNED;
    }
}
