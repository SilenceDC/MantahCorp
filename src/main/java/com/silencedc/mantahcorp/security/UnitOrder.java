package com.silencedc.mantahcorp.security;

/** A unit's standing order: what it does whenever no incident needs it. */
public enum UnitOrder {
    /** Guard one spot, and come back to it after every interruption. */
    STAY,
    /** Accompany the person who gave the order. */
    FOLLOW,
    /** Walk the planned route in a loop. */
    PATROL,
    /** Look after the facility by itself: doors, cameras and fences, wherever nobody was for the longest time. */
    ROUNDS,
    /** Walk around in one dome or paddock, and look for dinosaurs that are hurt or do not belong there. */
    INSPECT,
    /** Be part of a wall of drones. Not available for incidents, or the wall would open. */
    BARRIER,
    /** Return to a charging station and wait there. */
    CHARGE,
    /** Sit down and save power. Not available for incidents. */
    STANDBY
}
