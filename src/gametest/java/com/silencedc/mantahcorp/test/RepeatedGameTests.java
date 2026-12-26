package com.silencedc.mantahcorp.test;

import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * Animals do something else every time, so the tests that let them walk freely run several times.
 * Each run is a test of its own in a batch of its own, and counts in the total. The attempts of
 * {@code @GameTest} are not used, because nothing in the log shows whether they were made.
 */
@GameTestHolder(MantahCorpTests.MOD_ID)
public final class RepeatedGameTests {
    private RepeatedGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> repeated() {
        List<TestFunction> tests = new ArrayList<>();
        repeat(tests, "fetch", "hall", 3000, 5, NetworkGameTests::sleepingDinosaurIsFetchedThroughAGate);
        repeat(tests, "everyone", "hall", 4000, 8, NetworkGameTests::everyoneWorksTogetherOnOneEscape);
        repeat(tests, "errand", "hall", 4000, 5, NetworkGameTests::dronesBringADinosaurWhereItIsWanted);
        repeat(tests, "gas", "hall", 1500, 40, NetworkGameTests::oneDronePutsADinosaurToSleepByOrder);
        repeat(tests, "center_truck_x", "hall", 5000, 10, CenterGameTests::truckIsLoadedWithTheHelpOfABradX);
        repeat(tests, "medical_raptor", "hall", 12000, 15, MedicalGameTests::hurtRaptorIsTreatedInTheBayAndBroughtHome);
        repeat(tests, "medical_ride", "hall", 12000, 50, MedicalGameTests::patientRidesTheElevatorToTheBay);
        repeat(tests, "dome_home", "field", 8000, 20, DomeTravelGameTests::escapedDinosaurIsDrivenBackIntoTheDome);
        repeat(tests, "center_truck", "hall", 5000, 10, CenterGameTests::requestedTruckCarriesAnEscapedDinosaurHome);
        repeat(tests, "behavior_test", "hall", 2400, 12, BehaviorGameTests::experimentShowsTheCharacter);
        repeat(tests, "behavior_recall", "hall", 8000, 12, BehaviorGameTests::trainedDinosaurComesHomeWhenCalled);
        repeat(tests, "behavior_outbreak", "hall", 4000, 12, BehaviorGameTests::furiousDinosaurBreaksThroughAGate);
        repeat(tests, "sea_buoys", "hall", 4000, 5, SeaGameTests::buoysHoldASwimmerUntilTheGateOpens);
        repeat(tests, "sea_herd", "hall", 5000, 8, SeaGameTests::waterDronesBringASwimmerHome);
        repeat(tests, "sea_patrol", "hall", 6000, 3, SeaGameTests::waterDroneChargesAndPatrols);
        repeat(tests, "collar_raptor", "field", 6000, 8, AviaryGameTests::collarShocksOnceAndBringsItBack);
        repeat(tests, "collar_flier", "field", 4000, 8, AviaryGameTests::collarBringsAFlierBack);
        repeat(tests, "convoy_row", "field", 8000, 8, ConvoyGameTests::convoyDrivesAndParksInARow);
        repeat(tests, "convoy_narrow", "field", 8000, 8, ConvoyGameTests::escortGoesThroughANarrowPassage);
        repeat(tests, "convoy_together", "field", 10000, 6, ConvoyGameTests::convoyStaysTogetherAtAnElevator);
        repeat(tests, "convoy_elevator", "hall", 9000, 8, ConvoyGameTests::convoyTakesTheElevator);
        repeat(tests, "car_elevator", "hall", 4000, 15, VehicleGameTests::carTakesTheElevator);
        repeat(tests, "car_steps", "hall", 2400, 15, VehicleGameTests::carsClimbHills);
        repeat(tests, "swims", "hall", 3000, 60, WaterGameTests::bradSwimsAndGetsOut);
        repeat(tests, "walks_in", "field", 8000, 20, UndergroundGameTests::healthyDinosaurWalksInWithTheDrones);
        repeat(tests, "underground", "hall", 6000, 8, NetworkGameTests::escapedDinosaurIsTakenUnderground);
        repeat(tests, "jumped_down", "hall", 6000, 5, NetworkGameTests::dinosaurThatJumpedDownIsBroughtHome);
        repeat(tests, "open_edge", "hall", 6000, 15, NetworkGameTests::dinosaurAtAnOpenEdgeIsBroughtHome);
        repeat(tests, "attack", "empty", 900, 15, ControlGameTests::attacksOnlyWhatItIsToldTo);
        repeat(tests, "large_elevator", "empty", 900, 15, InfrastructureGameTests::industrialElevatorLiftsATriceratops);
        repeat(tests, "control_home", "empty", 900, 25, ControlGameTests::controlledDinosaurRaisesNoAlarm);
        repeat(tests, "bedtime", "empty", 500, 10, ControlGameTests::bedtimeDoesNotStopACommandedDinosaur);
        repeat(tests, "bedtime_driven", "empty", 600, 10, ControlGameTests::bedtimeDoesNotStopADrivenDinosaur);
        repeat(tests, "remote", "empty", 900, 25, ControlGameTests::remoteCommandsAGroup);
        repeat(tests, "barrier", "empty", 1500, 10, QualityGameTests::barrierHoldsAnEscapedDinosaurBack);
        repeat(tests, "flying", "hall", 4000, 5, QualityGameTests::sleepingPteranodonIsFetchedByTruck);
        repeat(tests, "wall_open", "hall", 2400, 10, QualityGameTests::wallOfDronesStopsOnlyDinosaurs);
        repeat(tests, "wall_closed", "hall", 2400, 15, QualityGameTests::closedWallKeepsARaptorInside);
        repeat(tests, "breach", "field", 12000, 12, FinalGameTests::fourEscapesAtOnce);
        repeat(tests, "hunter", "hall", 1500, 10, FinalGameTests::dronesStopAHunterTheyCanReach);
        return tests;
    }

    private static void repeat(List<TestFunction> tests, String name, String template, int maxTicks, int times, Consumer<GameTestHelper> test) {
        for (int i = 1; i <= times; i++) {
            String run = "repeated_" + name + "_" + i;
            tests.add(new TestFunction(run, run, MantahCorpTests.MOD_ID + ":" + template, Rotation.NONE, maxTicks, 0, true, false, 1, 1, true, helper -> {
                BatchCleanup.reset(helper.getLevel());
                test.accept(helper);
            }));
        }
    }
}
