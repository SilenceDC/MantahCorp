package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dinosaur.ControlCommand;
import com.silencedc.mantahcorp.facility.Chauffeur;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.robot.WaterDroneEntity;
import com.silencedc.mantahcorp.sea.SeaWall;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Buoys, water drones, and what floats and dives. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeaGameTests {
    /** The water reaches from 2 to here. */
    private static final int TOP = 10;
    private static final BlockPos[] RING = {new BlockPos(10, TOP + 1, 12), new BlockPos(24, TOP + 1, 12), new BlockPos(24, TOP + 1, 28), new BlockPos(10, TOP + 1, 28)};

    /** It wants out all the time and stays inside, until somebody opens the gate. */
    @GameTest(template = "hall", batch = "sea_buoys", timeoutTicks = 4000, skyAccess = true)
    public static void buoysHoldASwimmerUntilTheGateOpens(GameTestHelper helper) {
        lake(helper);
        ContainmentArea lagoon = ring(helper);
        helper.assertTrue(lagoon != null && lagoon.name().equals("Lagoon 1") && lagoon.minY() <= helper.absolutePos(new BlockPos(0, 2, 0)).getY(), "no area: " + lagoon);
        SeaWall gate = facility().buoys().walls().stream().filter(SeaWall::gate).findFirst().orElse(null);
        helper.assertTrue(facility().buoys().walls().size() == 4 && gate != null, "walls: " + facility().buoys().walls());
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 1, 1);
        Mob fish = spawn(helper, new BlockPos(17, 5, 20));
        // The gate is in the east.
        Vec3 outside = helper.absoluteVec(new Vec3(34.5, 5, 20.5));
        boolean[] drives = {true};
        double[] far = new double[1];
        helper.onEachTick(() -> {
            if (drives[0] && fish.tickCount % 10 == 0) {
                FacilityEvents.GATEWAY.control(fish, ControlCommand.go(outside, 2, true));
            }
            far[0] = Math.max(far[0], helper.relativeVec(fish.position()).x);
        });
        helper.startSequence()
                .thenIdle(500)
                .thenExecute(() -> {
                    // For one tick it may be right at the wall, before it is pushed back.
                    helper.assertTrue(far[0] > 21 && far[0] < 25.2 && helper.relativeVec(fish.position()).x < 25, "it got to x = " + far[0]);
                    var registries = helper.getLevel().registryAccess();
                    helper.assertTrue(FacilityData.load(facility().data().save(new CompoundTag(), registries), registries).seaWalls().size() == 4, "not saved");
                    facility().tablets().perform(staff, TabletAction.SEA_GATE, gate.id());
                    helper.assertTrue(facility().data().seaWall(gate.id()).open(), "the gate stays closed");
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(fish.position()).x > 30, "does not go through the gate: " + helper.relativeVec(fish.position())))
                .thenExecute(() -> {
                    helper.setBlock(RING[0], Blocks.AIR);
                    helper.assertTrue(facility().buoys().walls().size() == 2, "a wall without its buoy: " + facility().buoys().walls());
                    drives[0] = false;
                    fish.discard();
                    PlayerGameTests.leave(helper, staff);
                    finish(helper);
                })
                .thenSucceed();
    }

    /** It is outside of its closed lagoon. Two drones swim behind it and lead it in. */
    @GameTest(template = "hall", batch = "sea_herd", timeoutTicks = 5000, skyAccess = true)
    public static void waterDronesBringASwimmerHome(GameTestHelper helper) {
        lake(helper);
        ContainmentArea lagoon = ring(helper);
        List<WaterDroneEntity> drones = List.of(helper.spawn(ModEntities.WATER_DRONE.get(), new BlockPos(5, 5, 5)), helper.spawn(ModEntities.WATER_DRONE.get(), new BlockPos(8, 5, 5)));
        Mob fish = spawn(helper, new BlockPos(33, 5, 32));
        UUID id = fish.getUUID();
        facility().register(fish, "Snapper");
        facility().assign(id, Optional.of(lagoon.id()));
        boolean[] wall = new boolean[1];
        boolean[] dry = new boolean[1];
        helper.onEachTick(() -> {
            wall[0] |= drones.stream().anyMatch(WaterDroneEntity::hasBarrier);
            dry[0] |= drones.stream().anyMatch(drone -> drone.tickCount > 40 && !drone.isInWater());
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "no alarm"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty(), "not home: %s, drones %s %s".formatted(helper.relativeVec(fish.position()),
                        drones.stream().map(drone -> helper.relativeVec(drone.position()) + drone.activity()).toList(), facility().security().incident(id).map(i -> i.crew().size()).orElse(0))))
                .thenIdle(100)
                .thenExecute(() -> {
                    Vec3 at = helper.relativeVec(fish.position());
                    helper.assertTrue(fish.isAlive() && at.x > 10 && at.x < 25 && at.z > 12 && at.z < 29, "is at " + at);
                    helper.assertTrue(wall[0], "never raised their wall");
                    helper.assertFalse(dry[0], "a drone left the water");
                    fish.discard();
                    finish(helper);
                })
                .thenSucceed();
    }

    /** Low on battery it docks at the bottom. Afterwards it goes around, and always in the water. */
    @GameTest(template = "hall", batch = "sea_patrol", timeoutTicks = 6000, skyAccess = true)
    public static void waterDroneChargesAndPatrols(GameTestHelper helper) {
        lake(helper);
        BlockPos dock = new BlockPos(30, 2, 30);
        helper.setBlock(dock, ModBlocks.WATER_DRONE_STATION.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        WaterDroneEntity drone = helper.spawn(ModEntities.WATER_DRONE.get(), new BlockPos(6, 6, 6));
        drone.setBattery(0.1F);
        double[] went = new double[1];
        boolean[] dry = new boolean[1];
        Vec3[] before = {drone.position()};
        List<BlockPos> route = List.of(helper.absolutePos(new BlockPos(6, 2, 32)), helper.absolutePos(new BlockPos(20, 2, 8)));
        boolean[] seen = new boolean[2];
        helper.onEachTick(() -> {
            went[0] += drone.position().distanceTo(before[0]);
            before[0] = drone.position();
            dry[0] |= drone.tickCount > 40 && !drone.isInWater();
            for (int i = 0; i < 2; i++) {
                seen[i] |= drone.order() == UnitOrder.PATROL && drone.position().distanceTo(Vec3.atBottomCenterOf(route.get(i))) < 4;
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(drone.stance() == RobotStance.CHARGING, "does not dock: %s at %s".formatted(drone.activity(), helper.relativeVec(drone.position()))))
                .thenExecute(() -> drone.setBattery(0.995F))
                .thenWaitUntil(() -> helper.assertTrue(drone.stance() == RobotStance.STANDING, "never leaves"))
                .thenExecute(() -> {
                    helper.assertTrue(drone.order(UnitOrder.ROUNDS, null), "refuses to go around");
                    went[0] = 0;
                })
                .thenIdle(900)
                .thenExecute(() -> {
                    helper.assertTrue(went[0] > 35, "swam only " + went[0]);
                    helper.assertTrue(drone.patrol(route), "refuses the route");
                })
                .thenWaitUntil(() -> helper.assertTrue(seen[0] && seen[1], "does not get to both places: " + helper.relativeVec(drone.position())))
                .thenExecute(() -> {
                    helper.assertFalse(dry[0], "it left the water");
                    finish(helper);
                })
                .thenSucceed();
    }

    /** With nobody at the wheel a boat lies on the water, and a submarine keeps its depth. */
    @GameTest(template = "hall", batch = "sea_boats", timeoutTicks = 600, skyAccess = true)
    public static void boatsFloatAndSubmarinesHover(GameTestHelper helper) {
        lake(helper);
        VehicleEntity boat = VehicleGameTests.car(helper, ModEntities.PATROL_BOAT.get(), new BlockPos(10, TOP - 2, 10));
        VehicleEntity deep = VehicleGameTests.car(helper, ModEntities.SUBMARINE.get(), new BlockPos(28, 4, 28));
        VehicleEntity high = VehicleGameTests.car(helper, ModEntities.SUBMARINE.get(), new BlockPos(10, TOP + 1, 30));
        ServerPlayer player = VehicleGameTests.rider(helper, AccessLevel.STAFF);
        double from = deep.getY();
        helper.startSequence()
                .thenIdle(200)
                .thenExecute(() -> {
                    double water = helper.absoluteVec(new Vec3(0, TOP + 8 / 9.0, 0)).y;
                    MantahCorp.LOGGER.info("The boat sits {} deep, a submarine at the surface {}", water - boat.getY(), water - high.getY());
                    helper.assertTrue(water - boat.getY() > 0.25 && water - boat.getY() < 0.7, "the boat is %.2f below the surface".formatted(water - boat.getY()));
                    helper.assertTrue(Math.abs(deep.getY() - from) < 0.3, "the submarine moved by " + (deep.getY() - from));
                    helper.assertTrue(water - high.getY() > 1.2 && water - high.getY() < 2.2, "the other one is %.2f below the surface".formatted(water - high.getY()));
                    helper.assertTrue(facility().chauffeur().drive(player, boat.getUUID(), boat.getX() + 10, null, boat.getZ()) == Chauffeur.Answer.BY_HAND, "drives by itself");
                    facility().convoys().arrange(player.getUUID(), List.of(boat.getUUID()));
                    helper.assertTrue(facility().convoys().members(player.getUUID()).isEmpty(), "a boat in a convoy");
                    player.startRiding(deep, true);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(player.getVehicle() == deep && player.getAirSupply() > player.getMaxAirSupply() - 40, "air %d, in %s".formatted(player.getAirSupply(), player.getVehicle()));
                    VehicleGameTests.leave(helper, player);
                    finish(helper);
                })
                .thenSucceed();
    }

    private static void lake(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 39, TOP + 1, 39)) {
            boolean wall = pos.getX() == 0 || pos.getZ() == 0 || pos.getX() == 39 || pos.getZ() == 39;
            if (wall || pos.getY() <= TOP) {
                helper.getLevel().setBlock(helper.absolutePos(pos), (wall ? Blocks.GLASS : Blocks.WATER).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    /** With a gate between the two in the east. Returns the area inside. */
    private static ContainmentArea ring(GameTestHelper helper) {
        for (int i = 0; i < RING.length; i++) {
            helper.setBlock(RING[i], i == 1 || i == 2 ? ModBlocks.GATE_BUOY.get() : ModBlocks.SEA_BUOY.get());
        }
        Optional<ContainmentArea> area = Optional.empty();
        for (int i = 0; i < RING.length; i++) {
            helper.assertTrue(area.isEmpty(), "closed too early");
            area = facility().buoys().connect(helper.getLevel(), helper.absolutePos(RING[i]), helper.absolutePos(RING[(i + 1) % RING.length]));
        }
        return area.orElse(null);
    }

    private static Mob spawn(GameTestHelper helper, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "megapiranha")), at);
    }

    private static void finish(GameTestHelper helper) {
        for (BlockPos pos : RING) {
            helper.setBlock(pos, Blocks.AIR);
        }
        BatchCleanup.reset(helper.getLevel());
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 39, TOP + 1, 39)) {
            helper.getLevel().setBlock(helper.absolutePos(pos), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private SeaGameTests() {}
}
