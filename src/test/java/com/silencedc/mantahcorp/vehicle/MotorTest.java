package com.silencedc.mantahcorp.vehicle;

import com.silencedc.mantahcorp.vehicle.Motor.Ground;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotorTest {
    @Test
    void everyVehicleReachesItsSpeedStopsAndGoesBack() {
        for (VehicleModel model : VehicleModel.values()) {
            Motor motor = model.motor();
            for (Ground ground : Ground.values()) {
                double top = motor.top(ground);
                double speed = 0;
                int ticks = 0;
                while (speed < top * 0.9 && ticks++ < 400) {
                    speed = motor.next(speed, 1, top);
                }
                assertTrue(ticks < 200, model + " needs " + ticks + " ticks on " + ground);
                assertTrue(speed <= top);
                for (ticks = 0; speed > 0 && ticks < 100; ticks++) {
                    speed = motor.next(speed, -1, top);
                }
                assertEquals(0, speed, model + " does not stop");
                for (int i = 0; i < 200; i++) {
                    speed = motor.next(speed, -1, top);
                }
                assertTrue(speed < 0 && speed >= -top * 0.31, model + " goes back at " + speed);
                for (int i = 0; i < 200; i++) {
                    speed = motor.next(speed, 0, top);
                }
                assertEquals(0, speed, model + " rolls for ever");
            }
        }
    }

    @Test
    void snowIsForSnowMachines() {
        for (VehicleModel model : VehicleModel.values()) {
            Motor motor = model.motor();
            assertEquals(model.isForSnow(), motor.top(Ground.SNOW) > motor.top(Ground.HARD), model.name());
        }
    }

    @Test
    void onlyTracksTurnOnTheSpot() {
        assertEquals(0, VehicleModel.MONARCH.motor().turn(0, false));
        assertTrue(VehicleModel.POLAR_CRAWLER.motor().turn(0, true) > 1);
        assertTrue(VehicleModel.MONARCH.motor().turn(1, false) <= 6);
    }
}
