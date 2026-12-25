package com.silencedc.mantahcorp.test;

import net.minecraft.server.level.ServerPlayer;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.facility.Chauffeur;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A dome whose airlock can only be reached through a corridor under it and an elevator, which comes up in a closed
 * lobby right in front of the gate. There is no way around it on the surface, and the floor markers touch the shaft.
 */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UndergroundGameTests {
    /** The floor of the dome, above the corridor. */
    private static final int UP = 9;
    private static final BlockPos MIDDLE = new BlockPos(24, UP, 40);

    /** The elevator is upstairs, so the truck has to call it. */
    @GameTest(template = "field", batch = "under_truck", timeoutTicks = 6000, skyAccess = true)
    public static void truckCarriesADinosaurThroughTheCorridorIntoTheDome(GameTestHelper helper) {
        carried(helper, new BlockPos(16, 2, 40), new BlockPos(8, 2, 40), new BlockPos(5, 2, 38));
    }

    /** A car finds its way in all by itself: corridor, elevator and airlock. */
    @GameTest(template = "field", batch = "under_car", timeoutTicks = 6000, skyAccess = true)
    public static void carDrivesThroughTheCorridorIntoTheDome(GameTestHelper helper) {
        UUID id = build(helper);
        ServerPlayer driver = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        VehicleEntity[] car = new VehicleEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    lobby(helper);
                    car[0] = VehicleGameTests.car(helper, ModEntities.MONARCH.get(), new BlockPos(8, 2, 40));
                    driver.startRiding(car[0], true);
                    Vec3 middle = Vec3.atBottomCenterOf(dome(id).center());
                    helper.assertTrue(facility().chauffeur().drive(driver, car[0].getUUID(), middle.x, middle.y, middle.z) == Chauffeur.Answer.GOING, "refused");
                })
                .thenWaitUntil(() -> helper.assertTrue(!facility().chauffeur().isUnderWay(car[0].getUUID()) && dome(id).contains(car[0].position(), 0),
                        "at " + at(helper, car[0]) + facility().chauffeur().describe(car[0].getUUID())))
                .thenExecute(() -> {
                    helper.assertTrue(driver.getVehicle() == car[0], "it lost its driver");
                    VehicleGameTests.leave(helper, driver);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Somebody helped it all the way to the airlock. */
    @GameTest(template = "field", batch = "under_lobby", timeoutTicks = 6000, skyAccess = true)
    public static void truckGoesStraightInFromTheLobby(GameTestHelper helper) {
        carried(helper, new BlockPos(56, UP, 38), new BlockPos(58, UP, 41), new BlockPos(60, UP, 38));
    }

    private static void carried(GameTestHelper helper, BlockPos dinosaurAt, BlockPos truckAt, BlockPos bradAt) {
        UUID id = build(helper);
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(16, 2, 40));
        raptor.setNoAi(true);
        TransporterEntity[] truck = new TransporterEntity[1];
        BradEntity[] brad = new BradEntity[1];
        boolean[] arrivedWithBrad = new boolean[1];
        StringBuilder way = new StringBuilder();
        helper.onEachTick(() -> {
            if (truck[0] != null && truck[0].tickCount % 100 == 0) {
                way.append(' ').append(at(helper, truck[0])).append(at(helper, brad[0]))
                        .append(facility().security().assignmentOf(brad[0].unitId()).isPresent() ? "" : "free")
                        .append(facility().elevators().all().stream().map(e -> e.moving().isPresent() ? "moving" : helper.relativePos(e.car().min()).getY() + "").toList());
            }
            if (truck[0] != null && truck[0].cargo().isPresent() && dome(id).contains(truck[0].position(), 1)) {
                arrivedWithBrad[0] |= brad[0].distanceTo(truck[0]) < 20 && Math.abs(brad[0].getY() - truck[0].getY()) < 3; // Perhaps still in the airlock.
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    lobby(helper);
                    truck[0] = helper.spawn(ModEntities.TRANSPORTER.get(), truckAt);
                    brad[0] = helper.spawn(ModEntities.BRAD.get(), bradAt);
                    Vec3 to = helper.absoluteVec(Vec3.atBottomCenterOf(dinosaurAt));
                    raptor.moveTo(to.x, to.y, to.z);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    raptor.setNoAi(false);
                    FacilityEvents.GATEWAY.tranquilize(raptor, 2400);
                    facility().register(raptor, "").orElseThrow();
                    facility().transfer(raptor.getUUID(), dome(id).area().orElseThrow());
                })
                .thenWaitUntil(() -> helper.assertTrue(truck[0].cargo().isPresent(), "not loaded:" + way))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isEmpty() && truck[0].cargo().isEmpty(), "not home:" + way))
                .thenExecute(() -> {
                    helper.assertTrue(dome(id).contains(raptor.position(), 1), "not in the dome: " + at(helper, raptor));
                    helper.assertTrue(arrivedWithBrad[0], "the B.R.A.D. did not come along:" + way);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** It can walk, so it does: drones lead it through the corridor, up the elevator and through the airlock. */
    @GameTest(template = "field", batch = "under_walk", timeoutTicks = 9000, skyAccess = true)
    public static void healthyDinosaurWalksInWithTheDrones(GameTestHelper helper) {
        UUID id = build(helper);
        Mob walker = dinosaur(helper, "parasaurolophus", new BlockPos(16, 2, 40));
        walker.setNoAi(true);
        TransporterEntity[] truck = new TransporterEntity[1];
        List<SecurityRobot> crew = new ArrayList<>();
        StringBuilder way = new StringBuilder();
        boolean[] slept = new boolean[1];
        helper.onEachTick(() -> {
            if (truck[0] != null && !slept[0] && FacilityEvents.GATEWAY.read(walker).asleep()) {
                slept[0] = true;
                way.append(" ASLEEP at ").append(truck[0].tickCount).append(", ").append(facility().data().log().stream().reduce((a, b) -> b).orElse(null));
            }
            if (truck[0] != null && truck[0].tickCount % 200 == 0) {
                way.append('\n').append(at(helper, walker)).append(facility().guide().describe(walker.getUUID()));
                crew.forEach(robot -> way.append(' ').append(robot.unitType()).append(at(helper, robot)));
                dome(id).doors().forEach(door -> way.append(" | ").append(facility().doors().describe(door)));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    lobby(helper);
                    truck[0] = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(58, 2, 40));
                    for (int i = 0; i < 4; i++) {
                        crew.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(6 + i * 2, 4, 38 + i)));
                    }
                    crew.add(helper.spawn(ModEntities.BRAD.get(), new BlockPos(5, 2, 38)));
                    crew.add(helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(5, 2, 42)));
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    walker.setNoAi(false);
                    facility().register(walker, "").orElseThrow();
                    facility().transfer(walker.getUUID(), dome(id).area().orElseThrow());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(walker.getUUID()).isPresent(), "no order"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(walker.getUUID()).isEmpty(), "%.1f wide, %.1f high, slept %s, not home:%s".formatted(
                        walker.getBbWidth(), walker.getBbHeight(), slept[0], way)))
                .thenExecute(() -> {
                    helper.assertTrue(dome(id).contains(walker.position(), 1), "not in the dome: " + at(helper, walker));
                    helper.assertTrue(!slept[0], "it was put to sleep, though it can walk:" + way);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** What it did before: up the stairs, because the dome is up there, and then into the wall of the lobby from outside. */
    @GameTest(template = "field", batch = "under_patrol", timeoutTicks = 8000, skyAccess = true)
    public static void bradInTheCellarPatrolsTheDomeAndStaysOffTheSurface(GameTestHelper helper) {
        UUID id = build(helper);
        BradEntity[] brad = new BradEntity[1];
        StringBuilder way = new StringBuilder();
        boolean[] outside = new boolean[1];
        int[] inside = new int[1];
        helper.onEachTick(() -> {
            if (brad[0] == null) {
                return;
            }
            Vec3 at = helper.relativeVec(brad[0].position());
            boolean in = dome(id).contains(brad[0].position(), 1);
            inside[0] += in ? 1 : 0;
            outside[0] |= at.y > UP - 0.5 && !in && (at.x < 40 || at.z < 36 || at.z > 45);
            if (brad[0].tickCount % 100 == 0) {
                way.append(' ').append(at(helper, brad[0]));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    lobby(helper);
                    // Stairs beside the corridor, up to the open ground west of the dome.
                    fill(helper, new BlockPos(4, 2, 44), new BlockPos(5, 5, 44), Blocks.AIR);
                    for (int i = 0; i < UP - 2; i++) {
                        fill(helper, new BlockPos(4, 2 + i, 45 + i), new BlockPos(5, 2 + i, 45 + i), Blocks.STONE);
                    }
                    fill(helper, new BlockPos(4, UP - 1, 47), new BlockPos(5, UP - 1, 45 + UP - 4), Blocks.AIR);
                    brad[0] = helper.spawn(ModEntities.BRAD.get(), new BlockPos(6, 2, 41));
                })
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(facility().inspections().add(dome(id).area().orElseThrow()).isPresent(), "nobody goes"))
                .thenWaitUntil(() -> helper.assertTrue(inside[0] > 600, "not in the dome:" + way))
                .thenExecute(() -> {
                    helper.assertTrue(!outside[0], "it walked around outside:" + way);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Two hundred blocks, and no person anywhere near. The land at the far end is not even loaded when it sets out. */
    @GameTest(template = "empty", batch = "long_tunnel", timeoutTicks = 7000, skyAccess = true)
    public static void bradWalksThroughALongTunnelWithNobodyNear(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BatchCleanup.letLandLoad(helper);
        int length = 200;
        int high = 60;
        BlockPos start = helper.absolutePos(new BlockPos(2, high, 6));
        // A tube in the sky, with a bend, so it cannot see the end.
        List<BlockPos> tube = new ArrayList<>();
        for (int i = 0; i <= length; i++) {
            int bend = i < length / 2 ? 0 : 6;
            boolean chamber = Math.abs(i - length / 2) <= 4;
            for (BlockPos pos : BlockPos.betweenClosed(start.offset(i, -1, chamber ? -2 : bend - 2), start.offset(i, 3, chamber ? 8 : bend + 2))) {
                tube.add(pos.immutable());
            }
        }
        Set<BlockPos> all = new HashSet<>(tube);
        for (BlockPos pos : tube) {
            boolean inner = Arrays.stream(Direction.values()).allMatch(side -> all.contains(pos.relative(side)));
            helper.getLevel().setBlock(pos, inner ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        BlockPos end = start.offset(length - 4, 0, 6);
        helper.getLevel().setBlockAndUpdate(end.offset(1, -1, 0), ModBlocks.FLOOR_MARKER.get().defaultBlockState());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(5, high, 6));
        boolean[] wasFar = new boolean[1];
        helper.startSequence()
                .thenIdle(400) // Until the land that was needed to build it is let go again.
                .thenExecute(() -> {
                    wasFar[0] = !helper.getLevel().hasChunk(end.getX() >> 4, end.getZ() >> 4);
                    brad.guard(end);
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.position().distanceTo(Vec3.atBottomCenterOf(end)) < 4,
                        "%.0f of %d blocks, %s".formatted(brad.getX() - start.getX(), length, brad.activity())))
                .thenExecute(() -> {
                    helper.assertTrue(wasFar[0], "the far end was loaded all the time, so this test says nothing");
                    tube.forEach(pos -> helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** No route, no waypoints: the B.R.A.D. finds its own way around, and reports who is hurt and who does not belong there. */
    @GameTest(template = "hall", batch = "inspect", timeoutTicks = 4000, skyAccess = true)
    public static void bradLooksAfterAPaddockByItself(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(3, 2, 20));
        Mob hurt = dinosaur(helper, "triceratops", new BlockPos(34, 2, 6));
        Mob stranger = dinosaur(helper, "parasaurolophus", new BlockPos(34, 2, 34));
        hurt.setNoAi(true);
        stranger.setNoAi(true);
        BlockPos a = helper.absolutePos(new BlockPos(10, 0, 1));
        BlockPos b = helper.absolutePos(new BlockPos(38, 12, 38));
        UUID area = UUID.randomUUID();
        facility().addArea(ContainmentArea.between(area, "Meadow", helper.getLevel().dimension().location().toString(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        boolean[] corners = new boolean[4];
        helper.onEachTick(() -> {
            Vec3 at = helper.relativeVec(brad.position());
            if (at.x > 11) {
                corners[(at.x > 24 ? 1 : 0) + (at.z > 20 ? 2 : 0)] = true;
            }
        });
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    facility().register(hurt, "Limpy").orElseThrow();
                    facility().assign(hurt.getUUID(), Optional.of(area));
                    hurt.setHealth(hurt.getMaxHealth() * 0.87F);
                    helper.assertTrue(facility().inspections().add(area).filter(unit -> unit == brad).isPresent(), "nobody goes");
                    helper.assertTrue(facility().inspections().add(area).isEmpty(), "sent the same one twice");
                })
                .thenWaitUntil(() -> helper.assertTrue(logged("inspect_hurt", "Limpy") && logged("inspect_unregistered", "Meadow"),
                        "hurt %s, stranger %s, brad %s %s".formatted(logged("inspect_hurt", "Limpy"), logged("inspect_unregistered", "Meadow"), at(helper, brad), brad.activity())))
                .thenWaitUntil(() -> helper.assertTrue(corners[0] && corners[1] && corners[2] && corners[3], "did not go everywhere: " + Arrays.toString(corners)))
                .thenExecute(() -> {
                    helper.assertTrue(facility().inspections().remove(area).isPresent() && brad.order() == UnitOrder.STAY, "does not stop");
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    private static boolean logged(String key, String word) {
        return facility().data().log().stream().anyMatch(entry -> entry.key().endsWith("." + key) && entry.args().contains(word));
    }

    // --- Setting up ---

    private static UUID build(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        fill(helper, new BlockPos(0, UP - 1, 0), new BlockPos(79, UP - 1, 79), Blocks.STONE);
        facility().domes().build(helper.getLevel(), helper.absolutePos(MIDDLE), "Above", new DomeShape(16, 16), Direction.EAST, DomeEntrances.LARGE, false, false);
        return facility().domes().byName("Above").orElseThrow().id();
    }

    /** The corridor from x 4 to the shaft, and the lobby above its end. The car waits upstairs. */
    private static void lobby(GameTestHelper helper) {
        for (int z : new int[]{36, 44}) {
            fill(helper, new BlockPos(3, 2, z), new BlockPos(70, UP - 2, z), Blocks.STONE);
            fill(helper, new BlockPos(54, UP, z), new BlockPos(70, UP + 7, z), Blocks.STONE);
        }
        fill(helper, new BlockPos(3, 2, 36), new BlockPos(3, UP - 2, 44), Blocks.STONE);
        fill(helper, new BlockPos(70, 2, 36), new BlockPos(70, UP + 7, 44), Blocks.STONE);
        fill(helper, new BlockPos(54, UP + 7, 36), new BlockPos(70, UP + 7, 44), Blocks.STONE);
        BlockPos a = new BlockPos(61, UP - 1, 38);
        BlockPos b = new BlockPos(69, UP - 1, 42);
        fill(helper, a, b, ModBlocks.ELEVATOR_PLATFORM.get());
        fill(helper, new BlockPos(61, 1, 38), new BlockPos(69, 1, 42), Blocks.AIR); // The bottom of the shaft.
        helper.setBlock(new BlockPos(60, UP - 1, 40), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(60, 1, 40), ModBlocks.FLOOR_MARKER.get());
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(a), helper.absolutePos(b));
        helper.assertTrue(result.equals("connected_elevator"), result);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static void ready(GameTestHelper helper, UUID id) {
        helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "still building");
    }

    private static String at(GameTestHelper helper, Entity entity) {
        Vec3 at = helper.relativeVec(entity.position());
        return "(%.0f, %.0f, %.0f)".formatted(at.x, at.y, at.z);
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private UndergroundGameTests() {}
}
