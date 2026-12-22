package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.access.KeycardItem;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.AlarmBlock;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.ControlPanelBlock;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Doors and elevators, built the way people build them and used by people, robots and dinosaurs. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class InfrastructureGameTests {
    private static final String DOORS = "doors";
    private static final String ELEVATORS = "elevators";
    /** The lower landing of the test elevator is the floor of the room. */
    private static final int LOW = 1;
    private static final int HIGH = 6;

    // --- Doors ---

    @GameTest(template = "empty", batch = DOORS, timeoutTicks = 400)
    public static void doorIsBuiltByMarkingTwoCorners(GameTestHelper helper) {
        fill(helper, new BlockPos(6, 2, 8), new BlockPos(8, 4, 8), ModBlocks.SECURITY_DOOR.get());
        ServerPlayer builder = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, builder, 1, 1);
        ItemStack tool = ModItems.BUILDER_TOOL.toStack();
        useTool(helper, builder, tool, new BlockPos(6, 2, 8));
        helper.assertTrue(tool.has(ModItems.MARKED.get()), "not marked");
        useTool(helper, builder, tool, new BlockPos(8, 4, 8));
        DoorRecord door = door(helper, new BlockPos(7, 3, 8));
        helper.assertTrue(door.width() == 3 && door.area().sizeY() == 3, "size " + door);
        helper.assertTrue(!tool.has(ModItems.MARKED.get()), "the mark stayed");

        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> assertPhase(helper, new BlockPos(7, 3, 8), DoorPhase.CLOSED))
                .thenExecute(() -> PlayerGameTests.stand(helper, builder, 7, 6))
                .thenWaitUntil(() -> assertPhase(helper, new BlockPos(8, 4, 8), DoorPhase.OPEN))
                .thenExecute(() -> PlayerGameTests.stand(helper, builder, 7, 8))
                .thenIdle(80)
                .thenExecute(() -> assertPhase(helper, new BlockPos(7, 3, 8), DoorPhase.OPEN)) // Never closes on anyone.
                .thenExecute(() -> PlayerGameTests.stand(helper, builder, 1, 1))
                .thenWaitUntil(() -> assertPhase(helper, new BlockPos(6, 2, 8), DoorPhase.CLOSED))
                .thenExecute(() -> {
                    helper.destroyBlock(new BlockPos(6, 4, 8));
                    helper.assertTrue(facility().doors().at(helper.getLevel(), helper.absolutePos(new BlockPos(7, 3, 8))).isEmpty(), "a broken door is still a door");
                    assertPhase(helper, new BlockPos(7, 3, 8), DoorPhase.LOOSE);
                    PlayerGameTests.leave(helper, builder);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = DOORS)
    public static void badDoorsAreRefusedWithAReason(GameTestHelper helper) {
        fill(helper, new BlockPos(2, 2, 2), new BlockPos(4, 3, 2), ModBlocks.SECURITY_DOOR.get());
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);
        assertConnect(helper, new BlockPos(2, 2, 2), new BlockPos(4, 3, 2), "gaps");
        fill(helper, new BlockPos(2, 2, 6), new BlockPos(3, 3, 7), ModBlocks.SECURITY_DOOR.get());
        assertConnect(helper, new BlockPos(2, 2, 6), new BlockPos(3, 3, 7), "not_flat");
        fill(helper, new BlockPos(2, 2, 10), new BlockPos(12, 2, 10), ModBlocks.SECURITY_DOOR.get());
        assertConnect(helper, new BlockPos(2, 2, 10), new BlockPos(12, 2, 10), "too_large");
        fill(helper, new BlockPos(2, 2, 12), new BlockPos(3, 3, 12), ModBlocks.SECURITY_DOOR.get());
        assertConnect(helper, new BlockPos(2, 2, 12), new BlockPos(3, 3, 12), "connected_door");
        assertConnect(helper, new BlockPos(2, 2, 12), new BlockPos(3, 3, 12), "same_door");
        assertConnect(helper, new BlockPos(8, 1, 8), new BlockPos(9, 1, 9), "nothing_there");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = DOORS, timeoutTicks = 400)
    public static void strangersNeedAKeycard(GameTestHelper helper) {
        BlockPos at = new BlockPos(7, 2, 8);
        buildDoor(helper, at, at.offset(1, 1, 0));
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        PlayerGameTests.stand(helper, stranger, 7, 6);
        ItemStack card = ModItems.KEYCARD.toStack();
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    assertPhase(helper, at, DoorPhase.CLOSED);
                    stranger.setItemInHand(InteractionHand.MAIN_HAND, card);
                    card.use(helper.getLevel(), stranger, InteractionHand.MAIN_HAND);
                    helper.assertTrue(KeycardItem.level(card) == AccessLevel.NONE, "anyone can program a card");
                    card.set(ModItems.CARD_LEVEL.get(), AccessLevel.STAFF);
                })
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(() -> {
                    helper.assertTrue(facility().accessOf(stranger) == AccessLevel.NONE, "a card gives access to the tablet");
                    PlayerGameTests.leave(helper, stranger);
                })
                .thenSucceed();
    }

    /** Closed off by a wall, so the only way leads through the door. */
    @GameTest(template = "empty", batch = DOORS, timeoutTicks = 700)
    public static void robotWalksThroughADoorButNotALockedOne(GameTestHelper helper) {
        BlockPos at = new BlockPos(7, 2, 8);
        wall(helper, 8);
        fill(helper, at, at.offset(1, 2, 0), ModBlocks.SECURITY_DOOR.get());
        assertConnect(helper, at, at.offset(1, 2, 0), "connected_door");
        UUID door = door(helper, at).id();
        facility().doors().setMode(door, DoorMode.LOCKED);
        SecurityRobot brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(3, 2, 3));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> brad.patrol(List.of(helper.absolutePos(new BlockPos(12, 2, 13)), helper.absolutePos(new BlockPos(3, 2, 13)))))
                .thenIdle(120)
                .thenExecute(() -> {
                    helper.assertTrue(brad.getZ() < helper.absolutePos(at).getZ(), "walked through a locked door");
                    facility().doors().setMode(door, DoorMode.AUTOMATIC);
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.getZ() > helper.absolutePos(at).getZ() + 2, "still in front of the door"))
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.CLOSED))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = DOORS, timeoutTicks = 900)
    public static void airlockNeverOpensBothDoors(GameTestHelper helper) {
        BlockPos first = new BlockPos(7, 2, 5);
        BlockPos second = new BlockPos(7, 2, 9);
        buildDoor(helper, first, first.offset(1, 1, 0));
        buildDoor(helper, second, second.offset(1, 1, 0));
        assertConnect(helper, first, second, "connected_airlock");
        UUID a = door(helper, first).id();
        UUID b = door(helper, second).id();
        boolean[] both = new boolean[1];
        helper.onEachTick(() -> both[0] |= facility().doors().isPassable(a) && facility().doors().isPassable(b));
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 7, 3);
        helper.startSequence()
                .thenWaitUntil(() -> assertPhase(helper, first, DoorPhase.OPEN))
                .thenExecute(() -> PlayerGameTests.stand(helper, staff, 7, 8)) // Inside, closer to the second door.
                .thenWaitUntil(() -> assertPhase(helper, second, DoorPhase.OPEN))
                .thenExecute(() -> assertPhase(helper, first, DoorPhase.CLOSED))
                .thenExecute(() -> facility().doors().setMode(a, DoorMode.OPEN))
                .thenIdle(80)
                .thenExecute(() -> {
                    helper.assertTrue(!both[0], "both doors were open");
                    PlayerGameTests.leave(helper, staff);
                })
                .thenSucceed();
    }

    /** A loose raptor stands behind the door and somebody comes. The door must not let it out. */
    @GameTest(template = "empty", batch = DOORS, timeoutTicks = 400)
    public static void doorStaysShutWhileADinosaurIsClose(GameTestHelper helper) {
        BlockPos at = new BlockPos(7, 2, 8);
        buildDoor(helper, at, at.offset(1, 1, 0));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(7, 2, 10));
        raptor.setNoAi(true);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 7, 6);
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    assertPhase(helper, at, DoorPhase.CLOSED);
                    helper.assertTrue(facility().doors().press(staff, door(helper, at).id()).equals("opening"), "the panel has to work anyway");
                })
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(raptor::discard)
                .thenExecute(() -> PlayerGameTests.leave(helper, staff))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = DOORS, timeoutTicks = 900)
    public static void gateOpensForAControlledDinosaur(GameTestHelper helper) {
        wall(helper, 8);
        BlockPos at = new BlockPos(5, 2, 8);
        fill(helper, at, at.offset(4, 4, 0), ModBlocks.CONTAINMENT_GATE.get());
        assertConnect(helper, at, at.offset(4, 4, 0), "connected_door");
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(7, 2, 3));
        facility().mindControl().implant(raptor, true);
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> {
                    assertPhase(helper, at, DoorPhase.CLOSED);
                    Vec3 to = helper.absoluteVec(new Vec3(7.5, 2, 13.5));
                    facility().mindControl().move(raptor.getUUID(), new FacilityPos(
                            helper.getLevel().dimension().location().toString(), to.x, to.y, to.z));
                })
                .thenWaitUntil(() -> helper.assertTrue(raptor.getZ() > helper.absolutePos(at).getZ() + 2, "the raptor is still in front of the gate"))
                .thenExecute(() -> {
                    facility().unregister(raptor.getUUID());
                    raptor.discard();
                })
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.CLOSED))
                .thenSucceed();
    }

    /** Alone in its batch, because a lockdown reaches every door. */
    @GameTest(template = "empty", batch = "lockdown", timeoutTicks = 600)
    public static void lockdownClosesEverythingToStaff(GameTestHelper helper) {
        BlockPos at = new BlockPos(7, 2, 8);
        buildDoor(helper, at, at.offset(1, 1, 0));
        facility().doors().setMode(door(helper, at).id(), DoorMode.OPEN);
        helper.setBlock(new BlockPos(3, 3, 3), Blocks.STONE);
        BlockPos button = new BlockPos(3, 3, 4);
        BlockPos panel = new BlockPos(9, 3, 9);
        helper.setBlock(button, ModBlocks.EMERGENCY_BUTTON.get().defaultBlockState().setValue(AlarmBlock.FACING, Direction.SOUTH));
        helper.setBlock(panel, ModBlocks.CONTROL_PANEL.get());
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 1, 1);
        helper.startSequence()
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(() -> helper.useBlock(button, staff))
                .thenExecute(() -> helper.assertTrue(facility().data().lockdown(), "no lockdown"))
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.CLOSED))
                .thenExecute(() -> PlayerGameTests.stand(helper, staff, 7, 6))
                .thenIdle(60)
                .thenExecute(() -> {
                    assertPhase(helper, at, DoorPhase.CLOSED);
                    helper.assertBlockProperty(button, AlarmBlock.LIT, true);
                    helper.assertBlockProperty(panel, ControlPanelBlock.SCREEN, ControlPanelBlock.Screen.LOCKED);
                    helper.assertTrue(facility().doors().press(staff, door(helper, at).id()).equals("denied"), "staff may pass");
                    facility().requestLockdown(staff, false);
                    helper.assertTrue(facility().data().lockdown(), "staff ended the lockdown");
                    facility().setAccess(staff.getUUID(), "Tester", AccessLevel.SECURITY);
                })
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(() -> facility().tablets().perform(staff, TabletAction.LOCKDOWN, UUID.randomUUID()))
                .thenExecute(() -> helper.assertTrue(!facility().data().lockdown(), "security could not end it"))
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertBlockProperty(button, AlarmBlock.LIT, false);
                    PlayerGameTests.leave(helper, staff);
                })
                .thenSucceed();
    }

    // --- Elevators ---

    @GameTest(template = "empty", batch = ELEVATORS, skyAccess = true, timeoutTicks = 900)
    public static void elevatorCarriesItsBlocksAndPassengersBothWays(GameTestHelper helper) {
        UUID id = buildElevator(helper, true);
        Mob cow = (Mob) helper.spawn(EntityType.COW, new BlockPos(6, 2, 6));
        cow.goalSelector.removeAllGoals(goal -> true); // The car has open sides, and it might walk out before the ride.
        double[] fastest = new double[1];
        double[] last = {cow.getY()};
        helper.onEachTick(() -> {
            fastest[0] = Math.max(fastest[0], Math.abs(cow.getY() - last[0]));
            last[0] = cow.getY();
        });
        int up = helper.absolutePos(new BlockPos(0, HIGH, 0)).getY();
        int down = helper.absolutePos(new BlockPos(0, LOW, 0)).getY();
        helper.assertTrue(!facility().elevators().call(id, up + 1), "accepted a floor it does not have");
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(facility().elevators().call(id, up), "refused"))
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().elevator(id).orElseThrow().moving().isPresent(), "does not leave"))
                .thenIdle(8)
                .thenExecute(() -> {
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(6, LOW, 6));
                    helper.assertEntityPresent(ModEntities.ELEVATOR_CAR.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().isReady(id, up), "not at the top"))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.ELEVATOR_PLATFORM.get(), new BlockPos(6, HIGH, 6));
                    helper.assertBlockPresent(Blocks.GLASS, new BlockPos(5, HIGH + 2, 5));
                    helper.assertTrue(Math.abs(cow.getY() - up - 1) < 0.1, "the cow is at %.2f, the floor at %d".formatted(cow.getY(), up + 1));
                    helper.assertTrue(cow.getHealth() == cow.getMaxHealth(), "the cow was hurt");
                    helper.assertTrue(fastest[0] < 0.3, "it moved %.2f blocks in one tick".formatted(fastest[0]));
                    helper.assertEntityNotPresent(ModEntities.ELEVATOR_CAR.get());
                    facility().elevators().call(id, down);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().isReady(id, down), "not back"))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.ELEVATOR_PLATFORM.get(), new BlockPos(6, LOW, 6));
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(6, HIGH, 6));
                    helper.assertTrue(Math.abs(cow.getY() - down - 1) < 0.1, "the cow was left behind");
                    helper.assertItemEntityNotPresent(ModItems.ELEVATOR_PLATFORM.get(), new BlockPos(6, LOW + 1, 6), 8);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = ELEVATORS, skyAccess = true, timeoutTicks = 900)
    public static void blockedShaftTurnsTheCarBack(GameTestHelper helper) {
        UUID id = buildElevator(helper, false);
        int up = helper.absolutePos(new BlockPos(0, HIGH, 0)).getY();
        int down = helper.absolutePos(new BlockPos(0, LOW, 0)).getY();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> facility().elevators().call(id, up))
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().elevator(id).orElseThrow().moving().isPresent(), "does not leave"))
                .thenExecute(() -> helper.setBlock(new BlockPos(6, HIGH, 6), Blocks.STONE))
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().isReady(id, down), "not back"))
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.ELEVATOR_PLATFORM.get(), new BlockPos(6, LOW, 6));
                    helper.assertBlockPresent(Blocks.STONE, new BlockPos(6, HIGH, 6));
                })
                .thenSucceed();
    }

    /** The upper floor can only be reached by elevator, and nobody tells the robot to use it. */
    @GameTest(template = "empty", batch = "elevator_brad", skyAccess = true, timeoutTicks = 2400)
    public static void bradTakesTheElevatorByItself(GameTestHelper helper) {
        rides(helper, ModEntities.BRAD.get());
    }

    @GameTest(template = "empty", batch = "elevator_brad_x", skyAccess = true, timeoutTicks = 2400)
    public static void bradXTakesTheElevatorByItself(GameTestHelper helper) {
        rides(helper, ModEntities.BRAD_X.get());
    }

    private static void rides(GameTestHelper helper, EntityType<? extends SecurityRobot> type) {
        buildElevator(helper, false);
        fill(helper, new BlockPos(8, HIGH, 3), new BlockPos(14, HIGH, 9), Blocks.STONE);
        helper.setBlock(new BlockPos(9, HIGH, 6), ModBlocks.FLOOR_MARKER.get());
        SecurityRobot robot = helper.spawn(type, new BlockPos(12, 2, 13));
        BlockPos upstairs = new BlockPos(12, HIGH + 1, 5);
        BlockPos downstairs = new BlockPos(3, 2, 13);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> robot.patrol(List.of(helper.absolutePos(upstairs), helper.absolutePos(downstairs))))
                .thenWaitUntil(() -> assertNear(helper, robot, upstairs))
                .thenWaitUntil(() -> assertNear(helper, robot, downstairs))
                .thenExecute(() -> helper.assertTrue(robot.getHealth() == robot.getMaxHealth(), "it fell"))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = ELEVATORS, skyAccess = true, timeoutTicks = 1200)
    public static void landingDoorOnlyOpensForTheCar(GameTestHelper helper) {
        UUID id = buildElevator(helper, false);
        BlockPos door = new BlockPos(8, 2, 5);
        fill(helper, door, door.offset(0, 2, 2), ModBlocks.SECURITY_DOOR.get());
        assertConnect(helper, door, door.offset(0, 2, 2), "connected_door");
        int up = helper.absolutePos(new BlockPos(0, HIGH, 0)).getY();
        int down = helper.absolutePos(new BlockPos(0, LOW, 0)).getY();
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 11, 6);
        helper.startSequence()
                .thenWaitUntil(() -> assertPhase(helper, door, DoorPhase.OPEN))
                .thenExecute(() -> facility().elevators().call(id, up))
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().isReady(id, up), "not at the top"))
                .thenExecute(() -> assertPhase(helper, door, DoorPhase.CLOSED)) // Though somebody stands in front of it.
                .thenExecute(() -> facility().elevators().choose(staff, id, down))
                .thenWaitUntil(() -> assertPhase(helper, door, DoorPhase.OPEN))
                .thenExecute(() -> helper.assertTrue(facility().elevators().isReady(id, down), "opened to an empty shaft"))
                .thenExecute(() -> PlayerGameTests.leave(helper, staff))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "large_elevator", skyAccess = true, timeoutTicks = 900)
    public static void industrialElevatorLiftsATriceratops(GameTestHelper helper) {
        fill(helper, new BlockPos(2, LOW, 2), new BlockPos(10, LOW, 10), ModBlocks.ELEVATOR_PLATFORM.get());
        helper.setBlock(new BlockPos(12, LOW, 6), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(12, HIGH, 6), ModBlocks.FLOOR_MARKER.get());
        assertConnect(helper, new BlockPos(2, LOW, 2), new BlockPos(10, LOW, 10), "connected_elevator");
        UUID id = elevator(helper, new BlockPos(5, LOW, 5)).id();
        Mob trike = dinosaur(helper, "triceratops", new BlockPos(6, 2, 6));
        int up = helper.absolutePos(new BlockPos(0, HIGH, 0)).getY();
        StringBuilder path = new StringBuilder();
        helper.onEachTick(() -> {
            if (facility().elevators().isReady(id, up)) {
                Vec3 at = helper.relativeVec(trike.position());
                path.append(" %.1f/%.2f/%.1f%s".formatted(at.x, trike.getY() - up - 1, at.z, trike.onGround() ? "" : "*"));
            }
        });
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> facility().elevators().call(id, up))
                .thenWaitUntil(() -> helper.assertTrue(facility().elevators().isReady(id, up), "not at the top"))
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(Math.abs(trike.getY() - up - 1) < 0.2, "%.1f wide, x/above the floor/z:%s".formatted(trike.getBbWidth(), path));
                    trike.discard();
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = ELEVATORS, skyAccess = true)
    public static void movingCarAndInfrastructureAreSaved(GameTestHelper helper) {
        UUID id = buildElevator(helper, true);
        buildDoor(helper, new BlockPos(2, 2, 13), new BlockPos(3, 3, 13));
        ElevatorRecord elevator = facility().elevators().elevator(id).orElseThrow();
        ElevatorCarEntity car = ElevatorCarEntity.of(helper.getLevel(), elevator, elevator.y() + 5);
        ElevatorCarEntity loadedCar = ModEntities.ELEVATOR_CAR.get().create(helper.getLevel());
        loadedCar.load(car.saveWithoutId(new CompoundTag()));
        helper.assertTrue(Arrays.equals(car.blocks().states(), loadedCar.blocks().states()), "blocks were lost");
        helper.assertTrue(car.getBoundingBox().equals(loadedCar.getBoundingBox()), "the car changed its shape");

        var registries = helper.getLevel().registryAccess();
        FacilityData loaded = FacilityData.load(facility().data().save(new CompoundTag(), registries), registries);
        helper.assertTrue(List.copyOf(facility().data().doors()).equals(List.copyOf(loaded.doors())), "doors changed");
        helper.assertTrue(List.copyOf(facility().data().elevators()).equals(List.copyOf(loaded.elevators())), "elevators changed");
        helper.succeed();
    }

    // --- Building ---

    /** Three by three blocks in the middle of the room, with a stop at the floor and one above. */
    private static UUID buildElevator(GameTestHelper helper, boolean cabin) {
        BlockPos from = new BlockPos(5, LOW, 5);
        BlockPos to = new BlockPos(7, LOW + (cabin ? 3 : 0), 7);
        fill(helper, from, to.atY(LOW), ModBlocks.ELEVATOR_PLATFORM.get());
        if (cabin) {
            fill(helper, new BlockPos(5, LOW + 1, 5), new BlockPos(7, LOW + 2, 5), Blocks.GLASS);
            fill(helper, new BlockPos(5, LOW + 3, 5), new BlockPos(7, LOW + 3, 7), Blocks.STONE);
        }
        helper.setBlock(new BlockPos(9, LOW, 6), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(9, HIGH, 6), ModBlocks.FLOOR_MARKER.get());
        assertConnect(helper, from, to, "connected_elevator");
        ElevatorRecord elevator = elevator(helper, from);
        helper.assertTrue(facility().elevators().floors(elevator).size() == 2, facility().elevators().floors(elevator).size() + " floors");
        return elevator.id();
    }

    private static void buildDoor(GameTestHelper helper, BlockPos from, BlockPos to) {
        fill(helper, from, to, ModBlocks.SECURITY_DOOR.get());
        assertConnect(helper, from, to, "connected_door");
    }

    /** From side to side, four blocks high. */
    private static void wall(GameTestHelper helper, int z) {
        fill(helper, new BlockPos(0, 2, z), new BlockPos(15, 7, z), Blocks.STONE);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static void assertConnect(GameTestHelper helper, BlockPos from, BlockPos to, String expected) {
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
        helper.assertTrue(result.equals(expected), "expected " + expected + " but got " + result);
    }

    private static void useTool(GameTestHelper helper, ServerPlayer player, ItemStack tool, BlockPos on) {
        BlockPos at = helper.absolutePos(on);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        tool.onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false)));
    }

    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static DoorRecord door(GameTestHelper helper, BlockPos at) {
        return facility().doors().at(helper.getLevel(), helper.absolutePos(at)).orElseThrow();
    }

    private static ElevatorRecord elevator(GameTestHelper helper, BlockPos at) {
        return facility().elevators().at(helper.getLevel(), helper.absolutePos(at)).orElseThrow();
    }

    private static void assertPhase(GameTestHelper helper, BlockPos at, DoorPhase phase) {
        helper.assertBlockProperty(at, DoorBlock.PHASE, phase);
    }

    private static void assertNear(GameTestHelper helper, SecurityRobot robot, BlockPos where) {
        Vec3 at = robot.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)));
        double distance = at.distanceTo(Vec3.atBottomCenterOf(where));
        helper.assertTrue(distance < 2, "%.1f blocks from its goal, at %s".formatted(distance, at));
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private InfrastructureGameTests() {}
}
