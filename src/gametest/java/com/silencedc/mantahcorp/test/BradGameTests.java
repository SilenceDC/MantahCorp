package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.security.UnitOrder;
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

import java.util.List;

@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BradGameTests {
    @GameTest(template = "empty")
    public static void bradJoinsTheFacilityAndCanBeRenamed(GameTestHelper helper) {
        Facility facility = FacilityEvents.facility();
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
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
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        List<BlockPos> route = List.of(new BlockPos(1, 2, 3), new BlockPos(-4, 60, 9));
        brad.patrol(route);
        brad.order(UnitOrder.STANDBY, null);
        brad.setBattery(0.6F);
        CompoundTag saved = brad.saveWithoutId(new CompoundTag());
        BradEntity loaded = ModEntities.BRAD.get().create(helper.getLevel());
        loaded.load(saved);
        helper.assertTrue(loaded.order() == UnitOrder.STANDBY && loaded.batteryLevel() == brad.batteryLevel(), "state was lost");
        helper.assertTrue(loaded.order(UnitOrder.PATROL, null), "the route was lost");
        helper.assertTrue(loaded.getUUID().equals(brad.getUUID()), "identity was lost");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void walkingPaceMatchesTheAnimation(GameTestHelper helper) {
        measurePace(helper, 1, BradEntity.WALK_PACE, 60, 50);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void runningPaceMatchesTheAnimation(GameTestHelper helper) {
        measurePace(helper, BradEntity.RUN_FACTOR, BradEntity.RUN_PACE, 35, 15);
    }

    /** Sends it across the room, lets it reach full speed, and measures. */
    private static void measurePace(GameTestHelper helper, double factor, double expected, int warmUp, int ticks) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(1, 2, 8));
        brad.goalSelector.removeAllGoals(goal -> true);
        Vec3 goal = helper.absoluteVec(new Vec3(14.5, 2, 8.5));
        Vec3[] start = new Vec3[1];
        // Minecraft refuses to plan a path in mid-air, so give it time to land.
        helper.runAfterDelay(15, () -> helper.assertTrue(brad.getNavigation().moveTo(goal.x, goal.y, goal.z, factor), "no path"));
        helper.runAfterDelay(warmUp, () -> start[0] = brad.position());
        helper.runAfterDelay(warmUp + ticks, () -> {
            double pace = brad.position().subtract(start[0]).horizontalDistance() / ticks;
            helper.assertTrue(Math.abs(pace - expected) < expected * 0.05, "pace is %.4f, the animation needs %.4f".formatted(pace, expected));
            helper.succeed();
        });
    }

    private BradGameTests() {}
}
