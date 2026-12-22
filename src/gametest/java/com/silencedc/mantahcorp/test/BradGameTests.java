package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BradGameTests {
    @GameTest(template = "empty")
    public static void bradJoinsTheFacilityAndCanBeRenamed(GameTestHelper helper) {
        Facility facility = FacilityEvents.facility();
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 1, 4));
        helper.runAfterDelay(3, () -> {
            UnitRecord record = facility.data().unit(brad.getUUID());
            helper.assertTrue(record != null && record.type() == UnitType.BRAD, "not registered: " + record);
            helper.assertTrue(record.name().equals("BRAD-%03d".formatted(record.number())), "name: " + record.name());
            helper.assertTrue(brad.getName().getString().equals(record.name()), "entity name: " + brad.getName().getString());
            brad.setCustomName(Component.literal("Bradley"));
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(facility.data().unit(brad.getUUID()).name().equals("Bradley"), "the name tag was ignored");
            brad.kill();
        });
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(facility.data().unit(brad.getUUID()) == null, "a destroyed unit is still listed");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void bradKeepsItsStateWhenSaved(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 1, 4));
        brad.setStance(RobotStance.SITTING);
        CompoundTag saved = brad.saveWithoutId(new CompoundTag());
        BradEntity loaded = ModEntities.BRAD.get().create(helper.getLevel());
        loaded.load(saved);
        helper.assertTrue(loaded.stance() == RobotStance.SITTING && loaded.batteryLevel() == brad.batteryLevel(), "state was lost");
        helper.assertTrue(loaded.getUUID().equals(brad.getUUID()), "identity was lost");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void walkingPaceMatchesTheAnimation(GameTestHelper helper) {
        measurePace(helper, 1, BradEntity.WALK_PACE, 60, 40);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void runningPaceMatchesTheAnimation(GameTestHelper helper) {
        measurePace(helper, BradEntity.RUN_FACTOR, BradEntity.RUN_PACE, 25, 15);
    }

    /** Sends it across the room, lets it reach full speed, and measures. */
    private static void measurePace(GameTestHelper helper, double factor, double expected, int warmUp, int ticks) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(1, 1, 8));
        brad.goalSelector.removeAllGoals(goal -> true);
        Vec3 goal = helper.absoluteVec(new Vec3(14.5, 1, 8.5));
        Vec3[] start = new Vec3[1];
        String[] sent = new String[1];
        helper.runAfterDelay(5, () -> {
            boolean accepted = brad.getNavigation().moveTo(goal.x, goal.y, goal.z, factor);
            sent[0] = "accepted %s, path %s, on ground %s, at %s, wants %s".formatted(accepted, brad.getNavigation().getPath(), brad.onGround(), brad.position(), goal);
        });
        helper.runAfterDelay(12, () -> sent[0] += "; later at %s, done %s, move wanted %s, speed %s, forward %s, effective AI %s, motion %s".formatted(
                brad.position(), brad.getNavigation().isDone(), brad.getMoveControl().hasWanted(), brad.getSpeed(), brad.zza, brad.isEffectiveAi(), brad.getDeltaMovement()));
        helper.runAfterDelay(warmUp, () -> start[0] = brad.position());
        helper.runAfterDelay(warmUp + ticks, () -> {
            double pace = brad.position().subtract(start[0]).horizontalDistance() / ticks;
            helper.assertTrue(Math.abs(pace - expected) < expected * 0.05, "pace is %.4f, the animation needs %.4f; %s".formatted(pace, expected, sent[0]));
            helper.succeed();
        });
    }

    private BradGameTests() {}
}
