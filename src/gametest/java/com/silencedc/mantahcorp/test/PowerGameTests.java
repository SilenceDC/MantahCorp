package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.power.GridRecord;
import com.silencedc.mantahcorp.power.PowerNodeBlock;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Power grids: cables, fuel, batteries, blackouts, and what they do to doors, barriers and chargers. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PowerGameTests {
    private static final BlockPos GENERATOR = new BlockPos(2, 2, 2);
    private static final BlockPos CABLE = new BlockPos(4, 2, 2);
    private static final BlockPos BATTERY = new BlockPos(6, 2, 2);
    private static final BlockPos DISTRIBUTOR = new BlockPos(8, 2, 2);

    /** One grid becomes two when a cable is cut. The half with the battery goes on until that is empty. */
    @GameTest(template = "empty", batch = "power_grid", timeoutTicks = 1200)
    public static void cutCableLeavesTheBatteryInCharge(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        plant(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(grids().size() == 1 && grids().getFirst().state().on(), "grids: " + grids()))
                .thenWaitUntil(() -> helper.assertBlockProperty(DISTRIBUTOR, PowerNodeBlock.CHARGE, PowerNodeBlock.FULL))
                .thenWaitUntil(() -> helper.assertTrue(grids().getFirst().state().stored() >= 300, "not charging"))
                .thenExecute(() -> {
                    helper.assertTrue(fuel(helper) == 7, "coal left: " + fuel(helper));
                    helper.setBlock(CABLE, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(grids().size() == 2, "still one grid"))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(powered(helper), "the battery does nothing");
                    helper.setBlock(BATTERY, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(!powered(helper), "power from nowhere"))
                .thenWaitUntil(() -> helper.assertBlockProperty(DISTRIBUTOR, PowerNodeBlock.CHARGE, 0))
                .thenExecute(() -> {
                    helper.setBlock(BATTERY, ModBlocks.POWER_CABLE.get());
                    helper.setBlock(CABLE, ModBlocks.POWER_CABLE.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(grids().size() == 1 && powered(helper), "does not come back"))
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** In a blackout the door stays shut for a robot, but a person with access opens it by hand. */
    @GameTest(template = "empty", batch = "power_door", timeoutTicks = 1600)
    public static void doorsWaitForPowerOrForAHand(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        plant(helper);
        BlockPos door = new BlockPos(7, 2, 9);
        connect(helper, ModBlocks.SECURITY_DOOR.get(), door, new BlockPos(8, 4, 9));
        BlockPos barrier = new BlockPos(2, 2, 13);
        connect(helper, ModBlocks.SECURITY_BARRIER.get(), barrier, new BlockPos(5, 4, 13));
        facility().setLockdown(true, "Test"); // Raises the barrier.
        ServerPlayer officer = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        PlayerGameTests.stand(helper, officer, 14, 14);
        BradEntity[] brad = new BradEntity[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(powered(helper), "no power"))
                .thenWaitUntil(() -> helper.assertBlockProperty(barrier, DoorBlock.PHASE, DoorPhase.CLOSED))
                .thenExecute(() -> {
                    helper.assertTrue(facility().power().blackout(grids().getFirst().id(), "Test"), "cannot be switched off");
                    brad[0] = helper.spawn(ModEntities.BRAD.get(), new BlockPos(7, 2, 5));
                    brad[0].patrol(List.of(helper.absolutePos(new BlockPos(7, 2, 8)), helper.absolutePos(new BlockPos(7, 2, 6))));
                })
                .thenWaitUntil(() -> helper.assertBlockProperty(barrier, DoorBlock.PHASE, DoorPhase.OPEN))
                .thenExecuteFor(160, () -> helper.assertBlockProperty(door, DoorBlock.PHASE, DoorPhase.CLOSED))
                .thenExecute(() -> {
                    helper.assertTrue(facility().power().anyBlackout(), "nobody notices");
                    PlayerGameTests.stand(helper, officer, 8, 11);
                    helper.useBlock(door, officer);
                })
                .thenWaitUntil(() -> helper.assertBlockProperty(door, DoorBlock.PHASE, DoorPhase.OPEN))
                .thenExecute(() -> {
                    PlayerGameTests.stand(helper, officer, 14, 14);
                    facility().power().blackout(grids().getFirst().id(), "Test"); // Ends it.
                })
                .thenWaitUntil(() -> helper.assertTrue(powered(helper), "still dark"))
                .thenWaitUntil(() -> helper.assertBlockProperty(barrier, DoorBlock.PHASE, DoorPhase.CLOSED))
                .thenExecute(() -> {
                    facility().setLockdown(false, "Test");
                    PlayerGameTests.leave(helper, officer);
                    finish(helper);
                })
                .thenSucceed();
    }

    /** A charger without power does not charge, and with the setting off nobody needs a cable. */
    @GameTest(template = "empty", batch = "power_charger", timeoutTicks = 1200)
    public static void chargersNeedPowerOnlyIfTheWorldWantsIt(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        facility().change(Setting.POWER, true, "Test");
        helper.setBlock(new BlockPos(8, 2, 8), ModBlocks.BRAD_STATION.get());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(6, 2, 8));
        brad.setBattery(0.2F);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(brad.activity().equals("charging"), "not at its station: " + brad.activity()))
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(brad.batteryLevel() <= 0.2F, "charged without power: " + brad.batteryLevel());
                    facility().change(Setting.POWER, true, "Test");
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.batteryLevel() > 0.24F, "still does not charge: " + brad.batteryLevel()))
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** Panels side by side need no cable between them, and give nothing under a roof or at night. */
    @GameTest(template = "empty", batch = "power_solar", timeoutTicks = 1200, skyAccess = true)
    public static void solarPanelsNeedTheSun(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        facility().change(Setting.POWER, true, "Test");
        helper.setDayTime(6000);
        for (int x = 4; x <= 8; x++) {
            helper.setBlock(new BlockPos(x, 2, 8), ModBlocks.SOLAR_PANEL.get());
        }
        helper.setBlock(new BlockPos(9, 2, 8), ModBlocks.POWER_DISTRIBUTOR.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(grids().size() == 1 && powered(helper) && grids().getFirst().state().sun() == 50, "grids: " + grids()))
                .thenExecute(() -> helper.setBlock(new BlockPos(5, 5, 8), Blocks.STONE))
                .thenWaitUntil(() -> helper.assertTrue(grids().getFirst().state().sun() == 40, "a roof does not matter: " + grids()))
                .thenExecute(() -> helper.setDayTime(18000))
                .thenWaitUntil(() -> helper.assertTrue(!powered(helper) && grids().getFirst().state().sun() == 0, "sunlight at midnight: " + grids()))
                .thenExecute(() -> {
                    helper.setDayTime(6000);
                    for (int x = 4; x <= 9; x++) {
                        helper.setBlock(new BlockPos(x, 2, 8), Blocks.AIR);
                    }
                    helper.setBlock(new BlockPos(5, 5, 8), Blocks.AIR);
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Coal comes from the depot like everything else. */
    @GameTest(template = "empty", batch = "power_fuel", timeoutTicks = 2400)
    public static void bradBringsFuel(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        plant(helper);
        box(helper, GENERATOR).clearContent();
        BlockPos depot = new BlockPos(12, 2, 12);
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        box(helper, depot).setItem(0, new ItemStack(Items.COAL, 30));
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(9, 2, 9));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(fuel(helper) >= 8 && brad.carried().isEmpty(), "coal: " + fuel(helper)))
                .thenWaitUntil(() -> helper.assertTrue(powered(helper), "no power"))
                .thenExecute(() -> {
                    helper.assertTrue(box(helper, depot).countItem(ModItems.MEAT_FEED.get()) == 0, "feed out of nowhere");
                    box(helper, depot).clearContent();
                    helper.setBlock(depot, Blocks.AIR);
                    finish(helper);
                })
                .thenSucceed();
    }

    private static void plant(GameTestHelper helper) {
        facility().change(Setting.POWER, true, "Test");
        for (int x = GENERATOR.getX(); x <= DISTRIBUTOR.getX(); x++) {
            helper.setBlock(new BlockPos(x, 2, 2), ModBlocks.POWER_CABLE.get());
        }
        helper.setBlock(GENERATOR, ModBlocks.POWER_GENERATOR.get());
        helper.setBlock(BATTERY, ModBlocks.BATTERY_BANK.get());
        helper.setBlock(DISTRIBUTOR, ModBlocks.POWER_DISTRIBUTOR.get());
        box(helper, GENERATOR).setItem(0, new ItemStack(Items.COAL, 8));
    }

    private static void connect(GameTestHelper helper, Block block, BlockPos from, BlockPos to) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
        helper.assertTrue(result.equals("connected_door"), "got " + result);
    }

    private static boolean powered(GameTestHelper helper) {
        return facility().power().isOn(helper.getLevel(), helper.absolutePos(new BlockPos(8, 3, 6)));
    }

    private static int fuel(GameTestHelper helper) {
        return box(helper, GENERATOR).countItem(Items.COAL);
    }

    private static Container box(GameTestHelper helper, BlockPos at) {
        return helper.getBlockEntity(at);
    }

    private static List<GridRecord> grids() {
        return List.copyOf(facility().power().grids());
    }

    private static void finish(GameTestHelper helper) {
        if (helper.getLevel().getBlockEntity(helper.absolutePos(GENERATOR)) instanceof Container box) {
            box.clearContent();
        }
        for (int x = GENERATOR.getX(); x <= DISTRIBUTOR.getX(); x++) {
            helper.setBlock(new BlockPos(x, 2, 2), Blocks.AIR);
        }
        BatchCleanup.reset(helper.getLevel());
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private PowerGameTests() {}
}
