package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.CenterOrder;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.Fences;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.infrastructure.StorageBayBlock;
import com.silencedc.mantahcorp.infrastructure.StorageBayBlockEntity;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Security barriers, storage bays, rounds, and the transport of a dinosaur that flies. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class QualityGameTests {
    // --- Barriers ---

    /** It is down until something escapes, holds a loose raptor back, and goes down when the raptor is home. */
    @GameTest(template = "empty", batch = "barrier_escape", timeoutTicks = 1500)
    public static void barrierHoldsAnEscapedDinosaurBack(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos at = new BlockPos(0, 2, 8);
        barrier(helper, at, new BlockPos(15, 7, 8));
        Mob[] raptor = new Mob[1];
        helper.startSequence()
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(() -> {
                    raptor[0] = dinosaur(helper, "velociraptor", new BlockPos(7, 2, 3));
                    raptor[0].setNoAi(true); // Or it is through before anybody notices.
                    assign(helper, raptor[0], new BlockPos(0, 0, 10), new BlockPos(15, 7, 15));
                })
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.CLOSED))
                .thenExecute(() -> raptor[0].setNoAi(false))
                .thenExecuteFor(300, () -> helper.assertTrue(raptor[0].getZ() < helper.absolutePos(at).getZ() + 0.5, "the raptor got through"))
                .thenExecute(() -> {
                    Vec3 home = helper.absoluteVec(new Vec3(7.5, 2, 13));
                    raptor[0].teleportTo(home.x, home.y, home.z);
                })
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Raised by a lockdown, it still goes down for a robot and closes behind it. */
    @GameTest(template = "empty", batch = "barrier_lockdown", timeoutTicks = 1200)
    public static void barrierLetsRobotsThroughInALockdown(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos at = new BlockPos(0, 2, 8);
        barrier(helper, at, new BlockPos(15, 5, 8));
        facility().setLockdown(true, "Test");
        BradEntity[] brad = new BradEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.CLOSED))
                .thenExecute(() -> {
                    brad[0] = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 2));
                    brad[0].patrol(List.of(helper.absolutePos(new BlockPos(10, 2, 14)), helper.absolutePos(new BlockPos(6, 2, 14))));
                })
                .thenWaitUntil(() -> helper.assertTrue(brad[0].getZ() > helper.absolutePos(at).getZ() + 3, "still in front of the barrier"))
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.CLOSED))
                .thenExecute(() -> facility().setLockdown(false, "Test"))
                .thenWaitUntil(() -> assertPhase(helper, at, DoorPhase.OPEN))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    // --- Storage bays ---

    /** Stored, saved, loaded and called out by the tablet, it is still the same robot. */
    @GameTest(template = "empty", batch = "storage", timeoutTicks = 400)
    public static void storedRobotKeepsItsIdentity(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos at = new BlockPos(7, 2, 7);
        helper.setBlock(at, ModBlocks.STORAGE_BAY.get());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(9, 2, 7));
        UUID id = brad.getUUID();
        ServerPlayer officer = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        PlayerGameTests.stand(helper, officer, 7, 4);
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    brad.setBattery(0.6F);
                    facility().renameUnit(id, "Old Friend");
                    helper.useBlock(at, officer);
                    helper.assertBlockProperty(at, StorageBayBlock.STORED, 1);
                    helper.assertTrue(brad.isRemoved(), "still standing there");
                    helper.assertTrue(facility().data().unit(id) != null && facility().data().unit(id).name().equals("Old Friend"), "its record is gone");
                    helper.assertTrue(facility().storage().isStored(id), "nobody knows where it is");
                    StorageBayBlockEntity bay = helper.getBlockEntity(at);
                    CompoundTag saved = bay.saveWithoutMetadata(helper.getLevel().registryAccess());
                    bay.loadWithComponents(saved, helper.getLevel().registryAccess());
                    helper.assertTrue(bay.units().equals(List.of(id)), "not saved");
                })
                .thenIdle(5)
                .thenExecute(() -> facility().tablets().perform(officer, TabletAction.ORDER_FOLLOW, id))
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertBlockProperty(at, StorageBayBlock.STORED, 0);
                    Entity out = helper.getLevel().getEntity(id);
                    helper.assertTrue(out instanceof BradEntity, "it did not come out");
                    BradEntity same = (BradEntity) out;
                    helper.assertTrue(same.order() == UnitOrder.FOLLOW, "it did not take the order");
                    helper.assertTrue(Math.abs(same.batteryLevel() - 0.6F) < 0.05F, "its battery changed to " + same.batteryLevel());
                    helper.assertTrue(facility().data().unit(id).name().equals("Old Friend"), "it forgot its name");
                    PlayerGameTests.leave(helper, officer);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "storage_full", timeoutTicks = 200)
    public static void bayTakesFourAndLosesNobody(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos at = new BlockPos(7, 2, 7);
        helper.setBlock(at, ModBlocks.STORAGE_BAY.get());
        List<SecurityRobot> robots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            BlockPos place = new BlockPos(2 + 2 * i, 2, 11);
            robots.add(i == 4 ? helper.spawn(ModEntities.BRAD_X.get(), place) : helper.spawn(ModEntities.DRONE.get(), place));
        }
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(7, 2, 3));
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    BlockPos bay = helper.absolutePos(at);
                    helper.assertTrue(facility().storage().store(helper.getLevel(), bay, truck).equals("not_this"), "it took a truck");
                    for (int i = 0; i < 5; i++) {
                        String answer = facility().storage().store(helper.getLevel(), bay, robots.get(i));
                        helper.assertTrue(answer.equals(i < 4 ? "stored" : "full"), "robot " + i + ": " + answer);
                    }
                    helper.setBlock(at, Blocks.AIR); // Broken.
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    for (SecurityRobot robot : robots) {
                        helper.assertTrue(helper.getLevel().getEntity(robot.getUUID()) instanceof SecurityRobot, "one is lost");
                    }
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Nobody is on duty when a raptor gets loose. The bay sends its robots, and takes them back when it is over. */
    @GameTest(template = "hall", batch = "storage_help", timeoutTicks = 4000, skyAccess = true)
    public static void bayHelpsWithAnEscape(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos at = new BlockPos(6, 2, 32);
        helper.setBlock(at, ModBlocks.STORAGE_BAY.get());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(9, 2, 34));
        UUID unit = brad.getUUID();
        Mob[] raptor = new Mob[1];
        UUID[] id = new UUID[1];
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(facility().storage().store(helper.getLevel(), helper.absolutePos(at), brad).equals("stored"), "not stored");
                    raptor[0] = dinosaur(helper, "velociraptor", new BlockPos(8, 2, 8));
                    id[0] = assign(helper, raptor[0], new BlockPos(24, 0, 0), new BlockPos(39, 17, 39));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().assignmentOf(unit).isPresent(), "nobody came out to help"))
                .thenExecute(() -> {
                    helper.assertBlockProperty(at, StorageBayBlock.STORED, 0);
                    facility().unregister(id[0]);
                    raptor[0].discard();
                })
                .thenWaitUntil(() -> helper.assertBlockProperty(at, StorageBayBlock.STORED, 1))
                .thenExecute(() -> helper.assertTrue(facility().storage().isStored(unit), "somebody else is in there"))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    // --- Rounds ---

    /** Two robots share the places that need looking after, without being told where they are. */
    @GameTest(template = "hall", batch = "rounds", timeoutTicks = 3000, skyAccess = true)
    public static void robotsLookAfterTheFacilityByThemselves(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        List<BlockPos> cabinets = List.of(new BlockPos(4, 2, 4), new BlockPos(34, 2, 5), new BlockPos(5, 2, 33), new BlockPos(33, 2, 34), new BlockPos(20, 2, 20));
        cabinets.forEach(pos -> helper.setBlock(pos, ModBlocks.MEDICAL_CABINET.get()));
        List<BradEntity> brads = List.of(helper.spawn(ModEntities.BRAD.get(), new BlockPos(18, 2, 12)), helper.spawn(ModEntities.BRAD.get(), new BlockPos(22, 2, 12)));
        boolean[] seen = new boolean[cabinets.size()];
        boolean[] worked = new boolean[2];
        helper.onEachTick(() -> {
            for (int i = 0; i < seen.length; i++) {
                for (int b = 0; b < 2; b++) {
                    if (brads.get(b).position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(cabinets.get(i)))) < 4.5) {
                        seen[i] = true;
                        worked[b] = true;
                    }
                }
            }
        });
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> brads.forEach(brad -> helper.assertTrue(brad.order(UnitOrder.ROUNDS, null), "refused")))
                .thenWaitUntil(() -> {
                    for (int i = 0; i < seen.length; i++) {
                        helper.assertTrue(seen[i], "nobody was at " + cabinets.get(i));
                    }
                    helper.assertTrue(worked[0] && worked[1], "only one of them works");
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    // --- Dinosaurs that fly ---

    @GameTest(template = "hall", batch = "flying_transport", timeoutTicks = 4000, skyAccess = true)
    public static void sleepingPteranodonIsFetchedByTruck(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(8, 2, 30));
        helper.spawn(ModEntities.BRAD.get(), new BlockPos(8, 2, 27)).drive(truck);
        Mob pteranodon = dinosaur(helper, "pteranodon", new BlockPos(10, 2, 8));
        UUID id = assign(helper, pteranodon, new BlockPos(24, 0, 0), new BlockPos(39, 17, 39));
        FacilityEvents.GATEWAY.tranquilize(pteranodon, 1200);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(truck.cargo().isPresent(), "not loaded, truck at " + truck.position()))
                .thenWaitUntil(() -> helper.assertTrue(truck.cargo().isEmpty() && facility().isAtHome(id, pteranodon.position()), "not home"))
                .thenExecute(() -> helper.assertTrue(pteranodon.isAlive() && FacilityEvents.GATEWAY.read(pteranodon).asleep(), "not put down asleep"))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    // --- Walls of drones ---

    /** An open wall across the hall. A raptor is pushed against it again and again, and a B.R.A.D. walks through. */
    @GameTest(template = "hall", batch = "wall_open", timeoutTicks = 2400, skyAccess = true)
    public static void wallOfDronesStopsOnlyDinosaurs(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        List<DroneEntity> drones = drones(helper, 6);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(20, 2, 8));
        List<Vec3> line = List.of(ground(helper, 1, 20), ground(helper, 38, 20));
        double wall = ground(helper, 1, 20).z;
        Mob[] raptor = new Mob[1];
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    List<Vec3> zigzag = List.of(ground(helper, 1, 5), ground(helper, 38, 10), ground(helper, 1, 15), ground(helper, 38, 20));
                    Fences.Answer few = facility().fences().raise(helper.getLevel(), zigzag, drones, line.getFirst());
                    helper.assertTrue(few.result() == Fences.Result.TOO_FEW && few.drones() == 10 && few.limit() == 6, "six drones for 112 blocks: " + few);
                    Fences.Answer helped = facility().fences().raise(helper.getLevel(), line, drones.subList(0, 2), line.getFirst());
                    helper.assertTrue(helped.result() == Fences.Result.RAISED && helped.drones() == 4, "nobody helps two drones with 37 blocks: " + helped);
                    Fences.Answer huge = facility().fences().raise(helper.getLevel(), List.of(line.getFirst(), line.getFirst().add(1000, 0, 0)), drones, line.getFirst());
                    helper.assertTrue(huge.result() == Fences.Result.TOO_LONG, "a thousand blocks: " + huge);
                    Fences.Answer all = facility().fences().raise(helper.getLevel(), line, drones, line.getFirst());
                    helper.assertTrue(all.result() == Fences.Result.RAISED && all.drones() == 6, "refused: " + all);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 5, "sides up: " + facility().fences().links(helper.getLevel())))
                .thenExecute(() -> raptor[0] = dinosaur(helper, "velociraptor", new BlockPos(24, 2, 14)))
                .thenExecuteFor(200, () -> {
                    if (raptor[0].getX() < helper.absolutePos(new BlockPos(6, 2, 0)).getX() || raptor[0].getX() > helper.absolutePos(new BlockPos(34, 2, 0)).getX()) {
                        raptor[0].teleportTo(helper.absolutePos(new BlockPos(20, 2, 14)).getX(), raptor[0].getY(), wall - 5);
                    }
                    raptor[0].setDeltaMovement(0, raptor[0].getDeltaMovement().y, 0.6);
                    // Seen in the middle of a tick, one step before the wall puts it back. Once through, the push would carry it on.
                    helper.assertTrue(raptor[0].getZ() < wall + 1, "the raptor got through, " + (raptor[0].getZ() - wall));
                })
                .thenIdle(1)
                .thenExecute(() -> helper.assertTrue(raptor[0].getZ() < wall, "the raptor is behind the wall"))
                .thenExecute(() -> {
                    Vec3 behind = ground(helper, 20, 24);
                    brad.teleportTo(behind.x, behind.y, behind.z);
                    Vec3 before = ground(helper, 20, 16);
                    raptor[0].teleportTo(before.x, before.y, before.z);
                    helper.assertTrue(facility().fences().protects(raptor[0], brad), "it could bite through the barrier");
                    float health = brad.getHealth();
                    brad.hurt(helper.getLevel().damageSources().mobAttack(raptor[0]), 5);
                    helper.assertTrue(brad.getHealth() == health, "it was hurt through the barrier");
                    raptor[0].discard();
                    brad.patrol(List.of(helper.absolutePos(new BlockPos(20, 2, 12)), helper.absolutePos(new BlockPos(20, 2, 11))));
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.getZ() < wall - 3, "the B.R.A.D. cannot get through"))
                .thenExecute(() -> drones.forEach(drone -> drone.order(UnitOrder.STAY, null)))
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 0 && drones.stream().noneMatch(DroneEntity::hasBarrier), "still up"))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Free drones come when nobody is chosen. One is lost, and the others close the gap around a hunting raptor. */
    @GameTest(template = "hall", batch = "wall_closed", timeoutTicks = 2400, skyAccess = true)
    public static void closedWallKeepsARaptorInside(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        List<DroneEntity> drones = drones(helper, 7);
        ServerPlayer officer = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        PlayerGameTests.stand(helper, officer, 38, 38);
        Mob[] raptor = new Mob[1];
        int[][] corners = {{12, 12}, {26, 12}, {26, 26}, {12, 26}, {12, 13}};
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> facility().center().order(officer, CenterOrder.places(CenterOrder.Kind.BARRIER, List.of(),
                        Arrays.stream(corners).map(c -> helper.absolutePos(new BlockPos(c[0], 2, c[1]))).toList())))
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 7, "sides up: " + facility().fences().links(helper.getLevel())))
                .thenExecute(() -> {
                    CompoundTag saved = new CompoundTag();
                    drones.getFirst().addAdditionalSaveData(saved);
                    DroneEntity copy = ModEntities.DRONE.get().create(helper.getLevel());
                    copy.readAdditionalSaveData(saved);
                    helper.assertTrue(copy.order() == UnitOrder.BARRIER && copy.isWallClosed() && copy.wallCorners().equals(drones.getFirst().wallCorners()), "the shape is not saved");
                    raptor[0] = dinosaur(helper, "velociraptor", new BlockPos(19, 2, 19));
                    helper.spawn(EntityType.COW, new BlockPos(19, 2, 6));
                    helper.spawn(EntityType.COW, new BlockPos(32, 2, 19));
                })
                .thenExecuteFor(300, () -> assertInside(helper, raptor[0]))
                .thenExecute(() -> helper.assertTrue(drones.stream().allMatch(drone -> drone.getHealth() == drone.getMaxHealth()), "the wall harms its drones"))
                .thenExecute(() -> drones.getLast().discard())
                .thenExecuteFor(300, () -> assertInside(helper, raptor[0]))
                .thenExecute(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 6, "the gap is open: " + facility().fences().links(helper.getLevel())))
                .thenExecute(() -> {
                    raptor[0].discard();
                    PlayerGameTests.leave(helper, officer);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    private static void assertInside(GameTestHelper helper, Mob raptor) {
        Vec3 from = ground(helper, 12, 12);
        Vec3 to = ground(helper, 26, 26);
        helper.assertTrue(raptor.isAlive() && raptor.getX() > from.x - 1 && raptor.getX() < to.x + 1 && raptor.getZ() > from.z - 1 && raptor.getZ() < to.z + 1,
                "the raptor got out, alive " + raptor.isAlive() + ", at " + raptor.position().subtract(from) + ", links " + facility().fences().links(helper.getLevel()));
    }

    private static List<DroneEntity> drones(GameTestHelper helper, int count) {
        List<DroneEntity> drones = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            drones.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(4 + 4 * i, 2, 35)));
        }
        return drones;
    }

    private static Vec3 ground(GameTestHelper helper, int x, int z) {
        return helper.absoluteVec(new Vec3(x + 0.5, 2, z + 0.5));
    }

    // --- Helpers ---

    private static void barrier(GameTestHelper helper, BlockPos from, BlockPos to) {
        Block block = ModBlocks.SECURITY_BARRIER.get();
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
        helper.assertTrue(result.equals("connected_door"), "got " + result);
    }

    private static void assertPhase(GameTestHelper helper, BlockPos at, DoorPhase phase) {
        helper.assertBlockProperty(at, DoorBlock.PHASE, phase);
    }

    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        helper.setDayTime(4000);
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static UUID assign(GameTestHelper helper, Mob dinosaur, BlockPos from, BlockPos to) {
        UUID id = dinosaur.getUUID();
        BlockPos a = helper.absolutePos(from);
        BlockPos b = helper.absolutePos(to);
        facility().register(dinosaur, "Test " + dinosaur.getType().toShortString());
        facility().addArea(ContainmentArea.between(id, "Quality " + id, helper.getLevel().dimension().location().toString(),
                a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        facility().assign(id, Optional.of(id));
        return id;
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private QualityGameTests() {}
}
