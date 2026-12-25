package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.CameraBlock;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.CenterOrder;
import com.silencedc.mantahcorp.center.CenterOrder.Kind;
import com.silencedc.mantahcorp.center.Contact;
import com.silencedc.mantahcorp.center.FeedPicture;
import com.silencedc.mantahcorp.center.IncidentReport;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ScreenBlock;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.center.SpeciesRecord;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.medical.VeterinaryScannerItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.tablet.OverviewBuilder;
import com.silencedc.mantahcorp.tablet.TabletAction;
import io.netty.buffer.Unpooled;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Walls of monitors, consoles, cameras, orders to groups of units, and what is written down. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CenterGameTests {
    // --- Screens ---

    @GameTest(template = "site", batch = "center_screens", timeoutTicks = 400)
    public static void wallsOfMonitorsBecomeOneScreen(GameTestHelper helper) {
        wall(helper, 2, 2, 20, 20);
        wall(helper, 24, 2, 1, 1);
        wall(helper, 28, 2, 5, 3);
        wall(helper, 36, 2, 8, 8);
        wall(helper, 46, 2, 10, 6);
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    expect(helper, 2, 2, 20, 20);
                    expect(helper, 24, 2, 1, 1);
                    expect(helper, 28, 2, 5, 3);
                    expect(helper, 36, 2, 8, 8);
                    expect(helper, 46, 2, 10, 6);
                    helper.assertTrue(screens(helper) == 5, "screens: " + screens(helper));
                    int entities = 0;
                    for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(2, 2, 5), new BlockPos(21, 21, 5))) {
                        entities += helper.getLevel().getBlockEntity(helper.absolutePos(pos)) == null ? 0 : 1;
                    }
                    helper.assertTrue(entities == 1, entities + " block entities for one screen");
                    screen(helper, 28, 2).show(new ScreenState(ScreenState.Page.FLEET, 7, 8, 2, Optional.empty()));
                    helper.setBlock(new BlockPos(30, 4, 5), Blocks.AIR); // The middle of the top row.
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    expect(helper, 28, 2, 5, 2);
                    expect(helper, 28, 4, 2, 1);
                    expect(helper, 31, 4, 2, 1);
                    helper.assertTrue(screens(helper) == 7, "screens after taking one block out: " + screens(helper));
                    wall(helper, 30, 4, 1, 1);
                    helper.setBlock(new BlockPos(2, 2, 5), Blocks.AIR); // The corner that has the block entity.
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    expect(helper, 28, 2, 5, 3);
                    helper.assertTrue(screen(helper, 28, 2).state().page() == ScreenState.Page.FLEET, "forgot what it showed");
                    expect(helper, 2, 3, 20, 19);
                    expect(helper, 3, 2, 19, 1);
                    wall(helper, 2, 2, 20, 20);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    expect(helper, 2, 2, 20, 20);
                    helper.assertTrue(screens(helper) == 5, "screens at the end: " + screens(helper));
                    BlockPos.betweenClosed(new BlockPos(2, 2, 5), new BlockPos(56, 21, 5)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
                })
                .thenIdle(3)
                .thenExecute(() -> helper.assertTrue(screens(helper) == 0, "screens without blocks: " + screens(helper)))
                .thenSucceed();
    }

    /** Wider than a screen can be, and turned in every direction. */
    @GameTest(template = "site", batch = "center_screens", timeoutTicks = 200)
    public static void longWallsAreDividedAndEveryDirectionWorks(GameTestHelper helper) {
        wall(helper, 2, 2, 26, 3);
        int x = 34;
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Direction right = ScreenBlock.right(facing);
            BlockPos corner = new BlockPos(x, 2, 20);
            for (int along = 0; along < 3; along++) {
                for (int up = 0; up < 2; up++) {
                    helper.setBlock(corner.relative(right, along).above(up), monitor(facing));
                }
            }
            x += 8;
        }
        helper.runAfterDelay(3, () -> {
            expect(helper, 2, 2, 20, 3);
            expect(helper, 22, 2, 6, 3);
            for (int i = 0; i < 4; i++) {
                expectAt(helper, new BlockPos(34 + i * 8, 2, 20), 3, 2);
            }
            helper.succeed();
        });
    }

    @GameTest(template = "hall", batch = "center_console", timeoutTicks = 400)
    public static void consoleOperatesItsScreen(GameTestHelper helper) {
        wall(helper, 3, 3, 5, 3);
        wall(helper, 25, 3, 3, 2);
        BlockPos console = new BlockPos(5, 2, 9);
        helper.setBlock(console, ModBlocks.COMMAND_CONSOLE.get());
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        int before = facility().center().operators();
        BlockPos at = helper.absolutePos(console);
        ScreenState cameras = new ScreenState(ScreenState.Page.CAMERAS, 100, -50, 2, Optional.empty());
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    PlayerGameTests.stand(helper, staff, 5, 11);
                    PlayerGameTests.stand(helper, stranger, 6, 11);
                    click(helper, stranger, console);
                    helper.assertTrue(facility().center().operators() == before, "a stranger may use it");
                    click(helper, staff, console);
                    helper.assertTrue(facility().center().operators() == before + 1, "it did not open");
                    facility().center().working(stranger, at, cameras);
                    helper.assertTrue(screen(helper, 3, 3).state().page() == ScreenState.Page.OVERVIEW, "a stranger changed the page");
                    facility().center().working(staff, at, cameras);
                    helper.assertTrue(screen(helper, 3, 3).state().equals(cameras), "the wall shows " + screen(helper, 3, 3).state());
                    facility().center().working(staff, at, new ScreenState(ScreenState.Page.MAP, Double.NaN, 1.0E300, -4, Optional.empty()));
                    ScreenState shown = screen(helper, 3, 3).state();
                    helper.assertTrue(shown.x() == 0 && shown.z() < 1.0E8 && shown.scale() > 0, "nonsense was accepted: " + shown);
                    // By pointing at the wall itself, without a console.
                    BlockPos wall = screen(helper, 3, 3).getBlockPos();
                    facility().center().touch(stranger, wall, new ScreenState(ScreenState.Page.DOMES, 0, 0, 1, Optional.empty()));
                    helper.assertTrue(screen(helper, 3, 3).state().page() == ScreenState.Page.MAP, "a stranger may touch the wall");
                    facility().center().touch(staff, wall, new ScreenState(ScreenState.Page.DOMES, 0, 0, 1, Optional.empty()));
                    helper.assertTrue(screen(helper, 3, 3).state().page() == ScreenState.Page.DOMES, "staff cannot touch the wall");
                    facility().center().touch(staff, wall.above(200), cameras);
                    // Connected to the other one, which is farther away.
                    String result = BuilderToolItem.connect(facility(), helper.getLevel(), at, helper.absolutePos(new BlockPos(26, 4, 5)));
                    helper.assertTrue(result.equals("connected_console"), result);
                    facility().center().working(staff, at, cameras);
                    helper.assertTrue(screen(helper, 25, 3).state().equals(cameras), "not connected to the other screen");
                    PlayerGameTests.stand(helper, staff, 30, 30);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().center().operators() == before, "still at work from far away"))
                .thenExecute(() -> {
                    PlayerGameTests.stand(helper, staff, 5, 11);
                    click(helper, staff, console);
                    helper.assertTrue(facility().center().operators() == before + 1, "it did not open again");
                    helper.setBlock(console, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().center().operators() == before, "still at work without a console"))
                .thenExecute(() -> {
                    PlayerGameTests.leave(helper, staff);
                    PlayerGameTests.leave(helper, stranger);
                })
                .thenSucceed();
    }

    // --- Cameras ---

    @GameTest(template = "hall", batch = "center_camera", timeoutTicks = 600, skyAccess = true)
    public static void cameraHangsTurnsAndSees(GameTestHelper helper) {
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, guard, 38, 38);
        PlayerGameTests.stand(helper, staff, 38, 37);
        helper.setBlock(new BlockPos(20, 6, 3), Blocks.STONE);
        place(helper, guard, new BlockPos(20, 6, 3), Direction.UP);
        helper.assertTrue(helper.getBlockState(new BlockPos(20, 7, 3)).isAir(), "it stands on the floor");
        place(helper, guard, new BlockPos(20, 6, 3), Direction.DOWN);
        helper.assertTrue(helper.getBlockState(new BlockPos(20, 5, 3)).is(ModBlocks.SECURITY_CAMERA.get()), "it does not hang on a ceiling");
        helper.setBlock(new BlockPos(20, 5, 3), Blocks.AIR);
        place(helper, guard, new BlockPos(20, 6, 3), Direction.SOUTH);
        BlockPos at = new BlockPos(20, 6, 4);
        helper.assertTrue(helper.getBlockState(at).is(ModBlocks.SECURITY_CAMERA.get()) && helper.getBlockState(at).getValue(CameraBlock.FACING) == Direction.SOUTH, "not on the wall");
        UUID id = camera(helper, at).id();
        helper.assertTrue(camera(helper, at).yaw() == 0 && camera(helper, at).pitch() == 25, "looks to " + camera(helper, at));
        click(helper, staff, at);
        helper.assertTrue(camera(helper, at).yaw() == 0, "staff without clearance turned it");
        click(helper, guard, at);
        helper.assertTrue(camera(helper, at).yaw() == 15, "not turned: " + camera(helper, at).yaw());
        order(guard, CenterOrder.about(Kind.CAMERA_TURN, List.of(), id, -90, 0));
        order(guard, CenterOrder.about(Kind.CAMERA_TURN, List.of(), id, -90, 0));
        helper.assertTrue(camera(helper, at).yaw() == -80, "turned into its wall: " + camera(helper, at).yaw());
        order(guard, CenterOrder.about(Kind.CAMERA_TURN, List.of(), id, 80, 0));
        order(guard, CenterOrder.name(Kind.CAMERA_NAME, id, "  Gate watch "));
        helper.assertTrue(camera(helper, at).name().equals("Gate watch") && camera(helper, at).yaw() == 0, "now " + camera(helper, at));

        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(20, 2, 14));
        raptor.setNoAi(true);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(22, 2, 16));
        brad.setNoAi(true);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(contact(id, raptor.getUUID()).filter(Contact::alarming).isPresent(), "the raptor is not seen: " + facility().cameras().contacts(id)))
                // It reports for duty in its first tick, which can be just after the camera looked.
                .thenWaitUntil(() -> helper.assertTrue(contact(id, brad.unitId()).isPresent(), "the B.R.A.D. is not seen"))
                .thenExecute(() -> {
                    helper.assertTrue(logged("camera_stranger", "Gate watch") == 1, "alerts: " + logged("camera_stranger", "Gate watch"));
                    BlockPos.betweenClosed(new BlockPos(12, 2, 9), new BlockPos(28, 9, 9)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.STONE));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().cameras().contacts(id).isEmpty(), "sees through a wall"))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(new BlockPos(12, 2, 9), new BlockPos(28, 9, 9)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GLASS));
                    facility().register(raptor, "Blue");
                    order(guard, CenterOrder.about(Kind.CAMERA_ALERT, List.of(), id, 0, 0)); // Now of all.
                })
                .thenWaitUntil(() -> helper.assertTrue(contact(id, raptor.getUUID()).filter(c -> !c.alarming() && c.name().equals("Blue")).isPresent(), "not seen through glass"))
                .thenExecute(() -> {
                    order(guard, CenterOrder.about(Kind.CAMERA_RANGE, List.of(), id, -16, 0));
                    helper.assertTrue(camera(helper, at).range() == 8, "range " + camera(helper, at).range());
                })
                .thenWaitUntil(() -> helper.assertTrue(contact(id, raptor.getUUID()).isEmpty(), "sees farther than it should"))
                .thenExecute(() -> {
                    helper.setBlock(at, Blocks.AIR);
                    helper.assertTrue(facility().data().camera(id) == null, "still in the network");
                    raptor.discard();
                    PlayerGameTests.leave(helper, guard);
                    PlayerGameTests.leave(helper, staff);
                })
                .thenSucceed();
    }

    /** The picture is made of what is really in front of the lens. */
    @GameTest(template = "hall", batch = "center_feed", timeoutTicks = 600, skyAccess = true)
    public static void watchedCameraShowsWhatIsThere(GameTestHelper helper) {
        wall(helper, 3, 3, 5, 3);
        BlockPos console = new BlockPos(5, 2, 9);
        helper.setBlock(console, ModBlocks.COMMAND_CONSOLE.get());
        helper.setBlock(new BlockPos(25, 6, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(25, 6, 4), ModBlocks.SECURITY_CAMERA.get().defaultBlockState().setValue(CameraBlock.FACING, Direction.SOUTH));
        UUID id = camera(helper, new BlockPos(25, 6, 4)).id();
        Mob trike = dinosaur(helper, "triceratops", new BlockPos(25, 2, 14));
        trike.setNoAi(true);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        BlockPos at = helper.absolutePos(console);
        ScreenState watching = new ScreenState(ScreenState.Page.CAMERAS, 0, 0, 1, Optional.of(id));
        boolean[] watch = {true};
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(facility().center().feeds() == 0, "draws pictures nobody watches");
                    PlayerGameTests.stand(helper, guard, 5, 11);
                    click(helper, guard, console);
                    helper.onEachTick(() -> {
                        if (watch[0]) {
                            facility().center().working(guard, at, watching);
                        }
                    });
                })
                .thenWaitUntil(() -> {
                    byte[] dots = facility().center().picture(id).orElse(new byte[0]);
                    int[] middle = {0, 0};
                    int seen = 0;
                    for (int i = 0; i < dots.length; i++) {
                        if (FeedPicture.isDinosaur(dots[i])) {
                            seen++;
                            middle[0] += i % FeedPicture.WIDTH;
                            middle[1] += i / FeedPicture.WIDTH;
                        }
                    }
                    helper.assertTrue(seen > 60, "dots of the triceratops: " + seen + " of " + dots.length);
                    helper.assertTrue(Math.abs(middle[0] / seen - FeedPicture.WIDTH / 2) < 12 && Math.abs(middle[1] / seen - FeedPicture.HEIGHT / 2) < 16,
                            "it is at %d, %d in the picture".formatted(middle[0] / seen, middle[1] / seen));
                })
                .thenExecute(trike::discard)
                .thenWaitUntil(() -> {
                    byte[] dots = facility().center().picture(id).orElse(new byte[0]);
                    int seen = 0;
                    for (byte dot : dots) {
                        seen += FeedPicture.isDinosaur(dot) ? 1 : 0;
                    }
                    helper.assertTrue(seen == 0, "still shows it: " + seen);
                })
                .thenExecute(() -> watch[0] = false)
                .thenWaitUntil(() -> helper.assertTrue(facility().center().feeds() == 0, "still draws pictures"))
                .thenExecute(() -> PlayerGameTests.leave(helper, guard))
                .thenSucceed();
    }

    // --- Fleet ---

    @GameTest(template = "hall", batch = "center_move", timeoutTicks = 1500, skyAccess = true)
    public static void groupGoesToAPlaceAndOnPatrol(GameTestHelper helper) {
        List<SecurityRobot> group = List.of(helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4)), helper.spawn(ModEntities.BRAD.get(), new BlockPos(7, 2, 4)),
                helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(4, 2, 8)), helper.spawn(ModEntities.DRONE.get(), new BlockPos(8, 3, 8)));
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        List<UUID> ids = group.stream().map(SecurityRobot::unitId).toList();
        Vec3 there = helper.absoluteVec(new Vec3(28.5, 2, 28.5));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    order(staff, CenterOrder.places(Kind.PATROL, ids, List.of(helper.absolutePos(new BlockPos(5, 2, 5)), helper.absolutePos(new BlockPos(9, 2, 5)))));
                    helper.assertTrue(group.stream().noneMatch(unit -> unit.order() == UnitOrder.PATROL), "staff without clearance gave orders");
                    order(guard, CenterOrder.places(Kind.MOVE, ids, List.of(helper.absolutePos(new BlockPos(28, 9, 28)))));
                })
                .thenWaitUntil(() -> {
                    for (SecurityRobot unit : group) {
                        helper.assertTrue(unit.position().distanceTo(there) < 7, "%s is %.1f blocks away".formatted(unit.unitType(), unit.position().distanceTo(there)));
                        for (SecurityRobot other : group) {
                            helper.assertTrue(unit == other || unit.position().subtract(other.position()).horizontalDistance() > 1.5, "they stand in each other");
                        }
                    }
                })
                .thenExecute(() -> {
                    order(guard, CenterOrder.places(Kind.PATROL, ids, List.of(helper.absolutePos(new BlockPos(28, 2, 28)))));
                    helper.assertTrue(group.stream().allMatch(unit -> unit.order() == UnitOrder.STAY), "patrols along one point");
                    order(guard, CenterOrder.places(Kind.PATROL, ids, List.of(helper.absolutePos(new BlockPos(28, 2, 28)), helper.absolutePos(new BlockPos(12, 2, 28)),
                            helper.absolutePos(new BlockPos(12, 2, 12)))));
                    helper.assertTrue(group.stream().allMatch(unit -> unit.order() == UnitOrder.PATROL && unit.patrolRoute().size() == 3), "not all are on patrol");
                })
                .thenWaitUntil(() -> helper.assertTrue(group.stream().allMatch(unit -> unit.position().distanceTo(there) > 9), "somebody has not left yet"))
                .thenExecute(() -> {
                    order(guard, CenterOrder.units(Kind.STANDBY, ids));
                    helper.assertTrue(group.stream().allMatch(unit -> unit.order() == UnitOrder.STANDBY), "not all are in standby");
                    PlayerGameTests.leave(helper, guard);
                    PlayerGameTests.leave(helper, staff);
                })
                .thenSucceed();
    }

    /** Standby, rounds, charging: they all come. Also to where nobody is, and back again from there. */
    @GameTest(template = "hall", batch = "center_far_barrier", timeoutTicks = 30000, skyAccess = true)
    public static void dronesComeFromAnywhereForABarrierAnywhere(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BatchCleanup.letLandLoad(helper);
        BlockPos pad = new BlockPos(30, 2, 30);
        helper.setBlock(pad, ModBlocks.DRONE_STATION.get());
        List<DroneEntity> drones = List.of(helper.spawn(ModEntities.DRONE.get(), new BlockPos(8, 5, 8)), helper.spawn(ModEntities.DRONE.get(), new BlockPos(14, 5, 8)),
                helper.spawn(ModEntities.DRONE.get(), new BlockPos(20, 5, 8)), helper.spawn(ModEntities.DRONE.get(), new BlockPos(28, 5, 28)));
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        List<BlockPos> far = List.of(helper.absolutePos(new BlockPos(5, 2, 400)), helper.absolutePos(new BlockPos(45, 2, 400)));
        List<BlockPos> near = List.of(helper.absolutePos(new BlockPos(2, 2, 20)), helper.absolutePos(new BlockPos(38, 2, 20)));
        CenterOrder there = CenterOrder.places(Kind.BARRIER, List.of(), far);
        CenterOrder back = CenterOrder.places(Kind.BARRIER, List.of(), near);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    drones.get(0).order(UnitOrder.STANDBY, null);
                    drones.get(1).order(UnitOrder.STANDBY, null);
                    drones.get(2).order(UnitOrder.ROUNDS, null);
                    drones.get(3).setBattery(0.6F);
                    drones.get(3).order(UnitOrder.CHARGE, null);
                })
                .thenWaitUntil(() -> helper.assertTrue(drones.get(3).activity().equals("charging"), "not charging: " + drones.get(3).activity()))
                .thenExecute(() -> order(guard, there))
                .thenWaitUntil(() -> helper.assertTrue(drones.stream().allMatch(drone -> drone.order() == UnitOrder.BARRIER), "orders: " + drones.stream().map(DroneEntity::order).toList()
                        + ", land " + far.stream().map(pos -> helper.getLevel().isLoaded(pos)).toList()))
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 3, "far barrier: " + awake().stream().map(drone -> helper.relativeVec(drone.position()) + " " + drone.activity() + " " + drone.getRemovalReason() + " " + drone.tickCount + " " + drone.wall() + drone.holdsWall()).toList()
                        + ", records " + facility().data().units().stream().map(unit -> helper.relativeVec(new Vec3(unit.lastPosition().x(), unit.lastPosition().y(), unit.lastPosition().z()))).toList() + ", first ones " + drones.stream().map(drone -> drone.getRemovalReason() + " " + drone.tickCount).toList()))
                .thenExecute(() -> {
                    helper.assertTrue(awake().size() == 4 && awake().stream().allMatch(drone -> helper.relativeVec(drone.position()).z > 390), "somewhere else");
                    awake().forEach(drone -> drone.order(UnitOrder.STAY, null));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().units().stream().noneMatch(unit -> unit instanceof DroneEntity), "they are still loaded"))
                .thenExecute(() -> order(guard, back))
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 3 && awake().stream().allMatch(drone -> helper.relativeVec(drone.position()).z < 30),
                        "back: " + awake().stream().map(drone -> helper.relativeVec(drone.position()) + " " + drone.activity()).toList()))
                .thenExecute(() -> {
                    PlayerGameTests.leave(helper, guard);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Off means off: nobody comes back to it, and nobody new is sent. */
    @GameTest(template = "hall", batch = "barriers_off", timeoutTicks = 6000, skyAccess = true)
    public static void barriersCanBeSwitchedOff(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        facility().setAutomaticResponse(true, "Test");
        List<DroneEntity> drones = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            drones.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(8 + 6 * i, 5, 6)));
        }
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        CenterOrder raise = CenterOrder.places(Kind.BARRIER, List.of(), List.of(helper.absolutePos(new BlockPos(2, 2, 28)), helper.absolutePos(new BlockPos(38, 2, 28))));
        Runnable stands = () -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 3, "links " + facility().fences().links(helper.getLevel()));
        Mob[] raptor = new Mob[1];
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    drones.get(1).order(UnitOrder.ROUNDS, null);
                    drones.get(2).order(UnitOrder.STANDBY, null);
                    order(guard, raise);
                })
                .thenWaitUntil(stands)
                .thenExecute(() -> {
                    helper.assertTrue(facility().fences().walls().size() == 1 && facility().fences().walls().getFirst().stands(), "walls " + facility().fences().walls());
                    facility().tablets().perform(guard, TabletAction.BARRIER_OFF, facility().fences().walls().getFirst().id());
                    helper.assertTrue(drones.stream().map(DroneEntity::order).toList().equals(List.of(UnitOrder.STAY, UnitOrder.ROUNDS, UnitOrder.STAY, UnitOrder.STAY)), "orders " + drones.stream().map(DroneEntity::order).toList());
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(drones.get(0).position()).z < 10 && helper.relativeVec(drones.get(3).position()).z < 10, "they do not go back"))
                .thenExecuteFor(200, () -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 0 && facility().fences().walls().isEmpty(), "it is back"))
                .thenExecute(() -> order(guard, raise))
                .thenWaitUntil(stands)
                .thenExecute(() -> {
                    drones.get(0).order(UnitOrder.CHARGE, null);
                    helper.assertTrue(drones.get(0).wallId().isEmpty() && facility().fences().walls().getFirst().drones() == 3, "still part of it");
                    order(guard, CenterOrder.units(Kind.BARRIER_OFF, List.of()));
                    helper.assertTrue(facility().fences().walls().isEmpty(), "still there");
                    drones.get(0).order(UnitOrder.STAY, null);
                    raptor[0] = dinosaur(helper, "velociraptor", new BlockPos(20, 2, 20));
                    raptor[0].setNoAi(true);
                    UUID id = facility().register(raptor[0], "Runaway").orElseThrow().id();
                    assignArea(helper, id, new BlockPos(1, 0, 1), new BlockPos(6, 10, 6));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().rings().size() == 1, "nobody surrounds it"))
                .thenExecute(() -> facility().tablets().perform(guard, TabletAction.BARRIER_ALL_OFF, Util.NIL_UUID))
                .thenExecuteFor(400, () -> helper.assertTrue(drones.stream().allMatch(drone -> facility().security().assignmentOf(drone.unitId()).isEmpty()), "the network sends new ones"))
                .thenExecute(() -> {
                    PlayerGameTests.leave(helper, guard);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Whoever was unloaded comes back as a new entity. */
    private static List<DroneEntity> awake() {
        return facility().security().units().stream().filter(DroneEntity.class::isInstance).map(DroneEntity.class::cast).toList();
    }

    @GameTest(template = "hall", batch = "center_dispatch", timeoutTicks = 900, skyAccess = true)
    public static void chosenUnitsAreDispatchedAndCalledBack(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel()); // Repeated tests leave their robots behind.
        facility().setAutomaticResponse(false, "Test");
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(5, 2, 5));
        raptor.setNoAi(true);
        UUID id = facility().register(raptor, "Runaway").orElseThrow().id();
        assignArea(helper, id, new BlockPos(1, 0, 1), new BlockPos(10, 10, 10));
        BradEntity first = helper.spawn(ModEntities.BRAD.get(), new BlockPos(20, 2, 5));
        BradEntity second = helper.spawn(ModEntities.BRAD.get(), new BlockPos(24, 2, 5));
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        List<UUID> both = List.of(first.unitId(), second.unitId());
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    Vec3 out = helper.absoluteVec(new Vec3(30.5, 2, 30.5));
                    raptor.moveTo(out.x, out.y, out.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(incident(id) != null, "nobody noticed"))
                .thenExecute(() -> {
                    helper.assertTrue(incident(id).state() == Incident.State.AWAITING_AUTHORIZATION, "state " + incident(id).state());
                    order(staff, CenterOrder.about(Kind.DISPATCH, both, id, 0, 0));
                    helper.assertTrue(incident(id).crew().isEmpty(), "staff without clearance sent units");
                    order(guard, CenterOrder.about(Kind.DISPATCH, both, id, 0, 0));
                    helper.assertTrue(incident(id).state() == Incident.State.RESPONDING && incident(id).crew().containsAll(both), "crew " + incident(id).crew());
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(incident(id).crew().containsAll(both), "one of them was sent home again");
                    helper.assertTrue(facility().archive().service(first.unitId()).missions() == 1, "missions " + facility().archive().service(first.unitId()));
                    order(guard, CenterOrder.units(Kind.RECALL, List.of(second.unitId())));
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(incident(id).crew().contains(first.unitId()) && !incident(id).crew().contains(second.unitId()), "crew " + incident(id).crew());
                    Vec3 home = helper.absoluteVec(new Vec3(5.5, 2, 5.5));
                    raptor.moveTo(home.x, home.y, home.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(incident(id) == null, "still open"))
                .thenExecute(() -> {
                    IncidentReport report = List.copyOf(facility().data().reports()).getLast();
                    helper.assertTrue(report.dinosaurId().equals(id) && report.kind().equals("escape") && report.outcome().equals("secured") && report.units() == 2 && !report.cleared(),
                            "report " + report);
                    order(guard, CenterOrder.units(Kind.CLEAR_REPORTS, List.of()));
                    helper.assertTrue(facility().data().reports().stream().allMatch(IncidentReport::cleared), "not cleared");
                    raptor.discard();
                    PlayerGameTests.leave(helper, guard);
                    PlayerGameTests.leave(helper, staff);
                })
                .thenSucceed();
    }

    /** It could walk home, but somebody wants it carried: units put it to sleep, and the truck takes it. */
    @GameTest(template = "hall", batch = "center_truck", timeoutTicks = 5000, skyAccess = true)
    public static void requestedTruckCarriesAnEscapedDinosaurHome(GameTestHelper helper) {
        carry(helper, () -> {
            helper.spawn(ModEntities.DRONE.get(), new BlockPos(20, 4, 20));
            helper.spawn(ModEntities.DRONE.get(), new BlockPos(24, 4, 20));
            helper.spawn(ModEntities.BRAD.get(), new BlockPos(22, 2, 16));
        });
    }

    private static void carry(GameTestHelper helper, Runnable team) {
        BatchCleanup.reset(helper.getLevel()); // Repeated tests leave their robots behind.
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(6, 2, 6));
        UUID id = facility().register(raptor, "Passenger").orElseThrow().id();
        assignArea(helper, id, new BlockPos(1, 0, 1), new BlockPos(13, 12, 13));
        team.run();
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(30, 2, 10));
        boolean[] carried = {false};
        helper.onEachTick(() -> carried[0] |= truck.hasPassenger(raptor));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    Vec3 out = helper.absoluteVec(new Vec3(30.5, 2, 30.5));
                    raptor.moveTo(out.x, out.y, out.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(incident(id) != null, "nobody noticed"))
                .thenExecute(() -> {
                    // Only now, because the raptor would run after somebody who stands there.
                    ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
                    order(guard, CenterOrder.about(Kind.REINFORCE, List.of(), id, UnitType.TRANSPORTER.ordinal(), 0));
                    PlayerGameTests.leave(helper, guard);
                })
                .thenWaitUntil(() -> helper.assertTrue(incident(id) == null && facility().isAtHome(id, raptor.position()),
                        "not home, carried %s, asleep %s, at %s".formatted(carried[0], FacilityEvents.GATEWAY.read(raptor).asleep(), helper.relativePos(raptor.blockPosition()))))
                .thenExecute(() -> {
                    helper.assertTrue(carried[0], "it walked");
                    raptor.discard();
                })
                .thenSucceed();
    }

    /** Without drones a B.R.A.D.-X puts it to sleep. */
    @GameTest(template = "hall", batch = "center_truck_x", timeoutTicks = 5000, skyAccess = true)
    public static void truckIsLoadedWithTheHelpOfABradX(GameTestHelper helper) {
        carry(helper, () -> helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(22, 2, 20)));
    }

    /** Two drones cannot surround it and nobody can lead it down, so they put it to sleep for the truck. */
    @GameTest(template = "hall", batch = "center_wall", timeoutTicks = 5000, skyAccess = true)
    public static void fewDronesFetchADinosaurFromAWall(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel()); // Repeated tests leave their robots behind.
        BlockPos.betweenClosed(new BlockPos(29, 2, 29), new BlockPos(31, 5, 31)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.STONE));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(6, 2, 6));
        raptor.setNoAi(true);
        UUID id = facility().register(raptor, "Climber").orElseThrow().id();
        assignArea(helper, id, new BlockPos(1, 0, 1), new BlockPos(13, 12, 13));
        helper.spawn(ModEntities.DRONE.get(), new BlockPos(20, 4, 20));
        helper.spawn(ModEntities.DRONE.get(), new BlockPos(24, 4, 20));
        helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(30, 2, 10));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    Vec3 out = helper.absoluteVec(new Vec3(30.5, 6, 30.5));
                    raptor.moveTo(out.x, out.y, out.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(incident(id) != null, "nobody noticed"))
                .thenWaitUntil(() -> helper.assertTrue(incident(id) == null && facility().isAtHome(id, raptor.position()), "still at " + raptor.blockPosition()))
                .thenExecute(raptor::discard)
                .thenSucceed();
    }

    // --- What is written down ---

    @GameTest(template = "empty", batch = "center_archive", timeoutTicks = 200)
    public static void archiveLearnsAndIsSaved(GameTestHelper helper) {
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(5, 2, 5));
        raptor.setNoAi(true);
        ServerPlayer admin = PlayerGameTests.player(helper, AccessLevel.ADMIN);
        ServerPlayer visitor = PlayerGameTests.player(helper, AccessLevel.NONE);
        helper.setBlock(new BlockPos(8, 5, 8), ModBlocks.SECURITY_CAMERA.get().defaultBlockState().setValue(CameraBlock.FACING, Direction.DOWN));
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(12, 2, 12));
        helper.runAfterDelay(20, () -> {
            SpeciesRecord before = facility().data().species("jurassicreborn:velociraptor");
            facility().register(raptor, "Subject");
            VeterinaryScannerItem.scan(admin, raptor);
            SpeciesRecord after = facility().data().species("jurassicreborn:velociraptor");
            helper.assertTrue(after != null && after.registered() == (before == null ? 0 : before.registered()) + 1 && after.scans() == (before == null ? 0 : before.scans()) + 1
                    && after.health() >= raptor.getMaxHealth() && after.habitat().equals("land"), "species " + after);
            facility().archive().charged(brad.unitId());
            helper.assertTrue(facility().archive().service(brad.unitId()).charges() == 1, "service " + facility().archive().service(brad.unitId()));

            facility().tablets().perform(visitor, TabletAction.PERSON_ACCESS, visitor.getUUID());
            helper.assertTrue(facility().accessOf(visitor) == AccessLevel.NONE, "a visitor gave themselves access");
            facility().tablets().perform(admin, TabletAction.PERSON_ACCESS, visitor.getUUID());
            helper.assertTrue(facility().accessOf(visitor) == AccessLevel.STAFF, "access is " + facility().accessOf(visitor));
            facility().tablets().perform(admin, TabletAction.PERSON_REVOKE, visitor.getUUID());
            facility().tablets().perform(admin, TabletAction.PERSON_REVOKE, admin.getUUID());
            helper.assertTrue(facility().accessOf(visitor) == AccessLevel.NONE && facility().accessOf(admin) == AccessLevel.ADMIN, "revoking went wrong");

            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = facility().data().save(new CompoundTag(), registries);
            FacilityData loaded = FacilityData.load(saved, registries);
            helper.assertTrue(List.copyOf(loaded.cameras()).equals(List.copyOf(facility().data().cameras())) && !loaded.cameras().isEmpty(), "cameras changed");
            helper.assertTrue(List.copyOf(loaded.species()).equals(List.copyOf(facility().data().species())), "species changed");
            helper.assertTrue(List.copyOf(loaded.reports()).equals(List.copyOf(facility().data().reports())), "reports changed");
            helper.assertTrue(loaded.service(brad.unitId()).equals(facility().data().service(brad.unitId())), "service changed");
            helper.assertTrue(saved.getCompound("state").contains("center"), "not saved where it is expected");
            saved.getCompound("state").remove("center"); // A file from before 0.12.0.
            FacilityData old = FacilityData.load(saved, registries);
            helper.assertTrue(old.cameras().isEmpty() && old.dinosaur(raptor.getUUID()).equals(facility().data().dinosaur(raptor.getUUID())), "an older file was not read");

            Overview overview = OverviewBuilder.build(facility(), helper.getLevel().dimension().location().toString());
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
            Overview.STREAM_CODEC.encode(buffer, overview);
            Overview received = Overview.STREAM_CODEC.decode(buffer);
            helper.assertTrue(received.equals(overview) && buffer.readableBytes() == 0, "the overview changed on its way: " + received);
            raptor.discard();
            helper.setBlock(new BlockPos(8, 5, 8), Blocks.AIR);
            PlayerGameTests.leave(helper, admin);
            PlayerGameTests.leave(helper, visitor);
            helper.succeed();
        });
    }

    // --- Helpers ---

    /** A wall that is looked at from the south, with its left end at x. */
    private static void wall(GameTestHelper helper, int x, int y, int wide, int high) {
        for (int column = 0; column < wide; column++) {
            for (int row = 0; row < high; row++) {
                BlockPos pos = new BlockPos(x + column, y + row, 5);
                if (!helper.getBlockState(pos).is(ModBlocks.COMMAND_SCREEN.get())) {
                    helper.setBlock(pos, monitor(Direction.SOUTH));
                }
            }
        }
    }

    private static BlockState monitor(Direction facing) {
        return ModBlocks.COMMAND_SCREEN.get().defaultBlockState().setValue(ScreenBlock.FACING, facing);
    }

    private static ScreenBlockEntity screen(GameTestHelper helper, int x, int y) {
        return facility().center().screenAt(helper.getLevel(), helper.absolutePos(new BlockPos(x, y, 5)))
                .orElseThrow(() -> new IllegalStateException("No screen at " + x + ", " + y));
    }

    /** Only those of this test, because another one builds screens at the same time. */
    private static long screens(GameTestHelper helper) {
        return facility().center().screens().stream().filter(device -> helper.getBounds().inflate(1).contains(device.pos().getCenter())).count();
    }

    private static void expect(GameTestHelper helper, int x, int y, int wide, int high) {
        expectAt(helper, new BlockPos(x, y, 5), wide, high);
        BlockPos far = helper.absolutePos(new BlockPos(x + wide - 1, y + high - 1, 5));
        helper.assertTrue(screen(helper, x, y).contains(far), "the screen at %d, %d does not reach its far corner".formatted(x, y));
    }

    private static void expectAt(GameTestHelper helper, BlockPos corner, int wide, int high) {
        String found = helper.getLevel().getBlockEntity(helper.absolutePos(corner)) instanceof ScreenBlockEntity screen && screen.getBlockState().getValue(ScreenBlock.CORNER)
                ? screen.width() + "x" + screen.height() : "nothing";
        helper.assertTrue(found.equals(wide + "x" + high), "at %s is %s and not %dx%d".formatted(corner.toShortString(), found, wide, high));
    }

    private static void click(GameTestHelper helper, ServerPlayer player, BlockPos on) {
        BlockPos at = helper.absolutePos(on);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.getLevel().getBlockState(at).useWithoutItem(helper.getLevel(), player, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static void place(GameTestHelper helper, ServerPlayer player, BlockPos on, Direction face) {
        BlockPos at = helper.absolutePos(on);
        ItemStack held = ModItems.SECURITY_CAMERA.toStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        held.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(face, 0.5), face, at, false)));
    }

    private static CameraRecord camera(GameTestHelper helper, BlockPos at) {
        return facility().cameras().at(helper.getLevel(), helper.absolutePos(at)).orElseThrow();
    }

    private static Optional<Contact> contact(UUID camera, UUID who) {
        return facility().cameras().contacts(camera).stream().filter(contact -> contact.id().equals(who)).findFirst();
    }

    private static long logged(String key, String camera) {
        return new ArrayList<>(facility().data().log()).stream().filter(entry -> entry.key().equals("log.mantahcorp." + key) && entry.args().contains(camera)).count();
    }

    private static void order(ServerPlayer player, CenterOrder order) {
        facility().center().order(player, order);
    }

    private static Incident incident(UUID id) {
        return facility().security().incident(id).orElse(null);
    }

    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static void assignArea(GameTestHelper helper, UUID dinosaur, BlockPos from, BlockPos to) {
        BlockPos a = helper.absolutePos(from);
        BlockPos b = helper.absolutePos(to);
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), "Home " + dinosaur, helper.getLevel().dimension().location().toString(),
                a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        facility().addArea(area);
        facility().assign(dinosaur, Optional.of(area.id()));
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private CenterGameTests() {}
}
