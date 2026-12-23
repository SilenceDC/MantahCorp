package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.UnitOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** The only entrance is on the far side of the dome, where nobody finds it by feeling along the glass. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DomeTravelGameTests {
    private static final BlockPos MIDDLE = new BlockPos(40, 2, 40);

    @GameTest(template = "field", batch = "dome_way_people", timeoutTicks = 5000, skyAccess = true)
    public static void robotsFollowThroughTheSmallAirlock(GameTestHelper helper) {
        List<SecurityRobot> robots = List.of(
                helper.spawn(ModEntities.BRAD.get(), new BlockPos(8, 2, 36)),
                helper.spawn(ModEntities.BRAD.get(), new BlockPos(8, 2, 40)),
                helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(8, 2, 44)),
                helper.spawn(ModEntities.DRONE.get(), new BlockPos(5, 2, 40)));
        inAndOut(helper, DomeEntrances.PEOPLE, robots);
    }

    @GameTest(template = "field", batch = "dome_way_large", timeoutTicks = 5000, skyAccess = true)
    public static void truckDrivesItselfThroughTheLargeAirlock(GameTestHelper helper) {
        inAndOut(helper, DomeEntrances.LARGE, List.of(helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(6, 2, 40))));
    }

    private static void inAndOut(GameTestHelper helper, DomeEntrances entrances, List<SecurityRobot> robots) {
        UUID id = build(helper, entrances);
        ServerPlayer leader = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, leader, 40, 40);
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> robots.forEach(robot -> helper.assertTrue(robot.order(UnitOrder.FOLLOW, leader.getUUID()), "refused")))
                .thenWaitUntil(() -> robots.forEach(robot -> helper.assertTrue(robot.distanceTo(leader) < 8, "not in: " + at(helper, robots))))
                .thenExecute(() -> PlayerGameTests.stand(helper, leader, 6, 40))
                .thenWaitUntil(() -> robots.forEach(robot -> helper.assertTrue(robot.distanceTo(leader) < 8, "not out: " + at(helper, robots))))
                .thenExecute(() -> {
                    PlayerGameTests.leave(helper, leader);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Nobody but the two of them: the B.R.A.D.-X drives it around the dome and through both gates. */
    @GameTest(template = "field", batch = "dome_way_home", timeoutTicks = 8000, skyAccess = true)
    public static void escapedDinosaurIsDrivenBackIntoTheDome(GameTestHelper helper) {
        UUID id = build(helper, DomeEntrances.LARGE);
        SecurityRobot brad = helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(4, 2, 40));
        Mob raptor = raptor(helper, new BlockPos(12, 2, 40));
        raptor.setNoAi(true);
        helper.setDayTime(4000);
        StringBuilder way = new StringBuilder();
        helper.onEachTick(() -> {
            if (raptor.tickCount % 200 == 0 && raptor.tickCount > 600) {
                way.append(at(helper, List.of(raptor, brad)).replaceAll("[a-z_]+ ", "")).append(FacilityEvents.facility().guide().describe(raptor.getUUID())).append(raptor.getNavigation().getPath() == null ? "-"
                        : raptor.getNavigation().getPath().getNextNodeIndex() + "/" + raptor.getNavigation().getPath()).append(dome(id).doors().stream().map(door -> facility().doors().isPassable(door) ? "O" : "x").toList()).append('\n');
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    raptor.setNoAi(false);
                    facility().register(raptor, "").orElseThrow();
                    facility().assign(raptor.getUUID(), dome(id).area());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isPresent(), "no alarm"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isEmpty(), way + "not home: " + at(helper, List.of(raptor, brad)) + "asleep " + FacilityEvents.GATEWAY.read(raptor).asleep()
                        + ", " + facility().security().incident(raptor.getUUID()).map(i -> i.crew().size() + " in the crew, " + i.state() + ", transport " + i.transportWanted()).orElse("") + ", robot " + brad.activity() + ", time " + helper.getLevel().getDayTime() % 24000 + ", " + FacilityEvents.GATEWAY.vitals(raptor)
                        + ", target " + raptor.getTarget() + ", doing " + raptor.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning)
                                .map(goal -> goal.getGoal().getClass().getSimpleName()).toList() + ", path " + raptor.getNavigation().getPath() + ", doors open "
                        + dome(id).doors().stream().map(door -> facility().doors().isOpen(door)).toList()))
                .thenExecute(() -> {
                    helper.assertTrue(dome(id).contains(raptor.position(), 1), "not in the dome");
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    @GameTest(template = "field", batch = "dome_way_chip", timeoutTicks = 4000, skyAccess = true)
    public static void controlledDinosaurFindsItsWayIn(GameTestHelper helper) {
        UUID id = build(helper, DomeEntrances.LARGE);
        Mob raptor = raptor(helper, new BlockPos(12, 2, 40));
        facility().mindControl().implant(raptor, true);
        facility().mindControl().stay(raptor.getUUID());
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    Vec3 to = helper.absoluteVec(Vec3.atBottomCenterOf(MIDDLE));
                    facility().mindControl().move(raptor.getUUID(), new FacilityPos(helper.getLevel().dimension().location().toString(), to.x, to.y, to.z));
                })
                .thenWaitUntil(() -> helper.assertTrue(raptor.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(MIDDLE))) < 4, "not in: " + at(helper, List.of(raptor))))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** The whole job without a person or a B.R.A.D.: out of its own dome, around it, and back with a patient. */
    @GameTest(template = "field", batch = "dome_way_truck", timeoutTicks = 6000, skyAccess = true)
    public static void truckLeavesTheDomeToFetchADinosaur(GameTestHelper helper) {
        UUID id = build(helper, DomeEntrances.LARGE);
        Mob raptor = raptor(helper, new BlockPos(10, 2, 40));
        raptor.setNoAi(true);
        TransporterEntity[] truck = new TransporterEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> truck[0] = helper.spawn(ModEntities.TRANSPORTER.get(), MIDDLE.offset(-4, 0, 4)))
                .thenIdle(20)
                .thenExecute(() -> {
                    raptor.setNoAi(false);
                    FacilityEvents.GATEWAY.tranquilize(raptor, 2400);
                    facility().register(raptor, "").orElseThrow();
                    facility().transfer(raptor.getUUID(), dome(id).area().orElseThrow());
                })
                .thenWaitUntil(() -> helper.assertTrue(truck[0].cargo().isPresent(), "not loaded: " + at(helper, List.of(raptor, truck[0]))))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isEmpty() && truck[0].cargo().isEmpty(), "not home: " + at(helper, List.of(raptor, truck[0]))))
                .thenExecute(() -> {
                    helper.assertTrue(dome(id).contains(raptor.position(), 1), "not in the dome");
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    // --- Helpers ---

    private static UUID build(GameTestHelper helper, DomeEntrances entrances) {
        facility().domes().build(helper.getLevel(), helper.absolutePos(MIDDLE), "Far", new DomeShape(16, 16), Direction.EAST, entrances, false, false);
        return facility().domes().byName("Far").orElseThrow().id();
    }

    private static Mob raptor(GameTestHelper helper, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")), at);
    }

    private static void ready(GameTestHelper helper, UUID id) {
        helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "still building");
    }

    /** Where everybody is, counted from the middle of the dome. */
    private static String at(GameTestHelper helper, List<? extends Entity> who) {
        StringBuilder text = new StringBuilder();
        for (Entity entity : who) {
            Vec3 at = entity.position().subtract(helper.absoluteVec(Vec3.atBottomCenterOf(MIDDLE)));
            text.append("%s %.0f, %.0f, %.0f; ".formatted(entity.getType().toShortString(), at.x, at.y, at.z));
        }
        return text.toString();
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private DomeTravelGameTests() {}
}
