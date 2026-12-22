package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.ChargingStationBlock;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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

/** Flight, docking, and containing real Jurassic Reborn dinosaurs. Each incident has its own batch. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DroneGameTests {
    private static final String FLIGHT = "drone_flight";

    @GameTest(template = "empty", batch = FLIGHT, timeoutTicks = 500)
    public static void takesOffHoversAndLandsToStandBy(GameTestHelper helper) {
        DroneEntity drone = spawn(helper, 8, 8);
        Vec3[] hover = new Vec3[1];
        double[] drift = new double[1];
        helper.onEachTick(() -> {
            if (hover[0] != null) {
                drift[0] = Math.max(drift[0], drone.position().distanceTo(hover[0]));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(height(helper, drone) > 1, "still on the ground"))
                .thenIdle(60)
                .thenExecute(() -> hover[0] = drone.position())
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(drift[0] < 0.3, "drifted %.2f blocks".formatted(drift[0]));
                    hover[0] = null;
                    drone.order(UnitOrder.STANDBY, null);
                })
                .thenWaitUntil(() -> helper.assertTrue(drone.onGround() && !drone.isAirborne(), "did not land"))
                .thenExecute(() -> drone.order(UnitOrder.STAY, null))
                .thenWaitUntil(() -> helper.assertTrue(height(helper, drone) > 1, "did not take off again"))
                .thenExecute(() -> drone.setBattery(0))
                .thenWaitUntil(() -> helper.assertTrue(drone.onGround() && drone.stance() == RobotStance.OFF, "still flies without power"))
                .thenExecute(() -> helper.assertTrue(drone.getHealth() == drone.getMaxHealth(), "it crashed"))
                .thenSucceed();
    }

    /** The wall reaches the ceiling and has one opening, off to the side. */
    @GameTest(template = "empty", batch = FLIGHT, timeoutTicks = 1500)
    public static void patrolFindsTheOpeningInAWall(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(8, 2, 0, 8, 7, 15)) {
            boolean opening = pos.getZ() >= 11 && pos.getZ() <= 13 && pos.getY() <= 4;
            if (!opening) {
                helper.setBlock(pos.immutable(), Blocks.STONE);
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(0, 7, 0, 15, 7, 15)) {
            helper.setBlock(pos.immutable(), Blocks.GLASS);
        }
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 15, 6, 15)) {
            if (pos.getX() == 0 || pos.getZ() == 0 || pos.getX() == 15 || pos.getZ() == 15) {
                helper.setBlock(pos.immutable(), Blocks.GLASS);
            }
        }
        DroneEntity drone = spawn(helper, 3, 3);
        drone.patrol(List.of(helper.absolutePos(new BlockPos(3, 2, 3)), helper.absolutePos(new BlockPos(12, 2, 3))));
        helper.runAfterDelay(70, () -> {
            StringBuilder probe = new StringBuilder();
            var range = drone.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
            double normal = range.getValue();
            for (double reach : new double[]{normal, 200}) {
                range.setBaseValue(reach);
                for (float effort : new float[]{1, 5, 50}) {
                    drone.getNavigation().setMaxVisitedNodesMultiplier(effort);
                    probe.append("\nServer load probe, range ").append(reach).append(" effort ").append(effort).append(": ");
                    for (BlockPos to : List.of(new BlockPos(4, 4, 12), new BlockPos(7, 4, 11), new BlockPos(7, 3, 11), new BlockPos(7, 2, 11), new BlockPos(7, 3, 12), new BlockPos(8, 3, 11), new BlockPos(9, 3, 11), new BlockPos(12, 3, 11), new BlockPos(12, 5, 8), new BlockPos(12, 5, 3))) {
                        var way = drone.getNavigation().createPath(helper.absolutePos(to), 0);
                        probe.append(way == null ? "null " : way.canReach() ? way.getNodeCount() + " " : "no ");
                    }
                }
            }
            range.setBaseValue(normal);
            drone.getNavigation().setMaxVisitedNodesMultiplier(5);
            MantahCorp.LOGGER.info("Server load probe at {}{}", drone.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO))), probe);
        });
        helper.startSequence()
                .thenWaitUntil(() -> assertAbove(helper, drone, 12, 3))
                .thenWaitUntil(() -> assertAbove(helper, drone, 3, 3))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = FLIGHT, timeoutTicks = 3600)
    public static void tiredDroneDocksChargesAndReturns(GameTestHelper helper) {
        BlockPos station = new BlockPos(12, 2, 12);
        helper.setBlock(station, ModBlocks.DRONE_STATION.get());
        helper.setBlock(new BlockPos(5, 2, 12), ModBlocks.BRAD_STATION.get());
        DroneEntity drone = spawn(helper, 3, 3);
        helper.startSequence()
                .thenIdle(60)
                .thenExecute(() -> drone.setBattery(0.2F))
                .thenWaitUntil(() -> helper.assertTrue(drone.stance() == RobotStance.CHARGING, "not docked"))
                .thenIdle(40)
                .thenExecute(() -> {
                    Vec3 pad = helper.absoluteVec(Vec3.atBottomCenterOf(station));
                    helper.assertTrue(drone.position().distanceTo(pad) < 0.25, "not on the pad");
                    helper.assertBlockProperty(station, ChargingStationBlock.CHARGING, true);
                    helper.assertTrue(!drone.isAirborne(), "the rotors still turn");
                })
                .thenWaitUntil(() -> helper.assertTrue(drone.batteryLevel() >= 0.95F, "not full"))
                .thenWaitUntil(() -> helper.assertTrue(height(helper, drone) > 1 && horizontal(helper, drone, 3, 3) < 1.5, "not back at its post"))
                .thenExecute(() -> helper.assertBlockProperty(station, ChargingStationBlock.CHARGING, false))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = FLIGHT, timeoutTicks = 500)
    public static void followsAPersonFromAbove(GameTestHelper helper) {
        DroneEntity drone = spawn(helper, 2, 2);
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, player, 13, 13);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> drone.order(UnitOrder.FOLLOW, player.getUUID()))
                .thenWaitUntil(() -> helper.assertTrue(drone.distanceTo(player) < 6.5, "%.1f blocks behind".formatted(drone.distanceTo(player))))
                .thenExecute(() -> {
                    helper.assertTrue(height(helper, drone) > 1, "it dragged along the ground");
                    PlayerGameTests.leave(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "drone_raptor", timeoutTicks = 2400)
    public static void fourDronesBringARaptorHome(GameTestHelper helper) {
        bringHome(helper, "velociraptor", 4);
    }

    @GameTest(template = "empty", batch = "drone_triceratops", timeoutTicks = 2400)
    public static void fourDronesBringATriceratopsHome(GameTestHelper helper) {
        bringHome(helper, "triceratops", 4);
    }

    @GameTest(template = "empty", batch = "drone_three", timeoutTicks = 2400)
    public static void threeDronesCloseTheGapOfALostOne(GameTestHelper helper) {
        bringHome(helper, "velociraptor", 3);
    }

    /** It walks with its own AI. With three drones, a fourth is there at first and is destroyed on the way. */
    private static void bringHome(GameTestHelper helper, String species, int drones) {
        Facility facility = facility();
        List<DroneEntity> ring = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ring.add(spawn(helper, 13, 2 + i * 3));
        }
        Mob dinosaur = escaped(helper, species);
        UUID id = dinosaur.getUUID();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ring.stream().allMatch(DroneEntity::hasBarrier), "ring is open: "
                        + ring.stream().map(d -> "%.1f".formatted(d.distanceTo(dinosaur))).toList()))
                .thenExecute(() -> {
                    helper.assertTrue(ring.stream().map(DroneEntity::linked).distinct().count() == 4, "the barriers do not form a ring");
                    helper.assertTrue(ring.stream().allMatch(d -> d.linked() != d), "linked to itself");
                    if (drones == 3) {
                        ring.removeLast().kill();
                        dinosaur.setNoAi(true); // So it is not home before the gap has closed.
                    } else {
                        dinosaur.setNoAi(false);
                    }
                })
                .thenIdle(drones == 3 ? 5 : 0)
                .thenWaitUntil(() -> helper.assertTrue(drones == 4 || ring.stream().allMatch(DroneEntity::hasBarrier)
                        && ring.stream().map(DroneEntity::linked).distinct().count() == 3, "the gap stayed open"))
                .thenExecute(() -> dinosaur.setNoAi(false))
                .thenWaitUntil(() -> helper.assertTrue(facility.security().incident(id).isEmpty(),
                        species + " is at " + helper.relativePos(dinosaur.blockPosition())))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(dinosaur.isAlive() && !FacilityEvents.GATEWAY.read(dinosaur).carcass(), "it died");
                    helper.assertTrue(ring.stream().noneMatch(d -> d.hasBarrier() || d.isAlert()), "the ring did not break up");
                    cleanUp(id);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "drone_gas", timeoutTicks = 1200)
    public static void gasStopsADinosaurThatHuntsAPerson(GameTestHelper helper) {
        for (int i = 0; i < 4; i++) {
            spawn(helper, 13, 2 + i * 3);
        }
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, player, 8, 14);
        Mob raptor = escaped(helper, "velociraptor");
        float[] before = {raptor.getHealth()};
        helper.onEachTick(() -> {
            if (raptor.isAlive() && player.isAlive() && raptor.getTarget() != player) {
                raptor.setTarget(player);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(FacilityEvents.GATEWAY.read(raptor).asleep(), "still awake"))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.getHealth() >= before[0], "the gas hurt it");
                    helper.assertTrue(facility().data().log().stream().anyMatch(e -> e.key().endsWith(".sedated") && e.args().getFirst().startsWith("DRONE")), "not logged");
                    PlayerGameTests.leave(helper, player);
                    cleanUp(raptor.getUUID());
                    raptor.discard();
                })
                .thenSucceed();
    }

    /** Reports the average server tick with a growing number of patrolling drones. */
    @GameTest(template = "empty", batch = "drone_load", timeoutTicks = 1500)
    public static void serverLoadStaysLowWithDrones(GameTestHelper helper) {
        List<DroneEntity> drones = new ArrayList<>();
        List<Double> results = new ArrayList<>();
        var sequence = helper.startSequence();
        for (int count : new int[]{0, 4, 20}) {
            sequence.thenExecute(() -> {
                while (drones.size() < count) {
                    int i = drones.size();
                    DroneEntity drone = spawn(helper, 2 + i % 5 * 3, 2 + i / 5 * 3);
                    drone.patrol(List.of(drone.blockPosition(), helper.absolutePos(new BlockPos(13 - i % 5 * 3, 2, 13 - i / 5 * 3))));
                    drones.add(drone);
                }
            }).thenIdle(220).thenExecute(() -> results.add(helper.getLevel().getServer().getAverageTickTimeNanos() / 1e6));
        }
        sequence.thenExecute(() -> {
            MantahCorp.LOGGER.info("Server load, ms per tick (50 is the limit) with 0, 4, 20 patrolling drones: {}",
                    results.stream().map("%.2f"::formatted).toList());
            helper.assertTrue(results.getLast() - results.getFirst() < 12, "20 drones cost too much: " + results);
        }).thenSucceed();
    }

    /** Registered to an area in one corner and standing in the open, frozen until the test lets it go. */
    private static Mob escaped(GameTestHelper helper, String species) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species));
        Mob dinosaur = (Mob) helper.spawn(type, new BlockPos(9, 2, 9));
        dinosaur.setNoAi(true);
        UUID id = dinosaur.getUUID();
        BlockPos from = helper.absolutePos(new BlockPos(0, 0, 0));
        BlockPos to = helper.absolutePos(new BlockPos(5, 7, 5));
        ContainmentArea area = ContainmentArea.between(id, "Drones " + id, helper.getLevel().dimension().location().toString(),
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        facility().register(dinosaur, "Loose " + species);
        facility().addArea(area);
        facility().assign(id, Optional.of(id));
        return dinosaur;
    }

    private static void cleanUp(UUID id) {
        facility().removeArea(id);
        facility().unregister(id);
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private static DroneEntity spawn(GameTestHelper helper, int x, int z) {
        return helper.spawn(ModEntities.DRONE.get(), new BlockPos(x, 2, z));
    }

    private static double height(GameTestHelper helper, DroneEntity drone) {
        return drone.getY() - helper.absolutePos(new BlockPos(0, 2, 0)).getY();
    }

    private static double horizontal(GameTestHelper helper, DroneEntity drone, int x, int z) {
        return drone.position().subtract(helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(x, 2, z)))).horizontalDistance();
    }

    private static void assertAbove(GameTestHelper helper, DroneEntity drone, int x, int z) {
        helper.assertTrue(horizontal(helper, drone, x, z) < 2, "%.1f blocks from its waypoint, at %s, following %s".formatted(
                horizontal(helper, drone, x, z), drone.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO))), route(helper, drone)));
    }

    private static String route(GameTestHelper helper, DroneEntity drone) {
        var path = drone.getNavigation().getPath();
        return path == null ? "no path" : "%s of %s, reaches %s: %s".formatted(path.getNextNodeIndex(), path.getNodeCount(), path.canReach(),
                java.util.stream.IntStream.range(0, path.getNodeCount()).mapToObj(i -> path.getNodePos(i).subtract(helper.absolutePos(BlockPos.ZERO)).toShortString()).toList());
    }

    private DroneGameTests() {}
}
