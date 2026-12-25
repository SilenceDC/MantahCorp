package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.facility.Flights;
import com.silencedc.mantahcorp.facility.Supplies;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.supply.Ration;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.vit.jurassicreborn.common.entities.DinosaurEntity;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Feeding stations, robots that refill them, the supply plane, and the settings for all of it. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SupplyGameTests {
    private static final BlockPos STATION = new BlockPos(12, 2, 12);

    // --- Feeding ---

    @GameTest(template = "empty", batch = "supply_eat", timeoutTicks = 2400)
    public static void hungryRaptorEatsAndDrinks(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        walls(helper);
        BlockPos trough = new BlockPos(3, 2, 12);
        helper.setBlock(STATION, ModBlocks.FEEDING_STATION.get());
        helper.setBlock(trough, ModBlocks.WATER_TROUGH.get());
        put(helper, STATION, ModItems.PLANT_FEED.get(), 8);
        put(helper, STATION, ModItems.MEAT_FEED.get(), 8);
        Mob raptor = resident(helper, "velociraptor", new BlockPos(4, 2, 4));
        starve(raptor);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(energy(raptor) > 60, hungry(helper, raptor)))
                .thenWaitUntil(() -> helper.assertTrue(water(raptor) > 60, "still thirsty: " + water(raptor)))
                .thenExecute(() -> {
                    helper.assertTrue(count(helper, STATION, ModItems.MEAT_FEED.get()) == 7, "meat left: " + count(helper, STATION, ModItems.MEAT_FEED.get()));
                    helper.assertTrue(count(helper, STATION, ModItems.PLANT_FEED.get()) == 8, "a raptor ate plants");
                    helper.assertBlockProperty(STATION, SupplyBlock.FILL, 2);
                    finish(helper, STATION, trough);
                })
                .thenSucceed();
    }

    /** Every kind of dinosaur eats something the station has, and plant eaters are no meat eaters. */
    @GameTest(template = "empty", batch = "supply_diet")
    public static void dietsComeFromJurassicReborn(GameTestHelper helper) {
        helper.assertTrue(diet(helper, "triceratops").equals(Set.of(Ration.PLANT)), "triceratops: " + diet(helper, "triceratops"));
        helper.assertTrue(diet(helper, "tyrannosaurus").contains(Ration.MEAT) && !diet(helper, "tyrannosaurus").contains(Ration.PLANT), "tyrannosaurus: " + diet(helper, "tyrannosaurus"));
        helper.succeed();
    }

    /** The station stands right beside the gate. Being led to it must not count as being led outside. */
    @GameTest(template = "empty", batch = "supply_gate", timeoutTicks = 2400)
    public static void gateStaysShutAtFeedingTime(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        walls(helper);
        BlockPos gate = new BlockPos(6, 2, 15);
        BlockPos to = new BlockPos(9, 4, 15);
        BlockPos.betweenClosed(gate, to).forEach(pos -> helper.setBlock(pos.immutable(), (Block) ModBlocks.CONTAINMENT_GATE.get()));
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(gate), helper.absolutePos(to));
        helper.assertTrue(result.equals("connected_door"), "got " + result);
        BlockPos station = new BlockPos(7, 2, 12);
        helper.setBlock(station, ModBlocks.FEEDING_STATION.get());
        put(helper, station, ModItems.MEAT_FEED.get(), 8);
        Mob raptor = resident(helper, "velociraptor", new BlockPos(7, 2, 4));
        starve(raptor);
        boolean[] wentThere = new boolean[1];
        helper.onEachTick(() -> {
            wentThere[0] |= facility().feeding().isEating(raptor.getUUID());
            if (helper.getBlockState(gate).getBlock() instanceof DoorBlock) {
                helper.assertTrue(helper.getBlockState(gate).getValue(DoorBlock.PHASE) != DoorPhase.OPEN, "the gate opened");
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(energy(raptor) > 60, hungry(helper, raptor)))
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(wentThere[0], "nobody led it to the station");
                    finish(helper, station);
                })
                .thenSucceed();
    }

    /** Switched off, nobody is led anywhere and nothing is used up. */
    @GameTest(template = "empty", batch = "supply_off", timeoutTicks = 700)
    public static void feedingCanBeSwitchedOff(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        walls(helper);
        helper.setBlock(STATION, ModBlocks.FEEDING_STATION.get());
        put(helper, STATION, ModItems.MEAT_FEED.get(), 8);
        Mob raptor = resident(helper, "velociraptor", new BlockPos(4, 2, 4));
        starve(raptor);
        facility().change(Setting.FEEDING, true, "Test");
        helper.runAfterDelay(500, () -> {
            facility().change(Setting.FEEDING, true, "Test");
            helper.assertTrue(count(helper, STATION, ModItems.MEAT_FEED.get()) == 8, "it was fed although feeding is off");
            finish(helper, STATION);
            helper.succeed();
        });
    }

    // --- Robots ---

    /** It brings what is eaten here, and nothing else, and medicine to the cabinet. */
    @GameTest(template = "empty", batch = "supply_brad", timeoutTicks = 4000)
    public static void bradRefillsStationAndCabinet(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos depot = new BlockPos(2, 2, 8);
        BlockPos cabinet = new BlockPos(13, 2, 3);
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        helper.setBlock(STATION, ModBlocks.FEEDING_STATION.get());
        helper.setBlock(cabinet, ModBlocks.MEDICAL_CABINET.get());
        put(helper, depot, ModItems.PLANT_FEED.get(), 40);
        put(helper, depot, ModItems.MEAT_FEED.get(), 40);
        put(helper, depot, ModItems.DINOSAUR_MEDICINE.get(), 20);
        Mob trike = resident(helper, "triceratops", new BlockPos(8, 2, 13));
        trike.setNoAi(true);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(6, 2, 5));
        boolean[] saved = new boolean[1];
        helper.onEachTick(() -> {
            if (!saved[0] && !brad.carried().isEmpty()) {
                saved[0] = true;
                CompoundTag tag = new CompoundTag();
                brad.addAdditionalSaveData(tag);
                int carried = brad.carried().getCount();
                brad.readAdditionalSaveData(tag);
                helper.assertTrue(brad.carried().getCount() == carried && brad.activity().equals("supplying"), "it forgot what it carries");
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(count(helper, STATION, ModItems.PLANT_FEED.get()) >= 16, "plants: " + count(helper, STATION, ModItems.PLANT_FEED.get())))
                .thenWaitUntil(() -> helper.assertTrue(count(helper, cabinet, ModItems.DINOSAUR_MEDICINE.get()) >= 8, "medicine: " + count(helper, cabinet, ModItems.DINOSAUR_MEDICINE.get())))
                .thenWaitUntil(() -> helper.assertTrue(brad.carried().isEmpty(), "still carrying something"))
                .thenExecute(() -> {
                    helper.assertTrue(saved[0], "nobody carried anything");
                    helper.assertTrue(count(helper, STATION, ModItems.MEAT_FEED.get()) == 0, "meat for a triceratops");
                    helper.assertTrue(count(helper, depot, ModItems.PLANT_FEED.get()) + count(helper, STATION, ModItems.PLANT_FEED.get()) == 40, "feed got lost");
                    helper.assertTrue(count(helper, depot, ModItems.DINOSAUR_MEDICINE.get()) + count(helper, cabinet, ModItems.DINOSAUR_MEDICINE.get()) == 20, "medicine got lost");
                    finish(helper, depot, STATION, cabinet);
                })
                .thenSucceed();
    }

    /** The one that a person chose on the tablet does it, although another one stands closer. */
    @GameTest(template = "hall", batch = "supply_keeper", timeoutTicks = 4000)
    public static void chosenBradLooksAfterTheFeeder(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos depot = new BlockPos(6, 2, 8);
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        helper.setBlock(STATION, ModBlocks.FEEDING_STATION.get());
        put(helper, depot, ModItems.PLANT_FEED.get(), 60);
        put(helper, STATION, ModItems.PLANT_FEED.get(), 40);
        resident(helper, "triceratops", new BlockPos(8, 2, 14)).setNoAi(true);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        BradEntity near = helper.spawn(ModEntities.BRAD.get(), new BlockPos(9, 2, 6));
        BradEntity chosen = helper.spawn(ModEntities.BRAD.get(), new BlockPos(36, 2, 36));
        helper.onEachTick(() -> helper.assertTrue(near.carried().isEmpty(), "the wrong one works"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().data().unit(near.unitId()) != null && facility().data().unit(chosen.unitId()) != null, "not registered"))
                .thenExecute(() -> {
                    var station = facility().devices().at(helper.getLevel(), helper.absolutePos(STATION)).orElseThrow();
                    for (int i = 0; i < 100 && facility().supplies().keeper(facility().devices().at(helper.getLevel(), station.pos()).orElseThrow()).filter(chosen.unitId()::equals).isEmpty(); i++) {
                        facility().tablets().perform(staff, TabletAction.FEEDER_NEXT, Supplies.id(station));
                    }
                    ((Container) helper.getLevel().getBlockEntity(helper.absolutePos(STATION))).clearContent();
                    put(helper, STATION, ModItems.PLANT_FEED.get(), 2);
                })
                .thenWaitUntil(() -> helper.assertTrue(count(helper, STATION, ModItems.PLANT_FEED.get()) >= 32, "plants: %d, %s, keeper %s".formatted(count(helper, STATION, ModItems.PLANT_FEED.get()), chosen.activity(),
                        facility().supplies().keeper(facility().devices().at(helper.getLevel(), helper.absolutePos(STATION)).orElseThrow()))))
                .thenExecute(() -> {
                    PlayerGameTests.leave(helper, staff);
                    finish(helper, depot, STATION);
                })
                .thenSucceed();
    }

    /** The plane does not reach the second depot, so a robot carries on what is there for it, and leaves some behind. */
    @GameTest(template = "field", batch = "supply_far", timeoutTicks = 8000, skyAccess = true)
    public static void robotsFillADepotFarFromTheBeacon(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos beacon = new BlockPos(3, 2, 3);
        BlockPos hub = new BlockPos(8, 2, 4);
        BlockPos far = new BlockPos(74, 2, 40);
        helper.setBlock(beacon, ModBlocks.LANDING_BEACON.get());
        helper.setBlock(hub, ModBlocks.SUPPLY_DEPOT.get());
        helper.setBlock(far, ModBlocks.SUPPLY_DEPOT.get());
        put(helper, hub, ModItems.PLANT_FEED.get(), 60);
        put(helper, hub, ModItems.DINOSAUR_MEDICINE.get(), 40);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(12, 2, 10));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(count(helper, far, ModItems.DINOSAUR_MEDICINE.get()) == 16 && count(helper, far, ModItems.PLANT_FEED.get()) == 44,
                        "medicine %d, plants %d, %s at %s".formatted(count(helper, far, ModItems.DINOSAUR_MEDICINE.get()), count(helper, far, ModItems.PLANT_FEED.get()), brad.activity(), helper.relativeVec(brad.position()))))
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(count(helper, hub, ModItems.PLANT_FEED.get()) == 16 && count(helper, hub, ModItems.DINOSAUR_MEDICINE.get()) == 24, "the first depot was emptied");
                    finish(helper, beacon, hub, far);
                })
                .thenSucceed();
    }

    /** Two hundred blocks through land where nobody is, without any beacon, because a person asked for it on the tablet. */
    @GameTest(template = "field", batch = "supply_request", timeoutTicks = 24000, skyAccess = true)
    public static void suppliesAreBroughtToWhereNobodyIs(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BatchCleanup.letLandLoad(helper);
        BlockPos from = new BlockPos(8, 2, 8);
        helper.setBlock(from, ModBlocks.SUPPLY_DEPOT.get());
        put(helper, from, ModItems.DINOSAUR_MEDICINE.get(), 12);
        // The test land has an invisible wall around it.
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(4, 0, 80), new BlockPos(30, 8, 84))) {
            helper.setBlock(pos.immutable(), pos.getY() == 0 && pos.getZ() < 82 ? Blocks.STONE : Blocks.AIR); // And a step down to the land outside.
        }
        BlockPos column = helper.absolutePos(new BlockPos(20, 2, 208));
        helper.getLevel().getChunk(column);
        BlockPos far = helper.getLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        helper.getLevel().setBlockAndUpdate(far, ModBlocks.SUPPLY_DEPOT.get().defaultBlockState());
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(12, 2, 10));
        ServerPlayer player = PlayerGameTests.player(helper, AccessLevel.STAFF);
        UUID id = Supplies.id(facility().devices().at(helper.getLevel(), far).orElseThrow());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(!helper.getLevel().isLoaded(far), "the far depot stays loaded"))
                .thenExecute(() -> {
                    helper.assertTrue(brad.carried().isEmpty() && count(helper, from, ModItems.DINOSAUR_MEDICINE.get()) == 12, "somebody went without being asked");
                    facility().tablets().perform(player, TabletAction.SUPPLY_BRING, id);
                    helper.assertTrue(facility().supplies().isRequested(facility().devices().at(helper.getLevel(), far).orElseThrow()), "refused: " + facility().supplies().request(id));
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().isLoaded(far) && helper.getLevel().getBlockEntity(far) instanceof Container box && box.countItem(ModItems.DINOSAUR_MEDICINE.get()) == 12,
                        "%s at %s, left %d, far depot %s, wanted %s, far at %s".formatted(brad.activity(), helper.relativeVec(brad.position()), count(helper, from, ModItems.DINOSAUR_MEDICINE.get()), helper.getLevel().isLoaded(far),
                        facility().supplies().isRequested(facility().devices().at(helper.getLevel(), far).orElseThrow()), helper.relativeVec(Vec3.atBottomCenterOf(far)))))
                .thenWaitUntil(() -> helper.assertTrue(!facility().supplies().isRequested(facility().devices().at(helper.getLevel(), far).orElseThrow()), "goes on although there is nothing left"))
                .thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(brad.position()).z < 20, "does not come back, at " + helper.relativeVec(brad.position())))
                .thenExecute(() -> {
                    helper.getLevel().getChunk(far);
                    if (helper.getLevel().getBlockEntity(far) instanceof Container box) {
                        box.clearContent();
                    }
                    helper.getLevel().setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
                    PlayerGameTests.leave(helper, player);
                    finish(helper, from);
                })
                .thenSucceed();
    }

    // --- The plane ---

    @GameTest(template = "field", batch = "supply_plane", timeoutTicks = 2400, skyAccess = true)
    public static void planeLandsOnWaterAndFillsTheDepot(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BatchCleanup.letLandLoad(helper);
        BlockPos beacon = new BlockPos(3, 3, 40);
        BlockPos depot = new BlockPos(3, 3, 36);
        // A pool with a stone rim, and a dock at its western end.
        for (int x = 0; x < 80; x++) {
            for (int z = 0; z < 80; z++) {
                boolean rim = x == 0 || x == 79 || z == 0 || z == 79;
                boolean dock = x <= 4 && z >= 30 && z <= 46;
                helper.setBlock(new BlockPos(x, 2, z), rim || dock ? Blocks.STONE : Blocks.WATER);
            }
        }
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        SeaplaneEntity[] plane = new SeaplaneEntity[1];
        helper.startSequence()
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(facility().flights().call(staff) == Flights.Answer.NO_BEACON, "came without a beacon");
                    helper.setBlock(beacon, ModBlocks.LANDING_BEACON.get());
                    helper.assertTrue(facility().flights().call(stranger) == Flights.Answer.DENIED, "a stranger called it");
                    Flights.Answer answer = facility().flights().call(staff);
                    helper.assertTrue(answer == Flights.Answer.COMING, "answer: " + answer);
                    plane[0] = facility().flights().plane().orElseThrow();
                    helper.assertTrue(!plane[0].isAfloat(), "it starts on the water");
                    helper.assertTrue(facility().flights().call(staff) == Flights.Answer.ALREADY_COMING, "a second plane");
                })
                .thenWaitUntil(() -> {
                    plane[0] = facility().flights().plane().orElse(plane[0]); // One that was lost is sent again.
                    helper.assertTrue(plane[0].phase() == SeaplaneEntity.Phase.UNLOADING, "not at the dock: %s, %d ticks old, removed %s, at %s".formatted(
                            plane[0].phase(), plane[0].tickCount, plane[0].getRemovalReason(), helper.relativeVec(plane[0].position())));
                })
                .thenExecute(() -> {
                    helper.assertTrue(plane[0].isAfloat() && helper.getLevel().getBlockState(plane[0].blockPosition()).is(Blocks.WATER),
                            "it stands on " + helper.getLevel().getBlockState(plane[0].blockPosition()));
                    helper.assertTrue(plane[0].position().distanceTo(helper.absolutePos(beacon).getCenter()) < 26, "far away from the dock");
                })
                .thenWaitUntil(() -> helper.assertTrue(count(helper, depot, ModItems.DINOSAUR_MEDICINE.get()) == 32 && count(helper, depot, ModItems.REPAIR_PARTS.get()) == 16, "not unloaded"))
                .thenExecute(() -> helper.assertTrue(count(helper, depot, ModItems.MEAT_FEED.get()) == 128 && count(helper, depot, ModItems.PLANT_FEED.get()) == 128, "feed is missing"))
                .thenWaitUntil(() -> helper.assertTrue(plane[0].isRemoved(), "still here, phase " + plane[0].phase()))
                .thenWaitUntil(() -> helper.assertTrue(facility().flights().plane().isEmpty(), "still listed"))
                .thenExecute(() -> {
                    helper.assertTrue(facility().data().nextFlight() > facility().now() + 24000, "it comes again at once");
                    helper.assertTrue(facility().flights().call(staff) == Flights.Answer.NOTHING_NEEDED, "it brings more than there is need for");
                    PlayerGameTests.leave(helper, staff);
                    PlayerGameTests.leave(helper, stranger);
                    finish(helper, beacon, depot);
                    BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(79, 2, 79)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
                })
                .thenSucceed();
    }

    /** On a dry field it stays away and says why. */
    @GameTest(template = "empty", batch = "supply_dry")
    public static void planeNeedsWater(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        BlockPos beacon = new BlockPos(3, 2, 3);
        BlockPos depot = new BlockPos(6, 2, 3);
        helper.setBlock(beacon, ModBlocks.LANDING_BEACON.get());
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        helper.assertTrue(facility().flights().call(staff) == Flights.Answer.NO_DEPOT, "came without a depot");
        helper.setBlock(depot, ModBlocks.SUPPLY_DEPOT.get());
        Flights.Answer answer = facility().flights().call(staff);
        helper.assertTrue(answer == Flights.Answer.NO_WATER, "answer: " + answer);
        PlayerGameTests.leave(helper, staff);
        finish(helper, beacon, depot);
        helper.succeed();
    }

    // --- Settings ---

    @GameTest(template = "empty", batch = "supply_settings")
    public static void settingsTakeCreativeModeOrAnAdministrator(GameTestHelper helper) {
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer admin = PlayerGameTests.player(helper, AccessLevel.ADMIN);
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        FacilitySettings before = facility().data().settings();
        staff.setGameMode(GameType.SURVIVAL);
        stranger.setGameMode(GameType.CREATIVE);
        admin.setGameMode(GameType.SURVIVAL);
        UUID food = Setting.FOOD_USE.id();
        facility().tablets().perform(staff, TabletAction.SETTING_NEXT, food);
        facility().tablets().perform(stranger, TabletAction.SETTING_NEXT, food);
        helper.assertTrue(facility().data().settings().equals(before), "changed without the right to");
        staff.setGameMode(GameType.CREATIVE);
        facility().tablets().perform(staff, TabletAction.SETTING_NEXT, food);
        helper.assertTrue(facility().data().settings().equals(before.turned(Setting.FOOD_USE, true)), "creative mode does not count");
        facility().tablets().perform(admin, TabletAction.SETTING_PREVIOUS, food);
        helper.assertTrue(facility().data().settings().equals(before), "an administrator may not");
        for (ServerPlayer player : new ServerPlayer[]{staff, admin, stranger}) {
            PlayerGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    // --- Helpers ---

    /** Up to the ceiling, because raptors jump onto anything lower and then sulk up there. */
    private static void walls(GameTestHelper helper) {
        for (int i = 0; i < 16; i++) {
            for (int y = 2; y < 8; y++) {
                for (BlockPos pos : new BlockPos[]{new BlockPos(i, y, 0), new BlockPos(i, y, 15), new BlockPos(0, y, i), new BlockPos(15, y, i)}) {
                    helper.setBlock(pos, Blocks.STONE);
                }
            }
        }
    }

    private static Mob resident(GameTestHelper helper, String species, BlockPos at) {
        helper.setDayTime(4000);
        Mob dinosaur = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
        UUID id = dinosaur.getUUID();
        BlockPos a = helper.absolutePos(BlockPos.ZERO);
        BlockPos b = helper.absolutePos(new BlockPos(15, 7, 15));
        facility().register(dinosaur, "Test " + species);
        facility().addArea(ContainmentArea.between(id, "Supply " + id, helper.getLevel().dimension().location().toString(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        facility().assign(id, Optional.of(id));
        return dinosaur;
    }

    private static Set<Ration> diet(GameTestHelper helper, String species) {
        Mob dinosaur = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)).create(helper.getLevel());
        return FacilityEvents.GATEWAY.diet(dinosaur);
    }

    private static String hungry(GameTestHelper helper, Mob raptor) {
        return "still hungry: %d, at %s, eating %s, asleep %s, incident %s, %s, path %s, time %d".formatted(energy(raptor), helper.relativeVec(raptor.position()),
                facility().feeding().isEating(raptor.getUUID()), FacilityEvents.GATEWAY.read(raptor).asleep(), facility().security().incident(raptor.getUUID()).isPresent(),
                FacilityEvents.GATEWAY.vitals(raptor), raptor.getNavigation().getPath(), helper.getLevel().getDayTime() % 24000);
    }

    private static void starve(Mob dinosaur) {
        var metabolism = ((DinosaurEntity) dinosaur).getMetabolism();
        metabolism.setEnergy(metabolism.getMaxEnergy() * 3 / 10);
        metabolism.setWater(metabolism.getMaxWater() * 4 / 10);
    }

    private static int energy(Mob dinosaur) {
        return FacilityEvents.GATEWAY.vitals(dinosaur).energy();
    }

    private static int water(Mob dinosaur) {
        return FacilityEvents.GATEWAY.vitals(dinosaur).water();
    }

    private static void put(GameTestHelper helper, BlockPos at, Item item, int count) {
        Container box = helper.getBlockEntity(at);
        for (int slot = 0; slot < box.getContainerSize(); slot++) {
            if (box.getItem(slot).isEmpty()) {
                box.setItem(slot, new ItemStack(item, count));
                return;
            }
        }
    }

    private static int count(GameTestHelper helper, BlockPos at, Item item) {
        Container box = helper.getBlockEntity(at);
        return box.countItem(item);
    }

    /** Leaves nothing behind that could keep robots, dinosaurs or the plane busy in the next test. */
    private static void finish(GameTestHelper helper, BlockPos... devices) {
        for (BlockPos device : devices) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(device)) instanceof Container box) {
                box.clearContent();
            }
            helper.setBlock(device, Blocks.AIR);
        }
        BatchCleanup.reset(helper.getLevel());
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private SupplyGameTests() {}
}
