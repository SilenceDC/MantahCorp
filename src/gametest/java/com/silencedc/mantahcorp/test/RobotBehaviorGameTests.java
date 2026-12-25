package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.ChargingStationBlock;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Batches keep robots of one test from answering the incidents of another. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RobotBehaviorGameTests {
    private static final String ROBOTS = "robots";
    private static final BlockPos STATION = new BlockPos(12, 2, 8);

    @GameTest(template = "empty", batch = ROBOTS, timeoutTicks = 2400)
    public static void patrolVisitsEveryWaypointAroundAWall(GameTestHelper helper) {
        for (int z = 0; z < 13; z++) {
            helper.setBlock(new BlockPos(8, 2, z), Blocks.STONE);
            helper.setBlock(new BlockPos(8, 3, z), Blocks.STONE);
        }
        BradEntity brad = spawn(helper, 3, 3);
        BlockPos near = new BlockPos(3, 2, 3);
        BlockPos far = new BlockPos(13, 2, 3);
        helper.assertTrue(brad.patrol(List.of(helper.absolutePos(near), helper.absolutePos(far))), "route refused");
        helper.startSequence()
                .thenWaitUntil(() -> assertNear(helper, brad, far, 2))
                .thenWaitUntil(() -> assertNear(helper, brad, near, 2))
                .thenWaitUntil(() -> assertNear(helper, brad, far, 2))
                .thenSucceed();
    }

    /** One waypoint is sealed in stone. The patrol must go on without it. */
    @GameTest(template = "empty", batch = ROBOTS, timeoutTicks = 1500)
    public static void patrolSkipsAnUnreachableWaypoint(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(6, 2, 6, 10, 5, 10)) {
            if (pos.getX() == 6 || pos.getX() == 10 || pos.getZ() == 6 || pos.getZ() == 10 || pos.getY() == 5) {
                helper.setBlock(pos.immutable(), Blocks.STONE);
            }
        }
        BradEntity brad = spawn(helper, 2, 2);
        BlockPos goal = new BlockPos(13, 2, 13);
        brad.patrol(List.of(helper.absolutePos(new BlockPos(8, 2, 8)), helper.absolutePos(goal)));
        helper.succeedWhen(() -> assertNear(helper, brad, goal, 2));
    }

    @GameTest(template = "empty", batch = ROBOTS, timeoutTicks = 600)
    public static void guardReturnsToItsPost(GameTestHelper helper) {
        BradEntity brad = spawn(helper, 3, 3);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> brad.order(UnitOrder.STAY, null))
                .thenExecute(() -> move(helper, brad, new BlockPos(12, 2, 12)))
                .thenIdle(5)
                .thenWaitUntil(() -> assertNear(helper, brad, new BlockPos(3, 2, 3), 1.5))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = ROBOTS, timeoutTicks = 3600)
    public static void tiredRobotChargesAndGoesBackToWork(GameTestHelper helper) {
        helper.setBlock(STATION, ModBlocks.BRAD_STATION.get());
        BradEntity brad = spawn(helper, 3, 3);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    brad.order(UnitOrder.STAY, null);
                    brad.setHealth(20);
                    brad.setBattery(0.2F);
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.stance() == RobotStance.CHARGING, "not docked"))
                .thenIdle(40)
                .thenExecute(() -> {
                    Vec3 pad = helper.absoluteVec(Vec3.atBottomCenterOf(STATION));
                    helper.assertTrue(brad.position().subtract(pad).horizontalDistance() < 0.1, "not centered on the pad");
                    helper.assertBlockProperty(STATION, ChargingStationBlock.CHARGING, true);
                    helper.assertTrue(brad.batteryLevel() > 0.2F, "not charging");
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.batteryLevel() >= 0.95F, "not full"))
                .thenWaitUntil(() -> assertNear(helper, brad, new BlockPos(3, 2, 3), 1.5))
                .thenExecute(() -> {
                    helper.assertBlockProperty(STATION, ChargingStationBlock.CHARGING, false);
                    helper.assertTrue(brad.getHealth() > 20, "not repaired: " + brad.getHealth());
                    helper.destroyBlock(STATION);
                    BlockPos at = helper.absolutePos(STATION);
                    helper.assertTrue(facility().stations().all().stream().noneMatch(s -> s.x() == at.getX() && s.z() == at.getZ()), "station still listed");
                })
                .thenSucceed();
    }

    /** Giving up on a station once crashed the server. */
    @GameTest(template = "empty", batch = ROBOTS, timeoutTicks = 900)
    public static void unreachableStationIsGivenUp(GameTestHelper helper) {
        helper.setBlock(STATION, ModBlocks.BRAD_STATION.get());
        for (BlockPos pos : BlockPos.betweenClosed(STATION.offset(-1, 0, -1), STATION.offset(1, 2, 1))) {
            if (!pos.equals(STATION) && !pos.equals(STATION.above())) {
                helper.setBlock(pos.immutable(), Blocks.STONE);
            }
        }
        BradEntity brad = spawn(helper, 3, 3);
        brad.order(UnitOrder.CHARGE, null);
        BlockPos at = helper.absolutePos(STATION);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(claimed(at), "never claimed"))
                .thenWaitUntil(() -> helper.assertTrue(!claimed(at), "still trying"))
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(brad.isAlive() && brad.stance() == RobotStance.STANDING, "in a bad state"))
                .thenSucceed();
    }

    private static boolean claimed(BlockPos at) {
        return facility().stations().all().stream().anyMatch(s -> s.x() == at.getX() && s.z() == at.getZ() && s.user().isPresent());
    }

    /** A full robot does not sit on its charger until somebody thinks of it, and one with enough comes when it is called. */
    @GameTest(template = "empty", batch = "after_charging", timeoutTicks = 1600)
    public static void chargedRobotsAreReadyForWork(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos pad = new BlockPos(12, 2, 12);
        helper.setBlock(pad, ModBlocks.BRAD_STATION.get());
        BradEntity brad = spawn(helper, 3, 3);
        brad.order(UnitOrder.ROUNDS, null);
        brad.setBattery(0.6F);
        brad.order(UnitOrder.CHARGE, null);
        Runnable charging = () -> helper.assertTrue(brad.stance() == RobotStance.CHARGING, "not charging: " + brad.activity());
        helper.startSequence()
                .thenWaitUntil(charging)
                .thenExecute(() -> brad.setBattery(0.99F))
                .thenWaitUntil(() -> helper.assertTrue(brad.order() == UnitOrder.ROUNDS && brad.stance() == RobotStance.STANDING, "full, and does nothing: " + brad.activity()))
                .thenExecute(() -> {
                    brad.guard(helper.absolutePos(new BlockPos(3, 2, 3)));
                    brad.setBattery(0.6F);
                    brad.order(UnitOrder.CHARGE, null);
                })
                .thenWaitUntil(charging)
                .thenExecute(() -> brad.setBattery(0.99F))
                .thenWaitUntil(() -> helper.assertTrue(brad.order() == UnitOrder.STAY && brad.blockPosition().closerThan(helper.absolutePos(new BlockPos(3, 2, 3)), 2), "not back at its post"))
                .thenExecute(() -> brad.setBattery(0.2F))
                .thenWaitUntil(charging)
                .thenExecute(() -> {
                    brad.setBattery(0.5F);
                    brad.order(UnitOrder.STAY, null);
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.stance() == RobotStance.STANDING && brad.batteryLevel() < 0.8F
                        && !brad.blockPosition().closerThan(helper.absolutePos(pad), 1.5), "does not leave the charger when it is called, battery " + brad.batteryLevel()))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = ROBOTS, timeoutTicks = 400)
    public static void twoRobotsDoNotShareAStation(GameTestHelper helper) {
        BlockPos other = new BlockPos(12, 2, 3);
        helper.setBlock(STATION, ModBlocks.BRAD_STATION.get());
        helper.setBlock(other, ModBlocks.BRAD_STATION.get());
        BradEntity first = spawn(helper, 3, 5);
        BradEntity second = spawn(helper, 3, 11);
        first.setBattery(0.5F);
        second.setBattery(0.5F);
        first.order(UnitOrder.CHARGE, null);
        second.order(UnitOrder.CHARGE, null);
        helper.succeedWhen(() -> {
            helper.assertTrue(first.stance() == RobotStance.CHARGING && second.stance() == RobotStance.CHARGING, "not both docked");
            helper.assertTrue(first.distanceTo(second) > 3, "both on one pad");
        });
    }

    @GameTest(template = "empty", batch = ROBOTS)
    public static void emptyBatteryStopsTheRobot(GameTestHelper helper) {
        BradEntity brad = spawn(helper, 3, 3);
        brad.setBattery(0);
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(brad.stance() == RobotStance.OFF && !brad.isOperational(), "still running");
            brad.setBattery(0.5F);
        });
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(brad.stance() == RobotStance.STANDING && brad.isOperational(), "did not restart");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = ROBOTS)
    public static void standbySitsAndIsNotAvailable(GameTestHelper helper) {
        BradEntity brad = spawn(helper, 3, 3);
        helper.assertTrue(!brad.order(UnitOrder.PATROL, null), "accepted a patrol without a route");
        brad.order(UnitOrder.STANDBY, null);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(brad.stance() == RobotStance.SITTING && !brad.isOperational(), "not standing by");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = ROBOTS)
    public static void strayDinosaurIsReportedOnce(GameTestHelper helper) {
        spawn(helper, 3, 3);
        Mob raptor = raptor(helper, new BlockPos(10, 2, 10));
        String place = "%d, %d, %d".formatted(raptor.blockPosition().getX(), raptor.blockPosition().getY(), raptor.blockPosition().getZ());
        helper.runAfterDelay(90, () -> {
            long reports = facility().data().log().stream()
                    .filter(entry -> entry.key().endsWith(".stray") && entry.args().contains(place)).count();
            helper.assertTrue(reports == 1, reports + " reports");
            helper.succeed();
        });
    }

    /** The real thing: a dinosaur gets out, and the robot is sent, shadows it, and goes back. */
    @GameTest(template = "empty", batch = "tracking", timeoutTicks = 1200)
    public static void bradTracksAnEscapedDinosaur(GameTestHelper helper) {
        Facility facility = facility();
        BradEntity brad = spawn(helper, 2, 2);
        Mob raptor = raptor(helper, new BlockPos(13, 2, 13));
        UUID id = raptor.getUUID();
        BlockPos from = helper.absolutePos(new BlockPos(10, 0, 10));
        BlockPos to = helper.absolutePos(new BlockPos(15, 7, 15));
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), "Tracking " + id, helper.getLevel().dimension().location().toString(),
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        facility.register(raptor, "Tracked raptor");
        facility.addArea(area);
        facility.assign(id, Optional.of(area.id()));
        GameTestSequence sequence = helper.startSequence();
        sequence.thenIdle(80)
                .thenExecute(() -> move(helper, raptor, new BlockPos(13, 2, 5)))
                .thenWaitUntil(() -> helper.assertTrue(facility.security().assignmentOf(brad.unitId()).isPresent(), "not sent"))
                .thenWaitUntil(() -> {
                    double distance = brad.distanceTo(raptor);
                    helper.assertTrue(distance < 8, "too far: " + distance);
                    helper.assertTrue(brad.isAlert(), "not alert");
                })
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(brad.distanceTo(raptor) > 2.5, "too close: " + brad.distanceTo(raptor)))
                .thenExecute(() -> move(helper, raptor, new BlockPos(13, 2, 13)))
                .thenWaitUntil(() -> helper.assertTrue(!brad.isAlert(), "still on alert"))
                .thenWaitUntil(() -> assertNear(helper, brad, new BlockPos(2, 2, 2), 2.5))
                .thenExecute(() -> {
                    facility.removeArea(area.id());
                    facility.unregister(id);
                })
                .thenSucceed();
    }

    /** Reports the average server tick with a growing number of patrolling robots. */
    @GameTest(template = "empty", batch = "load", timeoutTicks = 2400)
    public static void serverLoadStaysLow(GameTestHelper helper) {
        List<BradEntity> robots = new ArrayList<>();
        List<Double> results = new ArrayList<>();
        GameTestSequence sequence = helper.startSequence();
        for (int count : new int[]{0, 1, 5, 10, 25}) {
            sequence.thenExecute(() -> {
                while (robots.size() < count) {
                    int i = robots.size();
                    BradEntity brad = spawn(helper, 2 + i % 5 * 3, 2 + i / 5 * 3);
                    brad.patrol(List.of(brad.blockPosition(), helper.absolutePos(new BlockPos(13 - i % 5 * 3, 2, 13 - i / 5 * 3))));
                    robots.add(brad);
                }
            }).thenIdle(220).thenExecute(() -> results.add(helper.getLevel().getServer().getAverageTickTimeNanos() / 1e6));
        }
        sequence.thenExecute(() -> {
            MantahCorp.LOGGER.info("Server load, ms per tick (50 is the limit) with 0, 1, 5, 10, 25 patrolling robots: {}",
                    results.stream().map("%.2f"::formatted).toList());
            helper.assertTrue(results.getLast() - results.getFirst() < 12, "25 robots cost too much: " + results);
        }).thenSucceed();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private static BradEntity spawn(GameTestHelper helper, int x, int z) {
        return helper.spawn(ModEntities.BRAD.get(), new BlockPos(x, 2, z));
    }

    private static Mob raptor(GameTestHelper helper, BlockPos at) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor"));
        Mob raptor = (Mob) helper.spawn(type, at);
        raptor.setNoAi(true);
        return raptor;
    }

    private static void move(GameTestHelper helper, Entity entity, BlockPos to) {
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(to));
        entity.moveTo(target.x, target.y, target.z);
    }

    private static void assertNear(GameTestHelper helper, Entity entity, BlockPos where, double distance) {
        double now = entity.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(where)));
        helper.assertTrue(now <= distance, "%.1f blocks from its goal".formatted(now));
    }

    private RobotBehaviorGameTests() {}
}
