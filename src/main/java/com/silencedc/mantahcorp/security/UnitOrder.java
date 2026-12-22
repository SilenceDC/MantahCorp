package com.silencedc.mantahcorp.security;

/** A unit's standing order: what it does whenever no incident needs it. */
public enum UnitOrder {
    /** Guard one spot, and come back to it after every interruption. */
    STAY,
    /** Accompany the person who gave the order. */
    FOLLOW,
    /** Walk the planned route in a loop. */
    PATROL,
    /** Return to a charging station and wait there. */
    CHARGE,
    /** Sit down and save power. Not available for incidents. */
    STANDBY
}
