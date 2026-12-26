package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every sound of the mod. They are made by tools/make_sounds.py, which also writes sounds.json. */
public final class ModSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MantahCorp.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_HUM = register("barrier_hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_OFF = register("barrier_off");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_ON = register("barrier_on");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRAD_STEP = register("brad_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> BRAD_X_STEP = register("brad_x_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> CARGO = register("cargo");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSOLE_ON = register("console_on");
    public static final DeferredHolder<SoundEvent, SoundEvent> DENIED = register("denied");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOME_WIND = register("dome_wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOOR_CLOSE = register("door_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOOR_OPEN = register("door_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRINK = register("drink");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_ROTORS = register("drone_rotors");
    public static final DeferredHolder<SoundEvent, SoundEvent> EAT = register("eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEVATOR_ARRIVE = register("elevator_arrive");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEVATOR_RUN = register("elevator_run");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_CHARGE = register("emp_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_FIRE = register("emp_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_HIT = register("emp_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> GAS = register("gas");
    public static final DeferredHolder<SoundEvent, SoundEvent> GATE_CLOSE = register("gate_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> GATE_OPEN = register("gate_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> GENERATOR = register("generator");
    public static final DeferredHolder<SoundEvent, SoundEvent> IMPLANT = register("implant");
    public static final DeferredHolder<SoundEvent, SoundEvent> INJECT = register("inject");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLANE_ENGINE = register("plane_engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> PLANE_HATCH = register("plane_hatch");
    public static final DeferredHolder<SoundEvent, SoundEvent> POWER_DOWN = register("power_down");
    public static final DeferredHolder<SoundEvent, SoundEvent> POWER_UP = register("power_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_ALERT = register("robot_alert");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_CHARGING = register("robot_charging");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_DESTROYED = register("robot_destroyed");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_DOCK = register("robot_dock");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_HURT = register("robot_hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_POWER_DOWN = register("robot_power_down");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_POWER_UP = register("robot_power_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROBOT_SERVO = register("robot_servo");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCAN_DONE = register("scan_done");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCAN_TICK = register("scan_tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> SIREN = register("siren");
    public static final DeferredHolder<SoundEvent, SoundEvent> TOOL_DONE = register("tool_done");
    public static final DeferredHolder<SoundEvent, SoundEvent> TOOL_MARK = register("tool_mark");
    public static final DeferredHolder<SoundEvent, SoundEvent> TREATMENT = register("treatment");
    public static final DeferredHolder<SoundEvent, SoundEvent> POST_CALL = register("post_call");
    public static final DeferredHolder<SoundEvent, SoundEvent> POST_PLAY = register("post_play");
    public static final DeferredHolder<SoundEvent, SoundEvent> GATE_BANG = register("gate_bang");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRUCK_MOTOR = register("truck_motor");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_ENGINE = register("vehicle_engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_ELECTRIC = register("vehicle_electric");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_SLED = register("vehicle_sled");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_TRACKS = register("vehicle_tracks");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_HORN = register("vehicle_horn");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_DOOR = register("vehicle_door");
    public static final DeferredHolder<SoundEvent, SoundEvent> VEHICLE_BUMP = register("vehicle_bump");
    public static final DeferredHolder<SoundEvent, SoundEvent> WINCH_CHAIN = register("winch_chain");
    public static final DeferredHolder<SoundEvent, SoundEvent> WINCH_START = register("winch_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> WINCH_STOP = register("winch_stop");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(MantahCorp.id(name)));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private ModSounds() {}
}
