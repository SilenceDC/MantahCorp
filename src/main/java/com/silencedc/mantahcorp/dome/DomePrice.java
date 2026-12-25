package com.silencedc.mantahcorp.dome;

/** What a dome takes if this world wants buildings to cost something. */
public record DomePrice(int glass, int parts) {
    public static DomePrice of(DomeShape shape) {
        return new DomePrice(shape.radius() * 4 + shape.height() * 2, shape.radius());
    }
}
