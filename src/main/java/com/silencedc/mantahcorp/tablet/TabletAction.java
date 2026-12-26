package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.security.UnitOrder;
import org.jetbrains.annotations.Nullable;

public enum TabletAction {
    AUTHORIZE_RESPONSE(AccessLevel.SECURITY),
    STAND_DOWN(AccessLevel.SECURITY),
    TOGGLE_AUTOMATIC_RESPONSE(AccessLevel.ADMIN),
    ORDER_FOLLOW(UnitOrder.FOLLOW),
    ORDER_STAY(UnitOrder.STAY),
    ORDER_PATROL(UnitOrder.PATROL),
    ORDER_ROUNDS(UnitOrder.ROUNDS),
    ORDER_CHARGE(UnitOrder.CHARGE),
    ORDER_STANDBY(UnitOrder.STANDBY),
    CONTROL_FOLLOW(AccessLevel.SECURITY),
    CONTROL_STAY(AccessLevel.SECURITY),
    CONTROL_HOME(AccessLevel.SECURITY),
    CONTROL_SLEEP(AccessLevel.SECURITY),
    CONTROL_RELEASE(AccessLevel.SECURITY),
    CONTROL_POWER(AccessLevel.SECURITY),
    /** Open to all staff, because anyone may have to stop an accident. */
    CONTROL_EMERGENCY(AccessLevel.STAFF),
    DOOR_OPEN(AccessLevel.SECURITY),
    DOOR_LOCK(AccessLevel.SECURITY),
    DOOR_ACCESS(AccessLevel.ADMIN),
    /** Starts it for any staff. Ending it is checked separately. */
    LOCKDOWN(AccessLevel.STAFF),
    AREA_RESPONSE(AccessLevel.ADMIN),
    /** Lockdown of one area. Starts it for any staff. Ending it is checked separately. */
    AREA_SEAL(AccessLevel.STAFF),
    /** Paddock, recovery or quarantine. */
    AREA_PURPOSE(AccessLevel.ADMIN),
    AREA_REMOVE(AccessLevel.ADMIN),
    /** One more B.R.A.D. that walks around in it, or one less. */
    AREA_PATROL_MORE(AccessLevel.STAFF),
    AREA_PATROL_LESS(AccessLevel.STAFF),
    /** Opens another screen on the client, like the ones below that say so. */
    AREA_DETAILS(AccessLevel.STAFF),
    DINOSAUR_PROFILE(AccessLevel.STAFF),
    DINOSAUR_MAP(AccessLevel.STAFF),
    /** The next click on the map says where. */
    DINOSAUR_BRING(AccessLevel.SECURITY),
    DINOSAUR_BRING_ME(AccessLevel.SECURITY),
    DINOSAUR_SEDATE(AccessLevel.SECURITY),
    /** Takes a dead dinosaur off the list, or all of them. */
    DINOSAUR_REMOVE(AccessLevel.SECURITY),
    DINOSAUR_REMOVE_ALL(AccessLevel.SECURITY),
    /** Sends help, and approves cases that wait for it. */
    MEDICAL_DISPATCH(AccessLevel.SECURITY),
    /** The next free treatment bay. */
    MEDICAL_BAY(AccessLevel.SECURITY),
    MEDICAL_QUARANTINE(AccessLevel.SECURITY),
    /** Home, also from quarantine. */
    MEDICAL_RETURN(AccessLevel.SECURITY),
    MEDICAL_DISMISS(AccessLevel.SECURITY),
    TOGGLE_AUTOMATIC_MEDICINE(AccessLevel.ADMIN),
    /** Takes finished incidents off the list of new ones. */
    CLEAR_REPORTS(AccessLevel.SECURITY),
    /** The next higher level of access for a person, and after the highest none. */
    PERSON_ACCESS(AccessLevel.ADMIN),
    PERSON_REVOKE(AccessLevel.ADMIN),
    DOME_TROPICAL(AccessLevel.STAFF),
    DOME_RAINFOREST(AccessLevel.STAFF),
    DOME_DESERT(AccessLevel.STAFF),
    DOME_ARCTIC(AccessLevel.STAFF),
    DOME_SWAMP(AccessLevel.STAFF),
    DOME_REDWOOD(AccessLevel.STAFF),
    /** The next kind of weather. */
    DOME_WEATHER(AccessLevel.STAFF),
    DOME_SKY(AccessLevel.STAFF),
    DOME_HOLOGRAMS(AccessLevel.STAFF),
    /** Opens another screen on the client, which sends its own messages. */
    DOME_PANEL(AccessLevel.STAFF),
    BARRIER_OFF(AccessLevel.SECURITY),
    BARRIER_ALL_OFF(AccessLevel.SECURITY),
    /** Opens or closes the gate between two buoys. */
    SEA_GATE(AccessLevel.STAFF),
    /** The next click on the map says where. */
    VEHICLE_DRIVE(AccessLevel.STAFF),
    VEHICLE_COME(AccessLevel.STAFF),
    VEHICLE_STOP(AccessLevel.STAFF),
    /** Opens another screen on the client. */
    VEHICLE_CONVOY(AccessLevel.STAFF),
    /** The first car is driven by a person. */
    CONVOY_FOLLOW(AccessLevel.STAFF),
    CONVOY_STOP(AccessLevel.STAFF),
    BEHAVIOR_TEST(AccessLevel.STAFF),
    BEHAVIOR_PLAY(AccessLevel.STAFF),
    BEHAVIOR_TEACH(AccessLevel.STAFF),
    /** Has a trained dinosaur come home. */
    BEHAVIOR_CALL(AccessLevel.STAFF),
    /** Gives its dome the climate it likes. */
    BEHAVIOR_SUIT(AccessLevel.STAFF),
    /** The settings of its shock collar. */
    BEHAVIOR_COLLAR(AccessLevel.STAFF),
    /** Calls the supply plane. */
    SUPPLY_CALL(AccessLevel.STAFF),
    /** Robots fill the selected depots from others. */
    SUPPLY_BRING(AccessLevel.STAFF),
    /** Which B.R.A.D. looks after the selected feeding station. */
    FEEDER_PREVIOUS(AccessLevel.STAFF),
    FEEDER_NEXT(AccessLevel.STAFF),
    RESEARCH_START(AccessLevel.SECURITY),
    /** Built in at a workbench. The robot goes there by itself. */
    UPGRADE_BATTERY(AccessLevel.SECURITY),
    UPGRADE_ARMOR(AccessLevel.SECURITY),
    UPGRADE_SERVOS(AccessLevel.SECURITY),
    UPGRADE_SENSORS(AccessLevel.SECURITY),
    UNIT_SERVICE(AccessLevel.STAFF),
    UPGRADE_CANCEL(AccessLevel.STAFF),
    /** Whoever may change settings is checked separately, see Facility.maySet. The tablet shows them as an administrator. */
    SETTING_PREVIOUS(AccessLevel.ADMIN),
    SETTING_NEXT(AccessLevel.ADMIN),
    /** Switches a grid off for a minute, or on again. */
    POWER_TEST(AccessLevel.ADMIN);

    private final AccessLevel required;
    @Nullable
    private final UnitOrder order;

    TabletAction(AccessLevel required) {
        this.required = required;
        this.order = null;
    }

    TabletAction(UnitOrder order) {
        this.required = AccessLevel.STAFF;
        this.order = order;
    }

    /** The order this button gives to a unit, or null for other buttons. */
    @Nullable
    public UnitOrder order() {
        return order;
    }

    public AccessLevel required() {
        return required;
    }

    /** Whether it works without anything being selected. */
    public boolean isGeneral() {
        return this == CLEAR_REPORTS || this == DINOSAUR_REMOVE_ALL || this == VEHICLE_CONVOY || this == SUPPLY_CALL || this == BARRIER_ALL_OFF;
    }

    /** Whether it only changes what the client shows. */
    public boolean isScreen() {
        return this == DOME_PANEL || this == AREA_DETAILS || this == DINOSAUR_PROFILE || this == DINOSAUR_MAP || this == DINOSAUR_BRING || this == VEHICLE_DRIVE;
    }
}
