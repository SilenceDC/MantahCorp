package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.behavior.Comfort.Cause;
import com.silencedc.mantahcorp.behavior.Habitat;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Behavior.Answer;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** How dinosaurs feel, experiments with them, coming home on call, and breaking out. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BehaviorGameTests {
    private static final BlockPos GATE = new BlockPos(11, 2, 22);
    private static final BlockPos POST = new BlockPos(8, 2, 10);
    private static final BlockPos FEEDER = new BlockPos(16, 2, 10);

    @GameTest(template = "empty", batch = "behavior_species")
    public static void everySpeciesHasAHabitat(GameTestHelper helper) {
        List<String> unknown = new ArrayList<>();
        StringBuilder herds = new StringBuilder();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            if (!id.startsWith("jurassicreborn:")) {
                continue;
            }
            Entity entity = type.create(helper.getLevel());
            if (entity != null && FacilityEvents.GATEWAY.isDinosaur(entity)) {
                int company = FacilityEvents.GATEWAY.company(entity);
                if (company > 0) {
                    herds.append(' ').append(id.substring(15)).append('=').append(company);
                }
                if (!FacilityEvents.GATEWAY.read(entity).marine() && !Habitat.knows(id)) {
                    unknown.add(id);
                }
                entity.discard();
            }
        }
        MantahCorp.LOGGER.info("Herds:{}", herds);
        helper.assertTrue(unknown.isEmpty(), "nobody knows what they like: " + unknown);
        helper.succeed();
    }

    /** A sound, a reaction, and then people know more than before. */
    @GameTest(template = "hall", batch = "behavior_test", timeoutTicks = 2400, skyAccess = true)
    public static void experimentShowsTheCharacter(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        pen(helper);
        Mob raptor = resident(helper, "velociraptor", new BlockPos(14, 2, 15));
        UUID id = raptor.getUUID();
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 35, 35);
        int before = facility().laboratory().record().points();
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(facility().behavior().test(id) == Answer.NO_POST, "without a post");
                    helper.setBlock(POST, ModBlocks.BEHAVIOR_POST.get());
                    facility().tablets().perform(staff, TabletAction.BEHAVIOR_TEST, id);
                    helper.assertTrue(facility().behavior().activity(id).isPresent(), "refused: " + facility().behavior().test(id));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().mood(id).studied(), "does %s at %s".formatted(facility().behavior().activity(id), helper.relativeVec(raptor.position()))))
                .thenExecute(() -> {
                    helper.assertTrue(facility().laboratory().record().points() == before + 10, "learned nothing");
                    helper.assertTrue(facility().behavior().test(id) == Answer.ALREADY_KNOWN && facility().behavior().play(id) == Answer.RESTING, "no rest");
                    facility().behavior().rest(id);
                    helper.assertTrue(facility().behavior().play(id) == Answer.STARTED, "does not play");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().activity(id).isEmpty(), "plays for ever"))
                .thenExecute(() -> {
                    helper.assertTrue(facility().behavior().play(id) == Answer.RESTING, "the game does not count");
                    helper.assertTrue(gate(helper).mode() == DoorMode.AUTOMATIC && !facility().doors().isOpen(gate(helper).id()), "the gate is open");
                    PlayerGameTests.leave(helper, staff);
                    finish(helper, raptor);
                })
                .thenSucceed();
    }

    /** Three lessons with a treat, and then it comes home through the gate all by itself. */
    @GameTest(template = "hall", batch = "behavior_recall", timeoutTicks = 8000, skyAccess = true)
    public static void trainedDinosaurComesHomeWhenCalled(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        pen(helper);
        helper.setBlock(POST, ModBlocks.BEHAVIOR_POST.get());
        helper.setBlock(FEEDER, ModBlocks.FEEDING_STATION.get());
        Mob raptor = resident(helper, "velociraptor", new BlockPos(14, 2, 15));
        UUID id = raptor.getUUID();
        helper.onEachTick(() -> {
            if (facility().behavior().activity(id).isEmpty() && facility().behavior().mood(id).lessons() > 0 && !facility().behavior().mood(id).isTrained()) {
                facility().behavior().rest(id);
                facility().behavior().teach(id);
            }
        });
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(facility().behavior().teach(id) == Answer.NO_TREAT, "learns for nothing");
                    ((Container) helper.getLevel().getBlockEntity(helper.absolutePos(FEEDER))).setItem(0, new ItemStack(ModItems.MEAT_FEED.get(), 8));
                    helper.assertTrue(facility().behavior().recall(id) == Answer.NOT_TRAINED, "comes without training");
                    Answer answer = facility().behavior().teach(id);
                    helper.assertTrue(answer == Answer.STARTED, "refused: " + answer);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().mood(id).isTrained(), "%d lessons, does %s at %s".formatted(facility().behavior().mood(id).lessons(), facility().behavior().activity(id), helper.relativeVec(raptor.position()))))
                .thenExecute(() -> {
                    helper.assertTrue(((Container) helper.getLevel().getBlockEntity(helper.absolutePos(FEEDER))).countItem(ModItems.MEAT_FEED.get()) <= 5, "the treats are still there");
                    Vec3 out = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(30, 2, 34)));
                    raptor.teleportTo(out.x, out.y, out.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent(), "nobody noticed"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isEmpty() && helper.relativeVec(raptor.position()).z < 22,
                        "does %s at %s, %s".formatted(facility().behavior().activity(id), helper.relativeVec(raptor.position()), facility().guide().describe(id))))
                .thenWaitUntil(() -> helper.assertTrue(!facility().doors().isPassable(gate(helper).id()), "the gate stays open"))
                .thenExecute(() -> finish(helper, raptor))
                .thenSucceed();
    }

    /** A locked gate holds. An unlocked one does not, and then it is an escape. */
    @GameTest(template = "hall", batch = "behavior_outbreak", timeoutTicks = 4000, skyAccess = true)
    public static void furiousDinosaurBreaksThroughAGate(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        pen(helper);
        Mob raptor = resident(helper, "velociraptor", new BlockPos(14, 2, 15));
        UUID id = raptor.getUUID();
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    facility().doors().setMode(gate(helper).id(), DoorMode.LOCKED);
                    helper.assertTrue(facility().behavior().provoke(id), "found no gate");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().activity(id).isEmpty(), "at " + helper.relativeVec(raptor.position())))
                .thenExecute(() -> {
                    helper.assertTrue(facility().data().log().stream().anyMatch(entry -> entry.key().endsWith("gate_held")), "it never came to the gate");
                    helper.assertTrue(helper.relativeVec(raptor.position()).z < 22 && !facility().doors().isOpen(gate(helper).id()), "a locked gate broke");
                    facility().doors().setMode(gate(helper).id(), DoorMode.AUTOMATIC);
                    helper.assertTrue(facility().behavior().provoke(id), "found no gate the second time");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).isPresent() && helper.relativeVec(raptor.position()).z > 23,
                        "does %s at %s".formatted(facility().behavior().activity(id), helper.relativeVec(raptor.position()))))
                .thenWaitUntil(() -> helper.assertTrue(!facility().doors().isPassable(gate(helper).id()), "the gate stays open"))
                .thenExecute(() -> finish(helper, raptor))
                .thenSucceed();
    }

    /** It freezes in the arctic, and with one button the dome suits it. Afterwards it calms down again. */
    @GameTest(template = "site", batch = "behavior_dome", timeoutTicks = 6000, skyAccess = true)
    public static void domeCanBeMadeToSuitItsDinosaurs(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        var plan = facility().domes().build(helper.getLevel(), helper.absolutePos(new BlockPos(20, 2, 20)), "Moody", new DomeShape(12, 10), Direction.EAST, DomeEntrances.PEOPLE, false, false);
        UUID id = facility().data().domes().stream().filter(dome -> dome.name().equals("Moody")).findFirst().map(DomeRecord::id).orElse(null);
        helper.assertTrue(id != null, "not built: " + plan);
        Mob[] raptor = new Mob[1];
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        PlayerGameTests.stand(helper, staff, 70, 70);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "still building"))
                .thenExecute(() -> {
                    facility().domes().setClimate(id, Climate.of(ClimatePreset.ARCTIC), "Test");
                    raptor[0] = spawn(helper, "velociraptor", new BlockPos(20, 2, 20));
                    facility().register(raptor[0], "Frosty");
                    facility().assign(raptor[0].getUUID(), dome(id).area());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().strains(raptor[0].getUUID()).stream().anyMatch(strain -> strain.cause() == Cause.COLD),
                        "does not freeze: " + facility().behavior().strains(raptor[0].getUUID())))
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().mood(raptor[0].getUUID()).stress() > 8, "stress " + facility().behavior().mood(raptor[0].getUUID()).stress()))
                .thenExecute(() -> {
                    facility().tablets().perform(staff, TabletAction.BEHAVIOR_SUIT, raptor[0].getUUID());
                    helper.assertTrue(dome(id).climate().preset() == ClimatePreset.DESERT, "now " + dome(id).climate());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().behavior().strains(raptor[0].getUUID()).stream().noneMatch(strain -> strain.cause() == Cause.COLD), "still freezes"))
                .thenExecute(() -> {
                    PlayerGameTests.leave(helper, staff);
                    finish(helper, raptor[0]);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = "behavior_saved", timeoutTicks = 600)
    public static void moodsAreSavedAndCanBeSwitchedOff(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        Mob raptor = spawn(helper, "velociraptor", new BlockPos(8, 2, 8));
        raptor.setNoAi(true);
        UUID id = raptor.getUUID();
        facility().register(raptor, "Moody");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().data().mood(id) != null, "nobody looked"))
                .thenExecute(() -> {
                    var registries = helper.getLevel().registryAccess();
                    FacilityData loaded = FacilityData.load(facility().data().save(new CompoundTag(), registries), registries);
                    helper.assertTrue(facility().data().mood(id).equals(loaded.mood(id)), "changed: " + loaded.mood(id));
                    facility().change(Setting.MOODS, true, "Test");
                    helper.assertTrue(facility().behavior().play(id) == Answer.OFF, "still on");
                    facility().change(Setting.MOODS, true, "Test");
                    facility().unregister(id);
                    helper.assertTrue(facility().data().mood(id) == null, "never forgotten");
                    finish(helper, raptor);
                })
                .thenSucceed();
    }

    // --- Helpers ---

    /** Walls of stone from 3 to 22, with a gate in the south, and a containment area inside. */
    private static void pen(GameTestHelper helper) {
        helper.setDayTime(4000);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(3, 2, 3), new BlockPos(22, 7, 22))) {
            boolean wall = pos.getX() == 3 || pos.getX() == 22 || pos.getZ() == 3 || pos.getZ() == 22;
            helper.setBlock(pos.immutable(), wall ? Blocks.STONE : Blocks.AIR);
        }
        BlockPos to = GATE.offset(3, 3, 0);
        BlockPos.betweenClosed(GATE, to).forEach(pos -> helper.setBlock(pos.immutable(), (Block) ModBlocks.CONTAINMENT_GATE.get()));
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), "Pen", helper.getLevel().dimension().location().toString(), x(helper, 4), y(helper, 1), z(helper, 4), x(helper, 21), y(helper, 8), z(helper, 21));
        facility().addArea(area);
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(GATE), helper.absolutePos(to));
        helper.assertTrue(result.equals("connected_door"), "got " + result);
        facility().areas().link(area.id(), gate(helper).id(), true);
    }

    private static int x(GameTestHelper helper, int x) {
        return helper.absolutePos(new BlockPos(x, 0, 0)).getX();
    }

    private static int y(GameTestHelper helper, int y) {
        return helper.absolutePos(new BlockPos(0, y, 0)).getY();
    }

    private static int z(GameTestHelper helper, int z) {
        return helper.absolutePos(new BlockPos(0, 0, z)).getZ();
    }

    private static DoorRecord gate(GameTestHelper helper) {
        return facility().doors().at(helper.getLevel(), helper.absolutePos(GATE)).orElseThrow();
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static Mob spawn(GameTestHelper helper, String species, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static Mob resident(GameTestHelper helper, String species, BlockPos at) {
        Mob dinosaur = spawn(helper, species, at);
        facility().register(dinosaur, "Test " + species);
        facility().assign(dinosaur.getUUID(), Optional.of(facility().areaByName("Pen").orElseThrow().id()));
        return dinosaur;
    }

    private static void finish(GameTestHelper helper, Entity dinosaur) {
        dinosaur.discard();
        for (BlockPos device : List.of(POST, FEEDER)) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(device)) instanceof Container box) {
                box.clearContent();
            }
        }
        if (helper.getBlockState(POST).is(ModBlocks.BEHAVIOR_POST.get())) {
            helper.setBlock(POST, Blocks.AIR);
        }
        if (helper.getBlockState(FEEDER).is(ModBlocks.FEEDING_STATION.get())) {
            helper.setBlock(FEEDER, Blocks.AIR);
        }
        BatchCleanup.reset(helper.getLevel());
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private BehaviorGameTests() {}
}
