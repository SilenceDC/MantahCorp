package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Convoys.Answer;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.vehicle.Column;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cars and robots that travel together, and how they park. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConvoyGameTests {
    /** They come together, drive around a wall, and park in a row that looks west. */
    @GameTest(template = "field", batch = "convoy_row", timeoutTicks = 8000, skyAccess = true)
    public static void convoyDrivesAndParksInARow(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        fill(helper, new BlockPos(0, 2, 40), new BlockPos(50, 5, 41), Blocks.STONE);
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, player, 5, 5);
        SecurityRobot scout = helper.spawn(ModEntities.DRONE.get(), new BlockPos(10, 3, 6));
        VehicleEntity first = VehicleGameTests.car(helper, ModEntities.MONARCH.get(), new BlockPos(30, 2, 25));
        SecurityRobot brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(20, 2, 10));
        VehicleEntity second = VehicleGameTests.car(helper, ModEntities.SAFARI_TOURER.get(), new BlockPos(12, 2, 14));
        SecurityRobot bradX = helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(24, 2, 8));
        VehicleEntity third = VehicleGameTests.car(helper, ModEntities.RANGER.get(), new BlockPos(45, 2, 10));
        List<UUID> members = List.of(scout.unitId(), first.getUUID(), brad.unitId(), second.getUUID(), bradX.unitId(), third.getUUID());
        BlockPos goal = helper.absolutePos(new BlockPos(24, 2, 62));
        double[] farthest = new double[1];
        helper.onEachTick(() -> {
            if (facility().convoys().state(player.getUUID()).filter("rolling"::equals).isPresent() && first.speed() > 0.15) {
                farthest[0] = Math.max(farthest[0], brad.distanceTo(first));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().data().unit(bradX.unitId()) != null, "not registered"))
                .thenExecute(() -> {
                    helper.assertTrue(facility().convoys().follow(player) == Answer.EMPTY, "drives without anybody");
                    facility().convoys().arrange(player.getUUID(), members);
                    helper.assertTrue(facility().convoys().members(player.getUUID()).equals(members), "another order");
                    facility().tablets().drive(player, Optional.empty(), goal.getX(), goal.getZ(), 90, false);
                    helper.assertTrue(facility().convoys().state(player.getUUID()).isPresent() && !brad.isOperational(), "refused");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).isEmpty(), facility().convoys().describe(player.getUUID())))
                .thenExecute(() -> {
                    List<VehicleEntity> cars = List.of(first, second, third);
                    for (int i = 0; i < 3; i++) {
                        Vec3 at = helper.relativeVec(cars.get(i).position());
                        helper.assertTrue(Math.abs(Mth.wrapDegrees(cars.get(i).getYRot() - 90)) < 4, cars.get(i).model() + " looks to " + cars.get(i).getYRot());
                        helper.assertTrue(Math.abs(at.z - 62.5) < 1.5, cars.get(i).model() + " stands at " + at);
                        helper.assertTrue(i == 0 ? Math.abs(at.x - 24.5) < 1.5 : at.x > helper.relativeVec(cars.get(i - 1).position()).x + 6, cars.get(i).model() + " stands at " + at);
                    }
                    Vec3 beside = brad.position().subtract(first.position());
                    helper.assertTrue(Math.abs(beside.x) < 4 && Math.abs(beside.z) > 1.5 && beside.horizontalDistance() < 6 && bradX.position().distanceTo(second.position()) < 6 && scout.position().distanceTo(first.position()) < 10, "the robots are at %s and %s".formatted(helper.relativeVec(brad.position()), helper.relativeVec(scout.position())));
                    helper.assertTrue(farthest[0] < 40, "a B.R.A.D. fell behind by " + farthest[0]);
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** A passage where nobody fits beside a car, and room again behind it. */
    @GameTest(template = "field", batch = "convoy_narrow", timeoutTicks = 8000, skyAccess = true)
    public static void escortGoesThroughANarrowPassage(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        fill(helper, new BlockPos(0, 2, 28), new BlockPos(28, 5, 44), Blocks.STONE);
        fill(helper, new BlockPos(33, 2, 28), new BlockPos(63, 5, 44), Blocks.STONE);
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, player, 5, 5);
        VehicleEntity first = VehicleGameTests.car(helper, ModEntities.MONARCH.get(), new BlockPos(30, 2, 18));
        VehicleEntity second = VehicleGameTests.car(helper, ModEntities.RANGER.get(), new BlockPos(30, 2, 9));
        List<SecurityRobot> escort = List.of(helper.spawn(ModEntities.BRAD.get(), new BlockPos(26, 2, 18)), helper.spawn(ModEntities.BRAD.get(), new BlockPos(34, 2, 18)),
                helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(26, 2, 9)), helper.spawn(ModEntities.BRAD.get(), new BlockPos(34, 2, 9)));
        BlockPos goal = helper.absolutePos(new BlockPos(30, 2, 60));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(escort.stream().allMatch(robot -> facility().data().unit(robot.unitId()) != null), "not registered"))
                .thenExecute(() -> {
                    facility().convoys().arrange(player.getUUID(), List.of(first.getUUID(), escort.get(0).unitId(), escort.get(1).unitId(), second.getUUID(), escort.get(2).unitId(), escort.get(3).unitId()));
                    facility().tablets().drive(player, Optional.empty(), goal.getX(), goal.getZ(), 0, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).isEmpty(), facility().convoys().describe(player.getUUID())))
                .thenExecute(() -> {
                    for (int i = 0; i < 4; i++) {
                        Vec3 off = escort.get(i).position().subtract((i < 2 ? first : second).position());
                        helper.assertTrue(Math.abs(off.x) > 1.5 && off.horizontalDistance() < 6.5, "robot " + i + " stands at " + off + " from its car");
                    }
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** Side by side, to the north. */
    @GameTest(template = "field", batch = "convoy_line", timeoutTicks = 8000, skyAccess = true)
    public static void convoyParksSideBySide(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        List<VehicleEntity> cars = List.of(VehicleGameTests.car(helper, ModEntities.SOVEREIGN.get(), new BlockPos(40, 2, 30)), VehicleGameTests.car(helper, ModEntities.TRAIL_RUNNER.get(), new BlockPos(40, 2, 20)),
                VehicleGameTests.car(helper, ModEntities.POLAR_CRAWLER.get(), new BlockPos(40, 2, 10)));
        player.startRiding(cars.get(1), true);
        BlockPos goal = helper.absolutePos(new BlockPos(30, 2, 60));
        helper.startSequence()
                .thenExecute(() -> {
                    facility().convoys().arrange(player.getUUID(), cars.stream().map(VehicleEntity::getUUID).toList());
                    facility().tablets().drive(player, Optional.empty(), goal.getX(), goal.getZ(), 180, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).isEmpty(), facility().convoys().describe(player.getUUID())))
                .thenExecute(() -> {
                    for (int i = 0; i < 3; i++) {
                        Vec3 at = helper.relativeVec(cars.get(i).position());
                        helper.assertTrue(Math.abs(Mth.wrapDegrees(cars.get(i).getYRot() - 180)) < 4 && Math.abs(at.z - 60.5) < 1.5, cars.get(i).model() + " stands at " + at + " and looks to " + cars.get(i).getYRot());
                        helper.assertTrue(Math.abs(Math.abs(at.x - 30.5) - i * Column.LANE) < 1.5, cars.get(i).model() + " stands at " + at);
                    }
                    helper.assertTrue(player.getVehicle() == cars.get(1), "it lost its passenger");
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** Somebody drives the first car in a wide curve. The others stay on its trail, until the driver gets out. */
    @GameTest(template = "field", batch = "convoy_follow", timeoutTicks = 4000, skyAccess = true)
    public static void convoyFollowsADriver(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        VehicleEntity first = VehicleGameTests.car(helper, ModEntities.MONARCH.get(), new BlockPos(20, 2, 20));
        VehicleEntity second = VehicleGameTests.car(helper, ModEntities.RANGER.get(), new BlockPos(20, 2, 10));
        SecurityRobot drone = helper.spawn(ModEntities.DRONE.get(), new BlockPos(24, 3, 10));
        double[] angle = new double[1];
        boolean[] drives = new boolean[1];
        double[] worst = new double[1];
        SecurityRobot left = helper.spawn(ModEntities.BRAD.get(), new BlockPos(24, 2, 20));
        SecurityRobot right = helper.spawn(ModEntities.BRAD.get(), new BlockPos(16, 2, 20));
        double[] late = new double[4];
        Vec3 middle = helper.absoluteVec(new Vec3(40.5, 2, 20.5));
        helper.onEachTick(() -> {
            if (drives[0] && angle[0] < Math.PI) {
                // What the client of the driver does: around a point, 20 blocks away from it.
                angle[0] += 0.3 / 20;
                first.setYRot((float) (-angle[0] * Mth.RAD_TO_DEG));
                first.setPos(middle.x - 20 * Math.cos(angle[0]), middle.y, middle.z + 20 * Math.sin(angle[0]));
                if (angle[0] > 0.6) {
                    Vec3 ahead = Column.ahead(first.getYRot());
                    late[0]++;
                    for (SecurityRobot robot : List.of(left, right)) {
                        Vec3 off = robot.position().subtract(first.position());
                        double front = off.dot(ahead);
                        double side = off.x * ahead.z - off.z * ahead.x;
                        late[1] += front / 2;
                        late[robot == left ? 2 : 3] += side;
                    }
                }
                if (angle[0] > 1) {
                    Vec3 off = second.position().subtract(middle);
                    worst[0] = Math.max(worst[0], Math.abs(off.horizontalDistance() - 20));
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().data().unit(drone.unitId()) != null && facility().data().unit(left.unitId()) != null && facility().data().unit(right.unitId()) != null, "not registered"))
                .thenExecute(() -> {
                    facility().convoys().arrange(player.getUUID(), List.of(first.getUUID(), left.unitId(), right.unitId(), second.getUUID(), drone.unitId()));
                    helper.assertTrue(facility().convoys().follow(player) == Answer.NO_DRIVER, "nobody drives");
                    player.startRiding(first, true);
                    facility().tablets().perform(player, TabletAction.CONVOY_FOLLOW, UUID.randomUUID());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).filter("rolling"::equals).isPresent(), facility().convoys().describe(player.getUUID())))
                .thenExecute(() -> drives[0] = true)
                .thenWaitUntil(() -> helper.assertTrue(angle[0] >= Math.PI, "still driving"))
                .thenIdle(100)
                .thenExecute(() -> {
                    double gap = second.position().distanceTo(first.position());
                    helper.assertTrue(gap > 5 && gap < 13, "gap %.1f, %s".formatted(gap, facility().convoys().describe(player.getUUID())));
                    String beside = "on average %.1f ahead, %.1f and %.1f to the left".formatted(late[1] / late[0], late[2] / late[0], late[3] / late[0]);
                    com.silencedc.mantahcorp.MantahCorp.LOGGER.info("Escort: {}", beside);
                    helper.assertTrue(Math.abs(late[1] / late[0]) < 2.5 && late[2] / late[0] > 1.8 && late[3] / late[0] < -1.8, beside);
                    helper.assertTrue(worst[0] < 2, "it left the trail by " + worst[0]);
                    helper.assertTrue(drone.position().distanceTo(first.position()) < 20, "the drone is " + drone.position().distanceTo(first.position()) + " away");
                    player.stopRiding();
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).isEmpty(), "goes on without a driver"))
                .thenExecute(() -> {
                    helper.assertTrue(second.goal().isEmpty(), "still wants to go somewhere");
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** One after the other, because only one fits in. */
    @GameTest(template = "hall", batch = "convoy_elevator", timeoutTicks = 9000, skyAccess = true)
    public static void convoyTakesTheElevator(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        int low = 1;
        int high = 8;
        fill(helper, new BlockPos(13, high, 0), new BlockPos(39, high, 39), Blocks.STONE);
        fill(helper, new BlockPos(2, low, 12), new BlockPos(12, low, 22), ModBlocks.ELEVATOR_PLATFORM.get());
        helper.setBlock(new BlockPos(13, low, 17), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(13, high, 17), ModBlocks.FLOOR_MARKER.get());
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(new BlockPos(2, low, 12)), helper.absolutePos(new BlockPos(12, low, 22)));
        helper.assertTrue(result.equals("connected_elevator"), "got " + result);
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        VehicleEntity first = VehicleGameTests.car(helper, ModEntities.TRAIL_RUNNER.get(), new BlockPos(30, 2, 26));
        VehicleEntity second = VehicleGameTests.car(helper, ModEntities.RANGER.get(), new BlockPos(30, 2, 16));
        SecurityRobot brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(24, 2, 10));
        Vec3 up = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(30, high + 1, 30)));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().data().unit(brad.unitId()) != null, "not registered"))
                .thenExecute(() -> {
                    facility().convoys().arrange(player.getUUID(), List.of(first.getUUID(), second.getUUID(), brad.unitId()));
                    Answer answer = facility().convoys().drive(player, up.x, up.y, up.z, 0F, false);
                    helper.assertTrue(answer == Answer.STARTED, "answer: " + answer);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).isEmpty(), facility().convoys().describe(player.getUUID())))
                .thenExecute(() -> {
                    for (VehicleEntity car : List.of(first, second)) {
                        helper.assertTrue(Math.abs(car.getY() - up.y) < 0.6 && Math.abs(Mth.wrapDegrees(car.getYRot())) < 4, car.model() + " is at " + helper.relativeVec(car.position()) + " and looks to " + car.getYRot());
                    }
                    helper.assertTrue(first.position().distanceTo(second.position()) > 5, "they stand in each other");
                    helper.assertTrue(Math.abs(brad.getY() - up.y) < 1, "the B.R.A.D. stayed below at " + helper.relativeVec(brad.position()));
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** The goal is far from the elevator. The first car waits for the others before it goes on. */
    @GameTest(template = "field", batch = "convoy_together", timeoutTicks = 10000, skyAccess = true)
    public static void convoyStaysTogetherAtAnElevator(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        int low = 1;
        int high = 8;
        fill(helper, new BlockPos(13, high, 6), new BlockPos(61, high, 28), Blocks.STONE);
        fill(helper, new BlockPos(2, low, 12), new BlockPos(12, low, 22), ModBlocks.ELEVATOR_PLATFORM.get());
        helper.setBlock(new BlockPos(13, low, 17), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(13, high, 17), ModBlocks.FLOOR_MARKER.get());
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(new BlockPos(2, low, 12)), helper.absolutePos(new BlockPos(12, low, 22)));
        helper.assertTrue(result.equals("connected_elevator"), "got " + result);
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        VehicleEntity first = VehicleGameTests.car(helper, ModEntities.TRAIL_RUNNER.get(), new BlockPos(28, 2, 17));
        List<VehicleEntity> others = List.of(VehicleGameTests.car(helper, ModEntities.MONARCH.get(), new BlockPos(38, 2, 17)), VehicleGameTests.car(helper, ModEntities.RANGER.get(), new BlockPos(48, 2, 17)));
        SecurityRobot brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(28, 2, 12));
        BlockPos up = helper.absolutePos(new BlockPos(50, high + 1, 17));
        double[] ahead = new double[1];
        helper.onEachTick(() -> {
            // While somebody is still below, the first car may not be far from the elevator.
            if (others.stream().anyMatch(car -> car.getY() < up.getY() - 1)) {
                ahead[0] = Math.max(ahead[0], first.getY() > up.getY() - 1 ? helper.relativeVec(first.position()).x - 13 : 0);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().data().unit(brad.unitId()) != null, "not registered"))
                .thenExecute(() -> {
                    facility().convoys().arrange(player.getUUID(), List.of(first.getUUID(), brad.unitId(), others.get(0).getUUID(), others.get(1).getUUID()));
                    // What a click on that level of the map sends.
                    facility().tablets().drive(player, Optional.empty(), up.getX(), Optional.of(up.getY()), up.getZ(), 270, false);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().convoys().state(player.getUUID()).isEmpty(), facility().convoys().describe(player.getUUID())))
                .thenExecute(() -> {
                    helper.assertTrue(ahead[0] > 5 && ahead[0] < 26, "the first car was %.1f blocks ahead".formatted(ahead[0]));
                    for (int i = 0; i < 3; i++) {
                        VehicleEntity car = i == 0 ? first : others.get(i - 1);
                        Vec3 at = helper.relativeVec(car.position());
                        helper.assertTrue(Math.abs(car.getY() - up.getY()) < 0.6 && at.x < 52 - 7 * i && at.x > 28, car.model() + " is at " + at);
                    }
                    helper.assertTrue(brad.position().distanceTo(first.position()) < 7, "the B.R.A.D. is at " + helper.relativeVec(brad.position()));
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** Somebody chose a floor below another one on the map. Without a height the car would go up. */
    @GameTest(template = "hall", batch = "map_level", timeoutTicks = 3000, skyAccess = true)
    public static void carGoesToTheLevelOfTheMap(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        fill(helper, new BlockPos(14, 8, 0), new BlockPos(39, 8, 39), Blocks.STONE);
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        VehicleEntity car = VehicleGameTests.car(helper, ModEntities.RANGER.get(), new BlockPos(6, 2, 8));
        BlockPos goal = helper.absolutePos(new BlockPos(28, 2, 26));
        // One block off, like a click on a slope.
        facility().tablets().drive(player, Optional.of(car.getUUID()), goal.getX(), Optional.of(goal.getY() + 1), goal.getZ(), 0, false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!facility().chauffeur().isUnderWay(car.getUUID()), facility().chauffeur().describe(car.getUUID())))
                .thenExecute(() -> {
                    Vec3 at = helper.relativeVec(car.position());
                    helper.assertTrue(at.distanceTo(new Vec3(28.5, 2, 26.5)) < 1.5, "stands at " + at);
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** One car alone also parks the way somebody wants, and the convoy of a person is saved. */
    @GameTest(template = "hall", batch = "convoy_saved", timeoutTicks = 3000, skyAccess = true)
    public static void singleCarParksTheRightWayRound(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        VehicleEntity car = VehicleGameTests.car(helper, ModEntities.MONARCH_ELECTRIC.get(), new BlockPos(8, 2, 8));
        BlockPos goal = helper.absolutePos(new BlockPos(26, 2, 26));
        facility().convoys().arrange(player.getUUID(), List.of(car.getUUID()));
        var registries = helper.getLevel().registryAccess();
        FacilityData loaded = FacilityData.load(facility().data().save(new CompoundTag(), registries), registries);
        helper.assertTrue(loaded.convoy(player.getUUID()).members().equals(List.of(car.getUUID())), "not saved");
        facility().tablets().drive(player, Optional.of(car.getUUID()), goal.getX(), goal.getZ(), 270, false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!facility().chauffeur().isUnderWay(car.getUUID()), facility().chauffeur().describe(car.getUUID())))
                .thenExecute(() -> {
                    Vec3 at = helper.relativeVec(car.position());
                    helper.assertTrue(at.distanceTo(new Vec3(26.5, 2, 26.5)) < 1 && Math.abs(Mth.wrapDegrees(car.getYRot() - 270)) < 2, "stands at " + at + " and looks to " + car.getYRot());
                    finish(helper, player);
                })
                .thenSucceed();
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        facility().convoys().stop(player.getUUID());
        VehicleGameTests.leave(helper, player);
        BatchCleanup.reset(helper.getLevel());
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private ConvoyGameTests() {}
}
