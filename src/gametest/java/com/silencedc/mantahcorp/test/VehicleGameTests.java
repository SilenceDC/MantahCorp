package com.silencedc.mantahcorp.test;

import java.util.UUID;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerLevel;
import com.mojang.authlib.GameProfile;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Chauffeur;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Cars: getting in and out, painting, packing, and above all driving by themselves. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VehicleGameTests {
    /** From the item to the car and back, with its color, and everything the tablet knows about it. */
    @GameTest(template = "empty", batch = "car_use", timeoutTicks = 400)
    public static void carIsPlacedPaintedUsedAndPacked(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        ServerPlayer driver = rider(helper, AccessLevel.STAFF);
        ServerPlayer guest = rider(helper, AccessLevel.NONE);
        for (VehicleModel model : VehicleModel.values()) {
            ItemStack item = new ItemStack(ModItems.vehicle(model));
            driver.setItemInHand(InteractionHand.MAIN_HAND, item);
            BlockPos floor = helper.absolutePos(new BlockPos(8, 1, 8));
            boolean floats = model.medium() != VehicleModel.Medium.LAND;
            if (floats) {
                // A boat is put on the water one looks at, and not on the ground.
                BlockPos.betweenClosed(3, 2, 3, 13, 4, 13).forEach(pos -> helper.setBlock(pos, pos.getX() == 3 || pos.getZ() == 3 || pos.getX() == 13 || pos.getZ() == 13 ? Blocks.STONE : Blocks.WATER));
                Vec3 above = helper.absoluteVec(new Vec3(8.5, 6, 8.5));
                driver.moveTo(above.x, above.y, above.z, 0, 90);
                item.useOn(new UseOnContext(driver, InteractionHand.MAIN_HAND, new BlockHitResult(floor.getCenter(), Direction.UP, floor, false)));
                helper.assertFalse(driver.getMainHandItem().isEmpty(), "placed on the ground under the water");
                item.use(helper.getLevel(), driver, InteractionHand.MAIN_HAND);
            } else {
                item.useOn(new UseOnContext(driver, InteractionHand.MAIN_HAND, new BlockHitResult(floor.getCenter(), Direction.UP, floor, false)));
            }
            VehicleEntity car = only(helper);
            helper.assertTrue(car.model() == model && driver.getMainHandItem().isEmpty(), "placed " + car.model() + " instead of " + model);

            driver.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LIME_DYE));
            driver.interactOn(car, InteractionHand.MAIN_HAND);
            helper.assertTrue(car.color() != model.color() && !car.isVehicle(), "not painted");
            driver.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            driver.interactOn(car, InteractionHand.MAIN_HAND);
            guest.interactOn(car, InteractionHand.MAIN_HAND);
            helper.assertTrue(car.getControllingPassenger() == driver && car.getPassengers().size() == 2, "passengers: " + car.getPassengers());
            helper.assertTrue(driver.position().distanceTo(guest.position()) > 0.5, "they sit on each other");

            CompoundTag tag = new CompoundTag();
            car.saveWithoutId(tag);
            VehicleEntity loaded = (VehicleEntity) car.getType().create(helper.getLevel());
            loaded.load(tag);
            helper.assertTrue(loaded.color() == car.color(), "it forgot its color");

            driver.setShiftKeyDown(true);
            driver.attack(car);
            helper.assertTrue(!car.isRemoved(), "packed with people in it");
            driver.stopRiding();
            guest.stopRiding();
            driver.setShiftKeyDown(false);
            driver.attack(car);
            helper.assertTrue(!car.isRemoved(), "packed by accident");
            facility().chauffeur().seen(car);
            helper.assertTrue(facility().data().vehicle(car.getUUID()) != null, "not on the list");
            driver.setShiftKeyDown(true);
            driver.attack(car);
            driver.setShiftKeyDown(false);
            helper.assertTrue(car.isRemoved() && facility().data().vehicle(car.getUUID()) == null, "not packed");
            List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, around(helper));
            helper.assertTrue(dropped.size() == 1 && dropped.getFirst().getItem().is(ModItems.vehicle(model)), "dropped " + dropped);
            dropped.forEach(ItemEntity::discard);
        }
        BlockPos.betweenClosed(3, 2, 3, 13, 4, 13).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        leave(helper, driver);
        leave(helper, guest);
        BatchCleanup.reset(helper.getLevel());
        helper.succeed();
    }

    /** Around a wall, with the driver in it, who may take over at any time. */
    @GameTest(template = "hall", batch = "car_wall", timeoutTicks = 2400, skyAccess = true)
    public static void carDrivesAroundAWallAndItsDriverTakesOver(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        fill(helper, new BlockPos(0, 2, 18), new BlockPos(28, 5, 19), Blocks.STONE);
        VehicleEntity car = car(helper, ModEntities.MONARCH.get(), new BlockPos(8, 2, 8));
        ServerPlayer driver = rider(helper, AccessLevel.STAFF);
        driver.startRiding(car, true);
        BlockPos to = new BlockPos(8, 2, 31);
        helper.startSequence()
                .thenExecute(() -> go(helper, driver, car, to))
                .thenWaitUntil(() -> arrived(helper, car, to))
                .thenExecute(() -> {
                    helper.assertTrue(driver.getVehicle() == car, "it lost its driver");
                    go(helper, driver, car, new BlockPos(8, 2, 8));
                })
                .thenWaitUntil(() -> helper.assertTrue(car.speed() > 0.2, "does not go back"))
                .thenExecute(() -> driver.zza = 1)
                .thenWaitUntil(() -> helper.assertTrue(car.goal().isEmpty() && !facility().chauffeur().isUnderWay(car.getUUID()), "the driver has no say"))
                .thenExecute(() -> finish(helper, driver))
                .thenSucceed();
    }

    /** Empty and called, through a gate that opens for it, and shuts again. */
    @GameTest(template = "hall", batch = "car_gate", timeoutTicks = 2400, skyAccess = true)
    public static void carComesThroughAGateWhenCalled(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        fill(helper, new BlockPos(0, 2, 20), new BlockPos(39, 6, 20), Blocks.STONE);
        BlockPos gate = new BlockPos(17, 2, 20);
        BlockPos.betweenClosed(gate, gate.offset(4, 3, 0)).forEach(pos -> helper.setBlock(pos.immutable(), (Block) ModBlocks.CONTAINMENT_GATE.get()));
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(gate), helper.absolutePos(gate.offset(4, 3, 0)));
        helper.assertTrue(result.equals("connected_door"), "got " + result);
        VehicleEntity car = car(helper, ModEntities.RANGER.get(), new BlockPos(6, 2, 8));
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, player, 30, 33);
        helper.startSequence()
                .thenExecute(() -> facility().tablets().perform(player, TabletAction.VEHICLE_COME, car.getUUID()))
                .thenWaitUntil(() -> arrived(helper, car, new BlockPos(30, 2, 33)))
                .thenWaitUntil(() -> helper.assertTrue(facility().doors().all().stream().noneMatch(door -> facility().doors().isOpen(door.id())), "the gate stays open"))
                .thenExecute(() -> finish(helper, player))
                .thenSucceed();
    }

    /** Up to another floor. It has to call the car, drive in, and out again. */
    @GameTest(template = "hall", batch = "car_elevator", timeoutTicks = 4000, skyAccess = true)
    public static void carTakesTheElevator(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        int low = 1;
        int high = 8;
        fill(helper, new BlockPos(13, high, 0), new BlockPos(39, high, 39), Blocks.STONE);
        fill(helper, new BlockPos(2, low, 12), new BlockPos(12, low, 22), ModBlocks.ELEVATOR_PLATFORM.get());
        helper.setBlock(new BlockPos(13, low, 17), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(13, high, 17), ModBlocks.FLOOR_MARKER.get());
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(new BlockPos(2, low, 12)), helper.absolutePos(new BlockPos(12, low, 22)));
        helper.assertTrue(result.equals("connected_elevator"), "got " + result);
        VehicleEntity car = car(helper, ModEntities.TRAIL_RUNNER.get(), new BlockPos(30, 2, 30));
        ServerPlayer driver = rider(helper, AccessLevel.STAFF);
        driver.startRiding(car, true);
        BlockPos up = new BlockPos(30, high + 1, 30);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> go(helper, driver, car, up))
                .thenWaitUntil(() -> arrived(helper, car, up))
                .thenExecute(() -> go(helper, driver, car, new BlockPos(30, 2, 10)))
                .thenWaitUntil(() -> arrived(helper, car, new BlockPos(30, 2, 10)))
                .thenExecute(() -> finish(helper, driver))
                .thenSucceed();
    }

    /** It takes the bridge and stays dry. */
    @GameTest(template = "hall", batch = "car_water", timeoutTicks = 2400, skyAccess = true)
    public static void carsTakeTheBridge(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(39, 5, 39))) {
            boolean wet = pos.getZ() >= 14 && pos.getZ() <= 24 && pos.getY() > 2 && pos.getX() < 31;
            helper.getLevel().setBlock(helper.absolutePos(pos), wet ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        VehicleEntity car = car(helper, ModEntities.SAFARI_TOURER.get(), new BlockPos(8, 6, 8));
        ServerPlayer driver = rider(helper, AccessLevel.STAFF);
        driver.startRiding(car, true);
        BlockPos to = new BlockPos(8, 6, 32);
        helper.onEachTick(() -> helper.assertTrue(!car.isInWater(), "it is in the water at " + helper.relativeVec(car.position())));
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> go(helper, driver, car, to))
                .thenWaitUntil(() -> arrived(helper, car, to))
                .thenExecute(() -> finish(helper, driver))
                .thenSucceed();
    }

    /** Up and down steps of one block, on tracks and on wheels. */
    @GameTest(template = "hall", batch = "car_steps", timeoutTicks = 2400, skyAccess = true)
    public static void carsClimbHills(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        for (int i = 0; i < 4; i++) {
            fill(helper, new BlockPos(0, 2 + i, 12 + 2 * i), new BlockPos(39, 2 + i, 28 - 2 * i), i == 3 ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK);
        }
        List<VehicleEntity> cars = List.of(car(helper, ModEntities.POLAR_CRAWLER.get(), new BlockPos(6, 2, 6)), car(helper, ModEntities.SNOWMOBILE.get(), new BlockPos(16, 2, 6)), car(helper, ModEntities.SOVEREIGN.get(), new BlockPos(28, 2, 6)));
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        int[] x = {6, 16, 28};
        helper.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < 3; i++) {
                        go(helper, player, cars.get(i), new BlockPos(x[i], 2, 34));
                    }
                })
                .thenWaitUntil(() -> {
                    for (int i = 0; i < 3; i++) {
                        arrived(helper, cars.get(i), new BlockPos(x[i], 2, 34));
                    }
                })
                .thenExecute(() -> finish(helper, player))
                .thenSucceed();
    }

    /** To a place on the map that nobody has loaded, much too far away to plan the whole way at once. */
    @GameTest(template = "field", batch = "car_far", timeoutTicks = 24000, skyAccess = true)
    public static void carDrivesFarOutIntoTheWild(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BatchCleanup.letLandLoad(helper);
        // The test land has an invisible wall around it.
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(20, 0, 80), new BlockPos(60, 8, 84))) {
            helper.setBlock(pos.immutable(), pos.getY() == 0 && pos.getZ() < 82 ? Blocks.STONE : Blocks.AIR);
        }
        VehicleEntity car = car(helper, ModEntities.MONARCH_ELECTRIC.get(), new BlockPos(40, 2, 50));
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        BlockPos far = helper.absolutePos(new BlockPos(70, 2, 480));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    facility().chauffeur().seen(car);
                    helper.assertTrue(!helper.getLevel().isLoaded(far), "it is not far away at all");
                    facility().tablets().drive(player, java.util.Optional.of(car.getUUID()), far.getX(), far.getZ(), -1, false);
                    helper.assertTrue(facility().chauffeur().isUnderWay(car.getUUID()), "refused");
                })
                .thenWaitUntil(() -> {
                    VehicleRecord record = facility().data().vehicle(car.getUUID());
                    helper.assertTrue(!facility().chauffeur().isUnderWay(car.getUUID()) && Math.hypot(record.position().x() - far.getX(), record.position().z() - far.getZ()) < 8,
                            "at %s %s".formatted(helper.relativeVec(new Vec3(record.position().x(), record.position().y(), record.position().z())), facility().chauffeur().describe(car.getUUID())));
                })
                .thenExecute(() -> {
                    facility().chauffeur().live(facility().data().vehicle(car.getUUID())).ifPresent(VehicleEntity::discard);
                    finish(helper, player);
                })
                .thenSucceed();
    }

    /** Behind walls there is no way, and it says so instead of driving around for ever. */
    @GameTest(template = "hall", batch = "car_no_way", timeoutTicks = 3000, skyAccess = true)
    public static void carGivesUpWhenThereIsNoWay(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        fill(helper, new BlockPos(20, 2, 20), new BlockPos(38, 6, 38), Blocks.STONE);
        fill(helper, new BlockPos(21, 2, 21), new BlockPos(37, 6, 37), Blocks.AIR);
        VehicleEntity car = car(helper, ModEntities.RANGER.get(), new BlockPos(8, 2, 8));
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        helper.startSequence()
                .thenExecute(() -> go(helper, player, car, new BlockPos(29, 2, 29)))
                .thenIdle(40)
                .thenWaitUntil(() -> helper.assertTrue(!facility().chauffeur().isUnderWay(car.getUUID()) && car.goal().isEmpty(), facility().chauffeur().describe(car.getUUID())))
                .thenExecute(() -> {
                    helper.assertTrue(helper.relativeVec(car.position()).x < 20 || helper.relativeVec(car.position()).z < 20, "it went through the wall");
                    finish(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "car_saved")
    public static void theListOfCarsIsSaved(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        car(helper, ModEntities.SOVEREIGN.get(), new BlockPos(8, 2, 8));
        var registries = helper.getLevel().registryAccess();
        FacilityData loaded = FacilityData.load(facility().data().save(new CompoundTag(), registries), registries);
        helper.assertTrue(!loaded.vehicles().isEmpty() && List.copyOf(facility().data().vehicles()).equals(List.copyOf(loaded.vehicles())), "changed: " + loaded.vehicles());
        BatchCleanup.reset(helper.getLevel());
        helper.succeed();
    }

    // --- Helpers ---

    /** The simulated player of NeoForge never gets into anything. This one does. */
    private static final class Rider extends FakePlayer {
        Rider(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "Driver"));
        }

        @Override
        public boolean startRiding(Entity vehicle, boolean force) {
            if (vehicle instanceof VehicleEntity car && car.getPassengers().size() >= car.model().seats().size()) {
                return false;
            }
            ObfuscationReflectionHelper.setPrivateValue(Entity.class, this, vehicle, "vehicle");
            try {
                ObfuscationReflectionHelper.findMethod(Entity.class, "addPassenger", Entity.class).invoke(vehicle, this);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            vehicle.positionRider(this);
            return true;
        }
    }

    static ServerPlayer rider(GameTestHelper helper, AccessLevel level) {
        ServerPlayer player = new Rider(helper.getLevel());
        facility().setAccess(player.getUUID(), "Driver", level);
        PlayerGameTests.stand(helper, player, 5, 5);
        helper.getLevel().addNewPlayer(player);
        return player;
    }

    static void leave(GameTestHelper helper, ServerPlayer player) {
        player.stopRiding();
        PlayerGameTests.leave(helper, player);
    }

    static VehicleEntity car(GameTestHelper helper, EntityType<VehicleEntity> type, BlockPos at) {
        VehicleEntity car = helper.spawn(type, at);
        facility().chauffeur().seen(car);
        return car;
    }

    static void go(GameTestHelper helper, ServerPlayer player, VehicleEntity car, BlockPos to) {
        Vec3 goal = helper.absoluteVec(Vec3.atBottomCenterOf(to));
        Chauffeur.Answer answer = facility().chauffeur().drive(player, car.getUUID(), goal.x, goal.y, goal.z);
        helper.assertTrue(answer == Chauffeur.Answer.GOING, "answer: " + answer);
    }

    static void arrived(GameTestHelper helper, VehicleEntity car, BlockPos to) {
        Vec3 at = helper.relativeVec(car.position());
        helper.assertTrue(!facility().chauffeur().isUnderWay(car.getUUID()) && at.distanceTo(Vec3.atBottomCenterOf(to)) < 7 && Math.abs(at.y - to.getY()) < 1.2,
                "%s at %s, %s".formatted(car.model(), at, facility().chauffeur().describe(car.getUUID())));
    }

    private static VehicleEntity only(GameTestHelper helper) {
        List<VehicleEntity> cars = helper.getLevel().getEntitiesOfClass(VehicleEntity.class, around(helper), car -> !car.isRemoved());
        helper.assertTrue(cars.size() == 1, cars.size() + " cars");
        return cars.getFirst();
    }

    private static AABB around(GameTestHelper helper) {
        return new AABB(helper.absolutePos(new BlockPos(8, 2, 8))).inflate(8);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        leave(helper, player);
        BatchCleanup.reset(helper.getLevel());
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private VehicleGameTests() {}
}
