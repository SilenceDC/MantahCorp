package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.AreaResponse;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Areas;
import com.silencedc.mantahcorp.facility.Errands;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Whole operations in a large hall, with every kind of unit and real dinosaurs. One hall for each batch. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NetworkGameTests {
    @GameTest(template = "hall", batch = "truck_crew", timeoutTicks = 900, skyAccess = true)
    public static void bradIsAssignedAndDrives(GameTestHelper helper) {
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(10, 2, 10));
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(18, 2, 10));
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 14, 14);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(truck.isOperational(), "needs a driver");
                    brad.order(UnitOrder.FOLLOW, staff.getUUID());
                    PlayerGameTests.use(staff, truck, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> helper.assertTrue(truck.driver().isPresent(), "the B.R.A.D. is %.1f blocks away".formatted(brad.distanceTo(truck))))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(truck.isOperational() && !brad.isOperational(), "truck %s, brad %s".formatted(truck.activity(), brad.activity()));
                    truck.patrol(List.of(helper.absolutePos(new BlockPos(30, 2, 30)), helper.absolutePos(new BlockPos(10, 2, 10))));
                })
                .thenWaitUntil(() -> helper.assertTrue(near(helper, truck, new BlockPos(30, 2, 30), 3), "the truck does not arrive"))
                .thenExecute(() -> {
                    helper.assertTrue(brad.getVehicle() == truck, "the driver fell off");
                    brad.order(UnitOrder.STAY, null);
                    helper.assertTrue(brad.getVehicle() == null && truck.driver().isEmpty(), "still the driver after a new order");
                    PlayerGameTests.leave(helper, staff);
                })
                .thenSucceed();
    }

    @GameTest(template = "hall", batch = "truck_hand", timeoutTicks = 600, skyAccess = true)
    public static void personLoadsAndUnloadsAndThePatientHeals(GameTestHelper helper) {
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(20, 2, 20));
        Mob trike = dinosaur(helper, "triceratops", new BlockPos(25, 2, 20));
        trike.setNoAi(true);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        staff.setShiftKeyDown(true);
        float[] hurt = new float[1];
        double[] step = new double[1];
        Vec3[] last = {trike.position()};
        helper.onEachTick(() -> {
            step[0] = Math.max(step[0], trike.position().distanceTo(last[0]));
            last[0] = trike.position();
        });
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    PlayerGameTests.use(staff, truck, ItemStack.EMPTY);
                    helper.assertTrue(!truck.isWinching(), "loaded a dinosaur that is awake");
                    FacilityEvents.GATEWAY.tranquilize(trike, 200);
                    trike.setHealth(trike.getHealth() - 8);
                    hurt[0] = trike.getHealth();
                    PlayerGameTests.use(staff, truck, ItemStack.EMPTY);
                    helper.assertTrue(truck.isWinching(), "the winch does not start");
                })
                .thenWaitUntil(() -> helper.assertTrue(truck.cargo().filter(cargo -> cargo == trike).isPresent(), "not on the truck"))
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(FacilityEvents.GATEWAY.read(trike).asleep(), "it woke up on the truck");
                    helper.assertTrue(trike.getHealth() >= hurt[0] + 5, "not treated: %s to %s".formatted(hurt[0], trike.getHealth()));
                    PlayerGameTests.use(staff, truck, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> helper.assertTrue(truck.cargo().isEmpty() && !truck.isWinching(), "not unloaded"))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(Math.abs(trike.getY() - helper.absolutePos(new BlockPos(0, 2, 0)).getY()) < 0.1, "not on the ground: " + trike.getY());
                    helper.assertTrue(step[0] < 0.7, "it jumped %.2f blocks in one tick".formatted(step[0]));
                    PlayerGameTests.leave(helper, staff);
                    trike.discard();
                })
                .thenSucceed();
    }

    /** Found asleep: the truck fetches it, a B.R.A.D. goes along, and nobody raises the alarm. */
    @GameTest(template = "hall", batch = "truck_fetch", timeoutTicks = 3000, skyAccess = true)
    public static void sleepingDinosaurIsFetchedThroughAGate(GameTestHelper helper) {
        paddock(helper);
        TransporterEntity truck = mannedTruck(helper, new BlockPos(8, 2, 30));
        BradEntity other = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(10, 2, 8));
        UUID id = assign(helper, raptor, new BlockPos(24, 0, 12), new BlockPos(39, 17, 28));
        FacilityEvents.GATEWAY.tranquilize(raptor, 400);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "not noticed"))
                .thenExecute(() -> helper.assertTrue(facility().security().incident(id).orElseThrow().quiet(), "raised the alarm for a sleeping dinosaur"))
                .thenWaitUntil(() -> helper.assertTrue(truck.cargo().isPresent(), "not loaded, truck " + at(helper, truck)))
                .thenExecute(() -> helper.assertTrue(facility().security().assignmentOf(other.unitId()).isPresent(), "nobody goes along with the truck"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not home, truck " + at(helper, truck) + ", raptor " + at(helper, raptor)))
                .thenExecute(() -> {
                    helper.assertTrue(truck.cargo().isEmpty() && facility().isAtHome(id, raptor.position()), "not put down at home");
                    helper.assertTrue(FacilityEvents.GATEWAY.read(raptor).asleep(), "awake on arrival");
                })
                .thenWaitUntil(() -> helper.assertTrue(near(helper, truck, new BlockPos(8, 2, 30), 3.5), "the truck does not return, " + at(helper, truck)))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Moved to another paddock by order: a truck comes, all by itself, and nothing is an escape. */
    @GameTest(template = "hall", batch = "transfer", timeoutTicks = 3000, skyAccess = true)
    public static void dinosaurIsTransferredWithoutAnAlarm(GameTestHelper helper) {
        long start = facility().now(); // The log is shared with all other tests.
        paddock(helper);
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(8, 2, 30));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(10, 2, 8));
        UUID id = assign(helper, raptor, new BlockPos(24, 0, 12), new BlockPos(39, 17, 28));
        BlockPos from = helper.absolutePos(new BlockPos(2, 0, 2));
        BlockPos to = helper.absolutePos(new BlockPos(18, 17, 16));
        helper.assertTrue(facility().areas().create(helper.getLevel(), from, to, "Old paddock") == Areas.Plan.CREATED, "no old paddock");
        facility().assign(id, facility().areaByName("Old paddock").map(ContainmentArea::id));
        FacilityEvents.GATEWAY.tranquilize(raptor, 600);
        helper.startSequence()
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(facility().security().incident(id).isEmpty(), "an alarm in its own paddock");
                    helper.assertTrue(facility().transfer(id, id), "refused");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "nobody is asked to move it"))
                .thenExecute(() -> {
                    Incident incident = facility().security().incident(id).orElseThrow();
                    helper.assertTrue(incident.transfer() && !incident.alarming(), "treated as an escape");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not moved, truck " + at(helper, truck) + ", raptor " + at(helper, raptor)))
                .thenExecute(() -> {
                    helper.assertTrue(facility().isAtHome(id, raptor.position()), "not in the new paddock");
                    helper.assertTrue(facility().data().log().stream().noneMatch(entry -> entry.gameTime() >= start && entry.key().endsWith(".escaped")), "logged as an escape");
                    helper.assertTrue(facility().data().log().stream().anyMatch(entry -> entry.gameTime() >= start && entry.key().endsWith(".transfer_done")), "arrival not logged");
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Four drones take an awake raptor to a place somebody chose. It is no escape, neither then nor afterwards. */
    @GameTest(template = "hall", batch = "errand_bring", timeoutTicks = 4000, skyAccess = true)
    public static void dronesBringADinosaurWhereItIsWanted(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        for (int i = 0; i < 4; i++) {
            helper.spawn(ModEntities.DRONE.get(), new BlockPos(3 + i * 4, 2, 3));
        }
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(10, 2, 14));
        UUID id = assign(helper, raptor, new BlockPos(2, 0, 6), new BlockPos(18, 17, 22));
        Vec3 to = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(31, 2, 31)));
        helper.setDayTime(4000);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(facility().errands().bring(id, new FacilityPos(helper.getLevel().dimension().location().toString(), to.x, to.y, to.z)) == Errands.Result.ORDERED, "refused"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not there: " + at(helper, raptor)))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.position().distanceTo(to) < 6, "left at " + at(helper, raptor));
                    helper.assertTrue(facility().data().dinosaur(id).away(), "not known to be out on purpose");
                    raptor.setNoAi(true);
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(facility().security().incident(id).isEmpty(), "counts as escaped after it was brought there");
                    facility().transfer(id, id);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).filter(Incident::transfer).isPresent(), "cannot be sent home"))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** The B.R.A.D.-X does it alone, and only because it was told to. */
    @GameTest(template = "hall", batch = "errand_emp", timeoutTicks = 1500, skyAccess = true)
    public static void bradXPutsADinosaurToSleepByOrder(GameTestHelper helper) {
        sedate(helper, helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(5, 2, 5)));
    }

    @GameTest(template = "hall", batch = "errand_gas", timeoutTicks = 1500, skyAccess = true)
    public static void oneDronePutsADinosaurToSleepByOrder(GameTestHelper helper) {
        sedate(helper, helper.spawn(ModEntities.DRONE.get(), new BlockPos(5, 2, 5)));
    }

    private static void sedate(GameTestHelper helper, SecurityRobot unit) {
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(30, 2, 30));
        UUID id = raptor.getUUID();
        facility().register(raptor, "").orElseThrow();
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, guard, 38, 2);
        PlayerGameTests.stand(helper, staff, 38, 2);
        helper.setDayTime(4000);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    facility().tablets().perform(staff, TabletAction.DINOSAUR_SEDATE, id);
                    helper.assertTrue(facility().security().incident(id).isEmpty(), "ordered without permission");
                    facility().tablets().perform(guard, TabletAction.DINOSAUR_SEDATE, id);
                    helper.assertTrue(facility().security().incident(id).filter(Incident::sedate).isPresent(), "not ordered");
                })
                .thenWaitUntil(() -> helper.assertTrue(FacilityEvents.GATEWAY.read(raptor).asleep(), "awake at " + at(helper, raptor) + ", unit " + at(helper, unit) + " " + unit.activity()))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty() && !unit.isAlert(), "not finished"))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.getHealth() > raptor.getMaxHealth() - 0.1, "hurt it: %s of %s, %s".formatted(raptor.getHealth(), raptor.getMaxHealth(), FacilityEvents.GATEWAY.vitals(raptor)));
                    helper.assertTrue(facility().errands().sedate(id) == Errands.Result.ALREADY_ASLEEP, "wakes it up to put it to sleep");
                    PlayerGameTests.leave(helper, guard);
                    PlayerGameTests.leave(helper, staff);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Asleep it is carried, to a place chosen on the map, which has no height. */
    @GameTest(template = "hall", batch = "errand_truck", timeoutTicks = 3000, skyAccess = true)
    public static void truckBringsASleepingDinosaurWhereItIsWanted(GameTestHelper helper) {
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(8, 2, 8));
        UUID id = raptor.getUUID();
        facility().register(raptor, "").orElseThrow();
        FacilityEvents.GATEWAY.tranquilize(raptor, 1200);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        PlayerGameTests.stand(helper, guard, 38, 2);
        BlockPos to = helper.absolutePos(new BlockPos(30, 2, 30));
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    facility().tablets().bring(guard, id, to.getX(), to.getZ());
                    helper.assertTrue(facility().security().incident(id).isEmpty(), "ordered without a truck");
                    helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(20, 2, 8));
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    facility().tablets().bring(guard, id, to.getX(), to.getZ());
                    helper.assertTrue(facility().security().incident(id).isPresent(), "not ordered");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not there: " + at(helper, raptor)))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.getVehicle() == null && raptor.position().distanceTo(Vec3.atBottomCenterOf(to)) < 12, "left at " + at(helper, raptor));
                    PlayerGameTests.leave(helper, guard);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** All kinds of units at once. The raptor walks with its own AI, and the paddock has a gate. */
    @GameTest(template = "hall", batch = "everyone", timeoutTicks = 4000, skyAccess = true)
    public static void everyoneWorksTogetherOnOneEscape(GameTestHelper helper) {
        paddock(helper);
        List<SecurityRobot> units = crew(helper);
        TransporterEntity truck = mannedTruck(helper, new BlockPos(6, 2, 34));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(12, 2, 20));
        UUID id = assign(helper, raptor, new BlockPos(24, 0, 12), new BlockPos(39, 17, 28));
        int[] most = new int[1];
        helper.onEachTick(() -> facility().security().incident(id).ifPresent(incident -> most[0] = Math.max(most[0], incident.crew().size())));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "no alarm"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not home: " + at(helper, raptor)
                        + facility().security().incident(id).map(i -> ", crew " + i.crew().size() + ", transport " + i.transportWanted()).orElse("")))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.isAlive() && facility().isAtHome(id, raptor.position()), "closed too early");
                    helper.assertTrue(most[0] >= 6, "only " + most[0] + " units took part");
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    for (SecurityRobot unit : units) {
                        helper.assertTrue(facility().security().assignmentOf(unit.unitId()).isEmpty() && !unit.isAlert(), unit.getName().getString() + " is still busy");
                        helper.assertTrue(unit.isAlive(), "a unit was lost");
                    }
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Home is a floor below. It is put to sleep and rides the truck down the elevator. */
    @GameTest(template = "hall", batch = "underground", timeoutTicks = 6000, skyAccess = true)
    public static void escapedDinosaurIsTakenUnderground(GameTestHelper helper) {
        int upper = twoFloors(helper);
        // A railing, because raptors like to jump down.
        fill(helper, new BlockPos(22, upper + 1, 0), new BlockPos(22, upper + 6, 13), Blocks.GLASS);
        fill(helper, new BlockPos(22, upper + 1, 19), new BlockPos(22, upper + 6, 39), Blocks.GLASS);
        fill(helper, new BlockPos(23, upper + 1, 13), new BlockPos(31, upper + 6, 13), Blocks.GLASS);
        fill(helper, new BlockPos(23, upper + 1, 19), new BlockPos(31, upper + 6, 19), Blocks.GLASS);
        fill(helper, new BlockPos(32, upper + 1, 14), new BlockPos(32, upper + 6, 18), Blocks.GLASS);
        TransporterEntity truck = mannedTruck(helper, new BlockPos(6, upper + 1, 32));
        List<SecurityRobot> drones = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            drones.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(3 + i * 4, upper + 1, 3)));
        }
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(9, upper + 1, 16));
        UUID id = assign(helper, raptor, new BlockPos(0, 0, 0), new BlockPos(18, 7, 39));
        StringBuilder way = new StringBuilder();
        helper.onEachTick(() -> {
            if (raptor.tickCount % 20 == 0 && raptor.tickCount < 800) {
                way.append(' ').append(at(helper, raptor));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "no alarm"))
                .thenExecute(() -> facility().security().reinforce(id, UnitType.TRANSPORTER)) // It could walk, but somebody wants it carried.
                .thenWaitUntil(() -> helper.assertTrue(truck.cargo().isPresent(), "not loaded, raptor %s asleep %s home %s incident %s, truck %s %s, raptor's way:%s".formatted(
                        at(helper, raptor), FacilityEvents.GATEWAY.read(raptor).asleep(), facility().isAtHome(id, raptor.position()),
                        facility().security().incident(id).isPresent(), at(helper, truck), truck.activity(), way)))
                .thenIdle(45)
                .thenExecute(() -> {
                    Incident incident = facility().security().incident(id).orElseThrow();
                    helper.assertTrue(incident.crewCount(UnitType.DRONE) == 0, "drones are no longer needed, but there are " + incident.crewCount(UnitType.DRONE));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not home, truck " + at(helper, truck)))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.isAlive() && facility().isAtHome(id, raptor.position()), "not downstairs: " + at(helper, raptor));
                    helper.assertTrue(raptor.getY() < helper.absolutePos(new BlockPos(0, 4, 0)).getY(), "still upstairs");
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** It jumped down to the floor of its home, but outside. The units are still upstairs. */
    @GameTest(template = "hall", batch = "jumped_down", timeoutTicks = 6000, skyAccess = true)
    public static void dinosaurThatJumpedDownIsBroughtHome(GameTestHelper helper) {
        bringHomeFrom(helper, new BlockPos(26, 2, 30));
    }

    /** No railing: it may jump down at any moment, also while units deal with it. */
    @GameTest(template = "hall", batch = "open_edge", timeoutTicks = 6000, skyAccess = true)
    public static void dinosaurAtAnOpenEdgeIsBroughtHome(GameTestHelper helper) {
        bringHomeFrom(helper, new BlockPos(9, 10, 16));
    }

    private static void bringHomeFrom(GameTestHelper helper, BlockPos start) {
        int upper = twoFloors(helper);
        TransporterEntity truck = mannedTruck(helper, new BlockPos(6, upper + 1, 32));
        List<SecurityRobot> drones = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            drones.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(3 + i * 4, upper + 1, 3)));
        }
        Mob raptor = dinosaur(helper, "velociraptor", start);
        UUID id = assign(helper, raptor, new BlockPos(0, 0, 0), new BlockPos(18, 7, 39));
        StringBuilder way = new StringBuilder();
        helper.onEachTick(() -> {
            if (raptor.tickCount % 200 == 0) {
                way.append(' ').append(at(helper, raptor)).append(FacilityEvents.GATEWAY.read(raptor).asleep() ? "z" : "");
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "no alarm"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not home: raptor %s, truck %s %s, drones %s, way%s".formatted(
                        at(helper, raptor), at(helper, truck), truck.activity(),
                        drones.stream().map(drone -> at(helper, drone) + drone.activity() + Math.round(drone.batteryLevel() * 100) + "%").toList(), way)))
                .thenExecute(() -> helper.assertTrue(raptor.isAlive() && facility().isAtHome(id, raptor.position()), "closed too early: %s alive %s removed %s health %s asleep %s tick %s, truck %s %s, way%s".formatted(at(helper, raptor), raptor.isAlive(), raptor.getRemovalReason(), raptor.getHealth(),
                        FacilityEvents.GATEWAY.read(raptor).asleep(), raptor.tickCount, at(helper, truck), truck.activity(), way)))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    @GameTest(template = "hall", batch = "zones", timeoutTicks = 400, skyAccess = true)
    public static void everyAreaCanHaveItsOwnResponse(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(10, 2, 10));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor, new BlockPos(24, 0, 12), new BlockPos(39, 17, 28));
        facility().setAreaResponse(id, AreaResponse.ASK);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "no alarm"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(facility().security().incident(id).orElseThrow().state() == Incident.State.AWAITING_AUTHORIZATION, "did not ask");
                    helper.assertTrue(facility().security().assignmentOf(brad.unitId()).isEmpty(), "went without permission");
                    facility().security().authorize(id);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().assignmentOf(brad.unitId()).isPresent(), "does not go"))
                .thenSucceed();
    }

    // --- Setting up ---

    /** A second floor over half of the hall, and an elevator for the truck. Returns the height of that floor. */
    private static int twoFloors(GameTestHelper helper) {
        int upper = 9;
        fill(helper, new BlockPos(0, upper, 0), new BlockPos(22, upper, 39), Blocks.STONE);
        // The car stands upstairs, nine blocks long, and opens to the hall below on its far side.
        fill(helper, new BlockPos(23, upper, 14), new BlockPos(31, upper, 18), ModBlocks.ELEVATOR_PLATFORM.get());
        helper.setBlock(new BlockPos(20, upper, 16), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(20, 1, 16), ModBlocks.FLOOR_MARKER.get());
        fill(helper, new BlockPos(23, 1, 14), new BlockPos(31, 1, 18), Blocks.AIR); // The bottom of the shaft.
        connect(helper, new BlockPos(23, upper, 14), new BlockPos(31, upper, 18), "connected_elevator");
        return upper;
    }

    private static List<SecurityRobot> crew(GameTestHelper helper) {
        List<SecurityRobot> units = new ArrayList<>();
        units.add(helper.spawn(ModEntities.BRAD.get(), new BlockPos(3, 2, 6)));
        units.add(helper.spawn(ModEntities.BRAD.get(), new BlockPos(3, 2, 10)));
        units.add(helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(3, 2, 14)));
        for (int i = 0; i < 4; i++) {
            units.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(6 + i * 4, 2, 3)));
        }
        return units;
    }

    private static TransporterEntity mannedTruck(GameTestHelper helper, BlockPos at) {
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), at);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), at.offset(0, 0, -3));
        brad.drive(truck);
        return truck;
    }

    /** Walls around the area from (24, 12) to (39, 28), with a gate seven blocks wide on the near side. */
    private static void paddock(GameTestHelper helper) {
        fill(helper, new BlockPos(23, 2, 11), new BlockPos(23, 5, 29), Blocks.STONE);
        fill(helper, new BlockPos(23, 2, 11), new BlockPos(39, 5, 11), Blocks.STONE);
        fill(helper, new BlockPos(23, 2, 29), new BlockPos(39, 5, 29), Blocks.STONE);
        fill(helper, new BlockPos(23, 2, 17), new BlockPos(23, 5, 23), ModBlocks.CONTAINMENT_GATE.get());
        connect(helper, new BlockPos(23, 2, 17), new BlockPos(23, 5, 23), "connected_door");
    }

    private static void connect(GameTestHelper helper, BlockPos from, BlockPos to, String expected) {
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
        helper.assertTrue(result.equals(expected), "expected " + expected + " but got " + result);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    /** By day, because at night it might sleep before the test wants it to. */
    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        helper.setDayTime(4000);
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    /** The area gets the id of its dinosaur. */
    private static UUID assign(GameTestHelper helper, Mob dinosaur, BlockPos from, BlockPos to) {
        UUID id = dinosaur.getUUID();
        BlockPos a = helper.absolutePos(from);
        BlockPos b = helper.absolutePos(to);
        facility().register(dinosaur, "Test " + dinosaur.getType().toShortString());
        facility().addArea(ContainmentArea.between(id, "Hall " + id, helper.getLevel().dimension().location().toString(),
                a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        facility().assign(id, Optional.of(id));
        return id;
    }

    private static boolean near(GameTestHelper helper, Entity entity, BlockPos to, double distance) {
        return entity.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(to))) < distance;
    }

    private static String at(GameTestHelper helper, Entity entity) {
        Vec3 at = entity.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)));
        return "(%.1f, %.1f, %.1f)".formatted(at.x, at.y, at.z);
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private NetworkGameTests() {}
}
