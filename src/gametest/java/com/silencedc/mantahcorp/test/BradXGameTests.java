package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradXEntity;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;
import java.util.UUID;

@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BradXGameTests {
    private static final String GUARDS = "guards";

    /** A raptor with its own will is loose. The robot drives it home and lets it be. */
    @GameTest(template = "empty", batch = "escort", timeoutTicks = 2400)
    public static void bradXDrivesADinosaurHome(GameTestHelper helper) {
        Facility facility = FacilityEvents.facility();
        BradXEntity robot = spawn(helper, 2, 7);
        Mob raptor = raptor(helper, new BlockPos(12, 2, 12));
        UUID id = raptor.getUUID();
        BlockPos from = helper.absolutePos(new BlockPos(9, 0, 9));
        BlockPos to = helper.absolutePos(new BlockPos(15, 7, 15));
        ContainmentArea area = ContainmentArea.between(id, "Escort " + id, helper.getLevel().dimension().location().toString(),
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        float[] before = new float[1];
        facility.register(raptor, "Escorted raptor");
        facility.addArea(area);
        facility.assign(id, Optional.of(area.id()));
        helper.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    Vec3 out = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(3, 2, 3)));
                    raptor.moveTo(out.x, out.y, out.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility.security().assignmentOf(robot.unitId()).isPresent(), "not sent"))
                .thenExecute(() -> {
                    before[0] = raptor.getHealth();
                    raptor.setNoAi(false);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility.security().incident(id).isEmpty(),
                        "not home: raptor at %s, robot at %s".formatted(helper.relativePos(raptor.blockPosition()), helper.relativePos(robot.blockPosition()))))
                .thenExecute(() -> {
                    helper.assertTrue(area.contains(FacilityEvents.GATEWAY.read(raptor).position()), "closed while outside");
                    helper.assertTrue(raptor.getHealth() >= before[0], "hurt: %s to %s".formatted(before[0], raptor.getHealth()));
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(raptor.goalSelector.getAvailableGoals().stream()
                            .noneMatch(goal -> goal.getPriority() < 0 && goal.isRunning()), "still driven");
                    helper.assertTrue(!robot.isAlert(), "still on alert");
                    raptor.setNoAi(true);
                    facility.removeArea(area.id());
                    facility.unregister(id);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = GUARDS, timeoutTicks = 600)
    public static void bradXDefendsThePersonItEscorts(GameTestHelper helper) {
        BradXEntity robot = spawn(helper, 3, 3);
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        Mob attacker = (Mob) helper.spawn(EntityType.HUSK, new BlockPos(12, 2, 12));
        attacker.setNoAi(true);
        attacker.setPersistenceRequired();
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> PlayerGameTests.use(player, robot, ItemStack.EMPTY))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(attacker.isAlive() && !robot.isAlert(), "attacked before there was a threat");
                    attacker.setTarget(player);
                })
                .thenWaitUntil(() -> helper.assertTrue(attacker.hasEffect(ModEffects.ELECTRIFIED), "not electrified"))
                .thenExecute(() -> helper.assertTrue(robot.distanceTo(attacker) > 3, "it had to touch the attacker"))
                .thenWaitUntil(() -> helper.assertTrue(!attacker.isAlive(), "the attacker is still standing"))
                .thenExecute(() -> PlayerGameTests.leave(helper, player))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = GUARDS, timeoutTicks = 600)
    public static void bradXSedatesDinosaursInsteadOfHurtingThem(GameTestHelper helper) {
        BradXEntity robot = spawn(helper, 3, 3);
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        Mob raptor = raptor(helper, new BlockPos(12, 2, 12));
        float[] before = new float[1];
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    PlayerGameTests.use(player, robot, ItemStack.EMPTY);
                    before[0] = raptor.getHealth();
                    raptor.setTarget(player);
                    helper.assertTrue(raptor.getTarget() == player, "the raptor refused its target");
                })
                .thenWaitUntil(() -> helper.assertTrue(FacilityEvents.GATEWAY.read(raptor).asleep(), "still awake"))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.hasEffect(ModEffects.ELECTRIFIED), "not electrified");
                    helper.assertTrue(raptor.getHealth() >= before[0], "hurt: %s to %s of %s".formatted(before[0], raptor.getHealth(), raptor.getMaxHealth()));
                    PlayerGameTests.leave(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = GUARDS)
    public static void bradXNeverAttacksPeople(GameTestHelper helper) {
        BradXEntity robot = spawn(helper, 3, 3);
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.NONE);
        helper.runAfterDelay(20, () -> robot.hurt(helper.getLevel().damageSources().playerAttack(player), 4));
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(robot.getHealth() < robot.getMaxHealth(), "the hit did not count");
            helper.assertTrue(!robot.isAlert(), "it went after a person");
            PlayerGameTests.leave(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = GUARDS, timeoutTicks = 600)
    public static void bradXUsesOnlyItsOwnStation(GameTestHelper helper) {
        BlockPos wrong = new BlockPos(5, 2, 5);
        BlockPos right = new BlockPos(12, 2, 12);
        helper.setBlock(wrong, ModBlocks.BRAD_STATION.get());
        helper.setBlock(right, ModBlocks.BRAD_X_STATION.get());
        BradXEntity robot = spawn(helper, 2, 2);
        helper.assertTrue(robot.unitType() == UnitType.BRAD_X, "type");
        robot.order(UnitOrder.CHARGE, null);
        helper.succeedWhen(() -> {
            helper.assertTrue(robot.stance() == RobotStance.CHARGING, "not docked");
            helper.assertTrue(robot.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(right))) < 1, "on the wrong station");
        });
    }

    private static BradXEntity spawn(GameTestHelper helper, int x, int z) {
        return helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(x, 2, z));
    }

    private static Mob raptor(GameTestHelper helper, BlockPos at) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor"));
        Mob raptor = (Mob) helper.spawn(type, at);
        raptor.setNoAi(true);
        return raptor;
    }

    private BradXGameTests() {}
}
