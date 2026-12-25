package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dome.DomePrice;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.facility.LabSettings;
import com.silencedc.mantahcorp.facility.Workshop;
import com.silencedc.mantahcorp.lab.LabRecord;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Sample;
import com.silencedc.mantahcorp.lab.Upgrade;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.supply.SupplyBlock;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Samples, research, and the workshop for the robots. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LabGameTests {
    private static final BlockPos BENCH = new BlockPos(12, 2, 8);
    private static final BlockPos ANALYZER = new BlockPos(3, 2, 3);

    // --- Laboratory ---

    /** One sample a day from each dinosaur, and the analyzer turns it into knowledge. */
    @GameTest(template = "empty", batch = "lab_sample", timeoutTicks = 1600)
    public static void bloodBecomesKnowledge(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        speed(LabSettings.Speed.FAST);
        helper.setBlock(ANALYZER, ModBlocks.SAMPLE_ANALYZER.get());
        Mob raptor = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")), new BlockPos(8, 2, 8));
        raptor.setNoAi(true);
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        ItemStack kit = new ItemStack(ModItems.SAMPLE_KIT.get(), 3);
        ModItems.SAMPLE_KIT.get().useOnEntity(stranger, kit, raptor);
        helper.assertTrue(tube(stranger).isEmpty(), "a stranger took blood");
        ModItems.SAMPLE_KIT.get().useOnEntity(player, kit, raptor);
        ItemStack tube = tube(player);
        helper.assertTrue(tube.getCount() == 1, "no sample");
        Sample sample = tube.get(ModItems.SAMPLE.get());
        helper.assertTrue(sample != null && sample.species().contains("velociraptor"), "sample of " + sample);
        player.getCooldowns().removeCooldown(ModItems.SAMPLE_KIT.get());
        ModItems.SAMPLE_KIT.get().useOnEntity(player, kit, raptor);
        helper.assertTrue(player.getInventory().countItem(ModItems.BLOOD_SAMPLE.get()) == 1, "blood twice a day");
        Container analyzer = helper.getBlockEntity(ANALYZER);
        helper.assertTrue(!analyzer.canPlaceItem(0, new ItemStack(Items.DIRT)) && !analyzer.canPlaceItem(0, new ItemStack(ModItems.BLOOD_SAMPLE.get())) && analyzer.canPlaceItem(0, tube), "takes the wrong things");
        analyzer.setItem(0, tube.split(1));
        int points = lab().points();
        int worth = lab().worth(sample.species());
        int known = lab().knowledge(sample.species());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(ANALYZER).getValue(SupplyBlock.FILL) > 0, "the analyzer shows nothing"))
                .thenWaitUntil(() -> helper.assertTrue(lab().points() == points + worth, "points: " + lab().points()))
                .thenExecute(() -> {
                    helper.assertTrue(lab().knowledge(sample.species()) > known && analyzer.isEmpty(), "nothing learned");
                    PlayerGameTests.leave(helper, player);
                    PlayerGameTests.leave(helper, stranger);
                    speed(LabSettings.Speed.NORMAL);
                    finish(helper, ANALYZER);
                })
                .thenSucceed();
    }

    /** Points are spent, time passes, and it is still known after a restart. Without an analyzer nobody works. */
    @GameTest(template = "empty", batch = "lab_research", timeoutTicks = 4000)
    public static void researchTakesPointsAndTime(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        speed(LabSettings.Speed.FAST);
        helper.setBlock(ANALYZER, ModBlocks.SAMPLE_ANALYZER.get());
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        Container analyzer = helper.getBlockEntity(ANALYZER);
        for (int i = 0; i < 3; i++) {
            ItemStack tube = new ItemStack(ModItems.BLOOD_SAMPLE.get());
            tube.set(ModItems.SAMPLE.get(), new Sample("test:species_" + i, "Species " + i, "Test"));
            analyzer.setItem(i, tube);
        }
        helper.assertTrue(!facility().laboratory().knows(Project.ANALYSIS), "known from the start");
        helper.assertTrue(lab().check(Project.SERVOS) == LabRecord.Answer.NEEDS_OTHER, "servos before batteries: " + lab().check(Project.SERVOS));
        int[] points = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(analyzer.isEmpty() && lab().points() >= 30, "points: " + lab().points()))
                .thenExecute(() -> {
                    points[0] = lab().points();
                    facility().tablets().perform(player, TabletAction.RESEARCH_START, Project.ANALYSIS.id());
                    helper.assertTrue(lab().current().filter(Project.ANALYSIS::equals).isPresent() && lab().points() == points[0] - Project.ANALYSIS.cost, "not started: " + lab());
                    helper.assertTrue(facility().laboratory().start(Project.MEDICINE, "Test") == LabRecord.Answer.BUSY, "two at once");
                    helper.setBlock(ANALYZER, Blocks.AIR);
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(lab().progress() <= 80, "somebody works without an analyzer: " + lab().progress());
                    helper.setBlock(ANALYZER, ModBlocks.SAMPLE_ANALYZER.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().laboratory().knows(Project.ANALYSIS), "progress: " + lab().progress()))
                .thenExecute(() -> {
                    FacilityData again = FacilityData.load(facility().data().save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
                    helper.assertTrue(again.lab().equals(lab()), "forgotten after a restart");
                    helper.assertTrue(facility().laboratory().start(Project.ANALYSIS, "Test") == LabRecord.Answer.KNOWN, "researched twice");
                    PlayerGameTests.leave(helper, player);
                    speed(LabSettings.Speed.NORMAL);
                    finish(helper, ANALYZER);
                })
                .thenSucceed();
    }

    // --- Workshop ---

    /** The bench is empty at first. Hurt as it is, the robot fetches the parts for its own repair. */
    @GameTest(template = "empty", batch = "workshop_repair", timeoutTicks = 3000)
    public static void hurtBradHasItselfRepaired(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos depot = new BlockPos(3, 2, 12);
        helper.setBlock(BENCH, ModBlocks.ROBOT_WORKBENCH.get());
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        put(helper, depot, 30);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        brad.setHealth(brad.getMaxHealth() / 4);
        boolean[] there = new boolean[1];
        helper.onEachTick(() -> there[0] |= brad.activity().equals("in_workshop"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(brad.getHealth() == brad.getMaxHealth(), "health %.0f, %s, parts %d, at %s".formatted(brad.getHealth(), brad.activity(), parts(helper, BENCH), helper.relativeVec(brad.position()))))
                .thenExecute(() -> {
                    helper.assertTrue(there[0], "nobody saw it in the workshop");
                    helper.assertTrue(parts(helper, BENCH) + parts(helper, depot) + brad.carried().getCount() == 27, "parts left: " + (parts(helper, BENCH) + parts(helper, depot)));
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.blockPosition().closerThan(helper.absolutePos(new BlockPos(4, 2, 4)), 4), "it does not go back to its post"))
                .thenExecute(() -> finish(helper, BENCH, depot))
                .thenSucceed();
    }

    /** Ordered on the tablet, built in at the bench, and still there after a restart. */
    @GameTest(template = "empty", batch = "workshop_upgrade", timeoutTicks = 3000)
    public static void upgradesHaveToBeResearchedAndThenLast(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        float before = brad.getMaxHealth();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    UUID id = brad.getUUID();
                    helper.assertTrue(facility().workshop().order(id, Upgrade.ARMOR, "Test") == Workshop.Answer.NOT_RESEARCHED, "armor without research");
                    facility().change(Setting.RESEARCH, true, "Test");
                    helper.assertTrue(facility().workshop().order(id, Upgrade.ARMOR, "Test") == Workshop.Answer.NO_BENCH, "no bench needed");
                    helper.setBlock(BENCH, ModBlocks.ROBOT_WORKBENCH.get());
                    put(helper, BENCH, 24);
                    facility().tablets().perform(player, TabletAction.UPGRADE_ARMOR, id);
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.getMaxHealth() == before * 1.5F, "most health %.0f, %s".formatted(brad.getMaxHealth(), brad.activity())))
                .thenExecute(() -> {
                    helper.assertTrue(brad.getHealth() == brad.getMaxHealth() && parts(helper, BENCH) == 24 - Upgrade.ARMOR.parts, "health %.0f, parts %d".formatted(brad.getHealth(), parts(helper, BENCH)));
                    helper.assertTrue(facility().workshop().order(brad.getUUID(), Upgrade.ARMOR, "Test") == Workshop.Answer.INSTALLED, "armor twice");
                    facility().tablets().perform(player, TabletAction.UPGRADE_SERVOS, brad.getUUID());
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.vigor() > 1.1F, "no servos: " + brad.activity()))
                .thenExecute(() -> {
                    FacilityData again = FacilityData.load(facility().data().save(new CompoundTag(), helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
                    helper.assertTrue(again.machine(brad.getUUID()).upgrades().equals(List.of(Upgrade.ARMOR, Upgrade.SERVOS)), "forgotten after a restart");
                    CompoundTag saved = brad.saveWithoutId(new CompoundTag());
                    BradEntity copy = ModEntities.BRAD.get().create(helper.getLevel());
                    copy.load(saved);
                    helper.assertTrue(copy.getMaxHealth() == brad.getMaxHealth() && copy.getHealth() == brad.getHealth(), "loaded with %.0f of %.0f".formatted(copy.getHealth(), copy.getMaxHealth()));
                    facility().change(Setting.RESEARCH, true, "Test");
                    PlayerGameTests.leave(helper, player);
                    finish(helper, BENCH);
                })
                .thenSucceed();
    }

    /** Fast charging helps every robot, a large battery only the one that has it. */
    @GameTest(template = "hall", batch = "workshop_battery", timeoutTicks = 4000, skyAccess = true)
    public static void betterBatteriesAndChargersMakeADifference(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos station = new BlockPos(6, 2, 34);
        BlockPos bench = new BlockPos(30, 2, 6);
        helper.setBlock(station, ModBlocks.BRAD_STATION.get());
        helper.setBlock(bench, ModBlocks.ROBOT_WORKBENCH.get());
        put(helper, bench, 24);
        BradEntity better = helper.spawn(ModEntities.BRAD.get(), new BlockPos(20, 2, 6));
        BradEntity plain = helper.spawn(ModEntities.BRAD.get(), new BlockPos(20, 2, 20));
        float[] at = new float[2];
        float[] gained = new float[2];
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    facility().change(Setting.RESEARCH, true, "Test");
                    helper.assertTrue(facility().workshop().order(better.getUUID(), Upgrade.BATTERY, "Test") == Workshop.Answer.ORDERED, "not ordered");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().workshop().machine(better.getUUID()).has(Upgrade.BATTERY), "no battery: " + better.activity()))
                .thenWaitUntil(() -> helper.assertTrue(better.blockPosition().closerThan(helper.absolutePos(new BlockPos(20, 2, 6)), 3) && !better.isTravelling(), "not back at its post"))
                .thenIdle(40)
                .thenExecute(() -> {
                    better.setBattery(0.9F);
                    plain.setBattery(0.9F);
                })
                .thenIdle(200)
                .thenExecute(() -> {
                    float used = 0.9F - better.batteryLevel();
                    float normal = 0.9F - plain.batteryLevel();
                    helper.assertTrue(used > 0 && used < normal * 0.7F, "used %.5f and %.5f".formatted(used, normal));
                    plain.setBattery(0.1F);
                })
                .thenWaitUntil(() -> helper.assertTrue(plain.activity().equals("charging"), "not charging: " + plain.activity()))
                .thenExecute(() -> at[0] = plain.batteryLevel())
                .thenIdle(100)
                .thenExecute(() -> {
                    gained[0] = plain.batteryLevel() - at[0];
                    facility().change(Setting.RESEARCH, true, "Test");
                    at[1] = plain.batteryLevel();
                })
                .thenIdle(100)
                .thenExecute(() -> {
                    gained[1] = plain.batteryLevel() - at[1];
                    helper.assertTrue(gained[0] > gained[1] * 1.8F && gained[1] > 0, "charged %.4f fast and %.4f slowly".formatted(gained[0], gained[1]));
                    finish(helper, station, bench);
                })
                .thenSucceed();
    }

    /** Four very different bodies at the same bench, one after the other. */
    @GameTest(template = "hall", batch = "workshop_all", timeoutTicks = 5000, skyAccess = true)
    public static void everyKindOfRobotFitsTheBench(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos bench = new BlockPos(20, 2, 20);
        helper.setBlock(bench, ModBlocks.ROBOT_WORKBENCH.get());
        put(helper, bench, 40);
        List<SecurityRobot> robots = List.of(helper.spawn(ModEntities.BRAD.get(), new BlockPos(6, 2, 6)), helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(6, 2, 34)),
                helper.spawn(ModEntities.DRONE.get(), new BlockPos(34, 4, 6)), helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(32, 2, 32)));
        robots.forEach(robot -> robot.setHealth(robot.getMaxHealth() / 2));
        helper.startSequence()
                .thenWaitUntil(() -> robots.forEach(robot -> helper.assertTrue(robot.getHealth() == robot.getMaxHealth(),
                        "%s: health %.0f, %s, at %s".formatted(robot.unitType(), robot.getHealth(), robot.activity(), helper.relativeVec(robot.position())))))
                .thenExecute(() -> finish(helper, bench))
                .thenSucceed();
    }

    /** Only if the world wants it. A worn robot is slower, and a bench makes it new. */
    @GameTest(template = "empty", batch = "workshop_wear", timeoutTicks = 2400)
    public static void wornRobotsAreSlowUntilTheyAreRepaired(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        brad.setWear(0.95F);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(brad.wear() == 0 && brad.vigor() == 1, "it wears out although that is off");
                    facility().change(Setting.ROBOT_WEAR, true, "Test");
                    brad.setWear(0.95F);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(brad.vigor() < 0.85F && facility().workshop().machine(brad.getUUID()).needsRepair(), "vigor " + brad.vigor());
                    helper.setBlock(BENCH, ModBlocks.ROBOT_WORKBENCH.get());
                    put(helper, BENCH, 24);
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.wear() < 0.01F && brad.vigor() == 1, "wear %.2f, %s".formatted(brad.wear(), brad.activity())))
                .thenExecute(() -> {
                    facility().change(Setting.ROBOT_WEAR, false, "Test");
                    finish(helper, BENCH);
                })
                .thenSucceed();
    }

    /** It leaves its patrol when the battery is low, and takes it up again by itself. */
    @GameTest(template = "hall", batch = "inspect_charge", timeoutTicks = 5000, skyAccess = true)
    public static void bradChargesAndGoesOnPatrolling(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos station = new BlockPos(3, 2, 8);
        helper.setBlock(station, ModBlocks.BRAD_STATION.get());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(3, 2, 20));
        BlockPos a = helper.absolutePos(new BlockPos(12, 0, 1));
        BlockPos b = helper.absolutePos(new BlockPos(38, 12, 38));
        UUID area = UUID.randomUUID();
        facility().addArea(ContainmentArea.between(area, "Charging Meadow", helper.getLevel().dimension().location().toString(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(facility().inspections().add(area).isPresent(), "nobody goes"))
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(brad.position()).x > 13, "never got there"))
                .thenExecute(() -> brad.setBattery(0.2F))
                .thenWaitUntil(() -> helper.assertTrue(brad.activity().equals("charging"), "%s at %s".formatted(brad.activity(), helper.relativeVec(brad.position()))))
                .thenExecute(() -> brad.setBattery(0.9F))
                .thenWaitUntil(() -> helper.assertTrue(brad.order() == UnitOrder.INSPECT && brad.batteryLevel() > 0.9F && helper.relativeVec(brad.position()).x > 13,
                        "%s at %s, battery %.2f".formatted(brad.activity(), helper.relativeVec(brad.position()), brad.batteryLevel())))
                .thenExecute(() -> {
                    facility().removeArea(area);
                    finish(helper, station);
                })
                .thenSucceed();
    }

    // --- Costs ---

    /** All or nothing, and from the pockets before the depots. */
    @GameTest(template = "empty", batch = "dome_costs")
    public static void domesArePaidFromPocketsAndDepots(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos depot = new BlockPos(3, 2, 12);
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        Container box = helper.getBlockEntity(depot);
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.ADMIN);
        DomePrice price = DomePrice.of(new DomeShape(10, 8));
        box.setItem(0, new ItemStack(Items.GLASS, price.glass() - 10));
        put(helper, depot, price.parts());
        BlockPos site = helper.absolutePos(new BlockPos(8, 2, 8));
        helper.assertTrue(!facility().supplies().pay(price, player.getInventory(), helper.getLevel(), site), "built without enough glass");
        helper.assertTrue(box.countItem(Items.GLASS) == price.glass() - 10, "took some all the same");
        player.getInventory().add(new ItemStack(Items.GLASS, 12));
        helper.assertTrue(facility().supplies().pay(price, player.getInventory(), helper.getLevel(), site), "did not find it all");
        helper.assertTrue(player.getInventory().countItem(Items.GLASS) == 0 && box.countItem(Items.GLASS) == 2 && parts(helper, depot) == 0, "left: " + box.countItem(Items.GLASS));
        PlayerGameTests.leave(helper, player);
        finish(helper, depot);
        helper.succeed();
    }

    // --- Helpers ---

    private static void speed(LabSettings.Speed wanted) {
        while (facility().data().settings().lab().speed() != wanted) {
            facility().change(Setting.RESEARCH_SPEED, true, "Test");
        }
    }

    private static ItemStack tube(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(ModItems.BLOOD_SAMPLE.get())) {
                return player.getInventory().getItem(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    private static void put(GameTestHelper helper, BlockPos at, int parts) {
        Container box = helper.getBlockEntity(at);
        box.setItem(box.getContainerSize() - 1, new ItemStack(ModItems.REPAIR_PARTS.get(), parts));
    }

    private static int parts(GameTestHelper helper, BlockPos at) {
        Container box = helper.getBlockEntity(at);
        return box.countItem(ModItems.REPAIR_PARTS.get());
    }

    private static void finish(GameTestHelper helper, BlockPos... devices) {
        for (BlockPos device : devices) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(device)) instanceof Container box) {
                box.clearContent();
            }
            helper.setBlock(device, Blocks.AIR);
        }
        BatchCleanup.reset(helper.getLevel());
    }

    private static LabRecord lab() {
        return facility().laboratory().record();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private LabGameTests() {}
}
