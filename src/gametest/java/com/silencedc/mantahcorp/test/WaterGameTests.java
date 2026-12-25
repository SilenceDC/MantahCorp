package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Robots and water: around it if they can, through it if they must, and always out of it. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterGameTests {
    private static final int TOP = 7;

    /** Both walk a good way to the bridge, and stay dry. */
    @GameTest(template = "hall", batch = "water_bridge", timeoutTicks = 3000, skyAccess = true)
    public static void robotsTakeTheBridge(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        canal(helper, true);
        List<SecurityRobot> robots = List.of(helper.spawn(ModEntities.BRAD.get(), new BlockPos(6, TOP, 9)), helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(11, TOP, 9)), helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(20, TOP, 6)));
        helper.onEachTick(() -> robots.forEach(robot -> helper.assertTrue(!robot.isInWater(), robot.unitType() + " is in the water at " + helper.relativeVec(robot.position()))));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    for (int i = 0; i < 3; i++) {
                        robots.get(i).guard(helper.absolutePos(new BlockPos(6 + 7 * i, TOP, 32)));
                    }
                })
                .thenWaitUntil(() -> robots.forEach(robot -> helper.assertTrue(helper.relativeVec(robot.position()).z > 27, "%s at %s, %s".formatted(robot.unitType(), helper.relativeVec(robot.position()), robot.activity()))))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Without a bridge a B.R.A.D. swims, climbs out, and does not stand guard in the water even if it is told to. */
    @GameTest(template = "hall", batch = "water_swim", timeoutTicks = 3000, skyAccess = true)
    public static void bradSwimsAndGetsOut(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        canal(helper, false);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(20, TOP, 8));
        Vec3 there = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(20, TOP, 32)));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> brad.guard(BlockPos.containing(there)))
                .thenWaitUntil(() -> helper.assertTrue(brad.position().distanceTo(there) < 3, "at %s, moves %s, path %s, doing %s".formatted(helper.relativeVec(brad.position()), brad.getDeltaMovement(), brad.getNavigation().getPath(),
                        brad.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().getClass().getSimpleName()).toList())))
                .thenExecute(() -> brad.guard(helper.absolutePos(new BlockPos(20, 4, 20))))
                .thenWaitUntil(() -> helper.assertTrue(brad.isInWater(), "never went in"))
                .thenWaitUntil(() -> helper.assertTrue(brad.onGround() && !brad.isInWater() && helper.relativeVec(brad.position()).y > TOP - 0.5, "still in the water at " + helper.relativeVec(brad.position())))
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(!brad.isInWater() && brad.getHealth() == brad.getMaxHealth(), "went back into the water");
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** From one side to the other, four blocks deep. */
    private static void canal(GameTestHelper helper, boolean bridge) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(39, TOP - 1, 39))) {
            boolean wet = pos.getZ() >= 14 && pos.getZ() <= 24 && pos.getY() > 2 && !(bridge && pos.getX() >= 30);
            helper.getLevel().setBlock(helper.absolutePos(pos), wet ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private WaterGameTests() {}
}
