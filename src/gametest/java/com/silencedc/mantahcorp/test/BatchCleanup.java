package com.silencedc.mantahcorp.test;

import net.minecraft.gametest.framework.GameTestHelper;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

/** A failed test must not leave an escape behind, or the robots of every later test go after it. */
@GameTestHolder(MantahCorpTests.MOD_ID)
public final class BatchCleanup {
    @AfterBatch(batch = "control_escape")
    public static void controlEscape(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "control_emergency")
    public static void controlEmergency(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "drone_gas")
    public static void droneGas(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "drone_raptor")
    public static void droneRaptor(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "drone_three")
    public static void droneThree(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "drone_triceratops")
    public static void droneTriceratops(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "escort")
    public static void escort(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "tracking")
    public static void tracking(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "guards")
    public static void guards(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "players")
    public static void players(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "control")
    public static void control(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "doors")
    public static void doors(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "elevators")
    public static void elevators(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "elevator_brad")
    public static void elevatorBrad(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "elevator_brad_x")
    public static void elevatorBradX(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "lockdown")
    public static void lockdown(ServerLevel level) {
        FacilityEvents.facility().setLockdown(false, "Test");
        reset(level);
    }

    @AfterBatch(batch = "truck_crew")
    public static void truckCrew(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "truck_hand")
    public static void truckHand(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "truck_fetch")
    public static void truckFetch(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "everyone")
    public static void everyone(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "underground")
    public static void underground(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "jumped_down")
    public static void afterJumpedDown(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "open_edge")
    public static void afterOpenEdge(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "large_elevator")
    public static void afterLargeElevator(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_build")
    public static void afterDomeBuild(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_truck")
    public static void afterDomeTruck(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_door")
    public static void afterDomeDoor(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_nature")
    public static void afterDomeNature(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_dig")
    public static void afterDomeDig(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_climate")
    public static void afterDomeClimate(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_speed")
    public static void afterDomeSpeed(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "zones")
    public static void zones(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "tracking_implant")
    public static void afterTrackingImplant(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "tracking_trail")
    public static void afterTrackingTrail(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "tracking_signal")
    public static void afterTrackingSignal(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "area_tools")
    public static void afterAreaTools(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "area_seal")
    public static void afterAreaSeal(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "area_dome")
    public static void afterAreaDome(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "transfer")
    public static void afterTransfer(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "map")
    public static void afterMap(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_way_people")
    public static void afterDomeWayPeople(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_way_large")
    public static void afterDomeWayLarge(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_way_home")
    public static void afterDomeWayHome(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_way_chip")
    public static void afterDomeWayChip(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "dome_way_truck")
    public static void afterDomeWayTruck(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "errand_bring")
    public static void afterErrandBring(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "errand_emp")
    public static void afterErrandEmp(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "errand_gas")
    public static void afterErrandGas(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "errand_truck")
    public static void afterErrandTruck(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_bay")
    public static void afterMedicalBay(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_chip")
    public static void afterMedicalChip(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_elevator")
    public static void afterMedicalElevator(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_first_aid")
    public static void afterMedicalFirstAid(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_injector")
    public static void afterMedicalInjector(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_manual")
    public static void afterMedicalManual(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_quarantine")
    public static void afterMedicalQuarantine(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_raptor")
    public static void afterMedicalRaptor(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_saving")
    public static void afterMedicalSaving(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_scanner")
    public static void afterMedicalScanner(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_trike")
    public static void afterMedicalTrike(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "medical_two")
    public static void afterMedicalTwo(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_screens")
    public static void afterCenterScreens(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_console")
    public static void afterCenterConsole(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_camera")
    public static void afterCenterCamera(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_feed")
    public static void afterCenterFeed(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_move")
    public static void afterCenterMove(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_dispatch")
    public static void afterCenterDispatch(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_truck")
    public static void afterCenterTruck(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_truck_x")
    public static void afterCenterTruckX(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_wall")
    public static void afterCenterWall(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "center_archive")
    public static void afterCenterArchive(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "barrier_escape")
    public static void afterBarrierEscape(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "barrier_lockdown")
    public static void afterBarrierLockdown(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "storage")
    public static void afterStorage(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "storage_full")
    public static void afterStorageFull(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "storage_help")
    public static void afterStorageHelp(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "rounds")
    public static void afterRounds(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "flying_transport")
    public static void afterFlyingTransport(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "wall_open")
    public static void afterWallOpen(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "wall_closed")
    public static void afterWallClosed(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "final_species")
    public static void afterFinalSpecies(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "final_breach")
    public static void afterFinalBreach(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "final_load")
    public static void afterFinalLoad(ServerLevel level) {
        reset(level);
    }

    @AfterBatch(batch = "final_hunter")
    public static void afterFinalHunter(ServerLevel level) {
        reset(level);
    }

    /** Also at the start of tests that are repeated, because their batch ends only after the last try. */
    static void reset(ServerLevel level) {
        java.util.List.copyOf(com.silencedc.mantahcorp.facility.FacilityEvents.facility().buoys().walls()).forEach(wall -> com.silencedc.mantahcorp.facility.FacilityEvents.facility().buoys().removed(level, wall.a()));
        Facility facility = FacilityEvents.facility();
        List.copyOf(facility.data().dinosaurs()).forEach(dinosaur -> facility.unregister(dinosaur.id()));
        List.copyOf(facility.data().domes()).forEach(dome -> facility.domes().forget(dome.id()));
        List.copyOf(facility.data().areas()).forEach(area -> facility.removeArea(area.id()));
        List.copyOf(facility.data().bays()).forEach(bay -> facility.bays().disconnect(bay.id()));
        facility.elevators().all().stream().map(ElevatorRecord::id).toList().forEach(facility.elevators()::disconnect);
        facility.doors().all().stream().map(DoorRecord::id).toList().forEach(facility.doors()::disconnect);
        facility.setAutomaticResponse(true, "Test");
        for (Setting setting : new Setting[]{Setting.FEEDING, Setting.POWER}) {
            if (!facility.data().settings().value(setting).equals(FacilitySettings.DEFAULT.value(setting))) {
                facility.change(setting, true, "Test");
            }
        }
        List<Entity> robots = new ArrayList<>();
        level.getAllEntities().forEach(entity -> {
            if (entity instanceof SecurityRobot || entity instanceof VehicleEntity) {
                robots.add(entity);
            }
        });
        robots.forEach(Entity::discard);
        List.copyOf(facility.data().vehicles()).forEach(vehicle -> facility.chauffeur().forget(vehicle.id()));
    }

    private BatchCleanup() {}

    /**
     * The test server ticks as fast as it can and never finds time to load land, as every normal server does between two ticks.
     * Tests that go beyond their own land need this.
     */
    static void letLandLoad(GameTestHelper helper) {
        helper.onEachTick(() -> {
            LockSupport.parkNanos(1_000_000);
            for (int i = 0; i < 1000 && helper.getLevel().getChunkSource().pollTask(); i++) {
                // Every call does a part of the work.
            }
        });
    }
}
