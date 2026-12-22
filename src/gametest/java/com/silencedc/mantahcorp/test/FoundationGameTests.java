package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Runs the foundation in a real server world with real Jurassic Reborn dinosaurs. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FoundationGameTests {
    /** Height 1 is the floor of the test room, so things stand at height 2. */
    private static final BlockPos INSIDE = new BlockPos(3, 2, 3);
    private static final BlockPos OUTSIDE = new BlockPos(12, 2, 12);

    @GameTest(template = "empty")
    public static void gatewayReadsVelociraptor(GameTestHelper helper) {
        Mob raptor = spawn(helper, "velociraptor");
        DinosaurReading reading = FacilityEvents.GATEWAY.read(raptor);
        helper.assertTrue(reading.speciesId().equals("jurassicreborn:velociraptor"), "species: " + reading.speciesId());
        helper.assertTrue(!reading.speciesName().contains("."), "species name is not translated: " + reading.speciesName());
        helper.assertTrue(reading.maxHealth() > 1 && reading.health() > 0, "health: " + reading);
        helper.assertTrue(reading.growthPercent() == 100, "growth: " + reading);
        helper.assertTrue(!reading.asleep() && !reading.carcass(), "state: " + reading);
        helper.assertTrue(facility().liveDinosaurs().find(raptor.getUUID()).isPresent(), "not indexed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gatewayTranquilizes(GameTestHelper helper) {
        Mob raptor = spawn(helper, "velociraptor");
        FacilityEvents.GATEWAY.tranquilize(raptor, 200);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(FacilityEvents.GATEWAY.read(raptor).asleep(), "the dinosaur woke up");
            helper.succeed();
        });
    }

    /** Every species must be readable, whatever its size or habitat. */
    @GameTest(template = "empty")
    public static void gatewayReadsEverySpecies(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        int species = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (!id.getNamespace().equals("jurassicreborn")) {
                continue;
            }
            Entity entity = null;
            try {
                entity = type.create(helper.getLevel());
                if (entity != null && FacilityEvents.GATEWAY.isDinosaur(entity)) {
                    DinosaurReading reading = FacilityEvents.GATEWAY.read(entity);
                    species++;
                    if (reading.maxHealth() <= 0 || reading.width() <= 0 || reading.speciesName().isBlank()) {
                        failures.add(id + " " + reading);
                    }
                }
            } catch (RuntimeException e) {
                failures.add(id + " " + e);
            } finally {
                if (entity != null) {
                    entity.discard();
                }
            }
        }
        com.silencedc.mantahcorp.MantahCorp.LOGGER.info("Read {} dinosaur species; {} problems {}", species, failures.size(), failures);
        helper.assertTrue(failures.isEmpty(), failures.size() + " unreadable: " + failures);
        helper.assertTrue(species >= 80, "only " + species + " species found");
        helper.succeed();
    }

    /** Escape, crew assignment, return, and release, end to end. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void escapeIsDetectedStaffedAndResolved(GameTestHelper helper) {
        Facility facility = facility();
        Mob raptor = spawn(helper, "velociraptor");
        UUID id = raptor.getUUID();
        DinosaurRecord record = facility.register(raptor, "Test raptor").orElseThrow();
        ContainmentArea area = area(helper);
        helper.assertTrue(facility.addArea(area), "area name taken");
        helper.assertTrue(facility.assign(id, Optional.of(area.id())), "assignment refused");

        BlockPos post = helper.absolutePos(OUTSIDE);
        FacilityPos position = new FacilityPos(helper.getLevel().dimension().location().toString(), post.getX(), post.getY(), post.getZ());
        List<TestUnit> units = new ArrayList<>();
        for (UnitType type : List.of(UnitType.BRAD, UnitType.BRAD, UnitType.BRAD_X, UnitType.DRONE, UnitType.DRONE, UnitType.DRONE, UnitType.DRONE)) {
            TestUnit unit = new TestUnit(type, position, 1);
            facility.connect(unit);
            units.add(unit);
        }

        helper.startSequence()
                .thenIdle(100)
                .thenExecute(() -> helper.assertTrue(facility.security().incident(id).isEmpty(), "false alarm"))
                .thenExecute(() -> move(helper, raptor, OUTSIDE))
                .thenWaitUntil(() -> {
                    Incident incident = facility.security().incident(id).orElse(null);
                    helper.assertTrue(incident != null, "escape of " + record.name() + " not detected");
                    helper.assertTrue(incident.crew().size() == incident.plan().total(),
                            "crew is " + incident.crew().size() + " of " + incident.plan().total());
                })
                .thenExecute(() -> move(helper, raptor, INSIDE))
                .thenWaitUntil(() -> helper.assertTrue(facility.security().incident(id).isEmpty(), "return not detected"))
                .thenExecute(() -> {
                    for (TestUnit unit : units) {
                        helper.assertTrue(facility.security().assignmentOf(unit.unitId()).isEmpty(), "unit was not released");
                        facility.disconnect(unit, true);
                    }
                    facility.removeArea(area.id());
                    helper.assertTrue(facility.unregister(id), "not registered");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void removedDinosaurLeavesTheIndex(GameTestHelper helper) {
        Mob raptor = spawn(helper, "velociraptor");
        UUID id = raptor.getUUID();
        raptor.discard();
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(facility().liveDinosaurs().all().stream().noneMatch(e -> e.getUUID().equals(id)), "leaked");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void otherMobsAreNotDinosaurs(GameTestHelper helper) {
        Entity cow = helper.spawn(EntityType.COW, INSIDE);
        helper.assertTrue(facility().register(cow, "").isEmpty(), "a cow was registered");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void facilityDataSurvivesSavingAndLoading(GameTestHelper helper) {
        Facility facility = facility();
        Mob raptor = spawn(helper, "velociraptor");
        facility.register(raptor, "Saved raptor").orElseThrow();
        ContainmentArea area = area(helper);
        facility.addArea(area);
        facility.assign(raptor.getUUID(), Optional.of(area.id()));

        CompoundTag saved = facility.data().save(new CompoundTag(), helper.getLevel().registryAccess());
        FacilityData loaded = FacilityData.load(saved, helper.getLevel().registryAccess());
        DinosaurRecord record = loaded.dinosaur(raptor.getUUID());
        helper.assertTrue(facility.data().dinosaur(raptor.getUUID()).equals(record), "dinosaur changed: " + record);
        helper.assertTrue(area.equals(loaded.area(area.id())), "area changed");
        helper.assertTrue(List.copyOf(loaded.log()).equals(List.copyOf(facility.data().log())), "log changed");
        helper.assertTrue(saved.equals(loaded.save(new CompoundTag(), helper.getLevel().registryAccess())), "second save differs");

        facility.removeArea(area.id());
        facility.unregister(raptor.getUUID());
        helper.succeed();
    }

    /** A file we cannot read must be kept, never replaced. */
    @GameTest(template = "empty")
    public static void unreadableFacilityDataIsKept(GameTestHelper helper) {
        CompoundTag state = new CompoundTag();
        state.putString("format", "nonsense");
        CompoundTag broken = new CompoundTag();
        broken.put("state", state);
        FacilityData loaded = FacilityData.load(broken, helper.getLevel().registryAccess());
        CompoundTag saved = loaded.save(new CompoundTag(), helper.getLevel().registryAccess());
        helper.assertTrue(state.equals(saved.getCompound("unreadable_state")), "original data was lost");
        helper.succeed();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    /** Spawned without AI, so only the test moves it. */
    private static Mob spawn(GameTestHelper helper, String species) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species));
        Mob mob = (Mob) helper.spawn(type, INSIDE);
        mob.setNoAi(true);
        return mob;
    }

    private static void move(GameTestHelper helper, Mob mob, BlockPos to) {
        Vec3 target = helper.absoluteVec(Vec3.atBottomCenterOf(to));
        mob.moveTo(target.x, target.y, target.z);
    }

    private static ContainmentArea area(GameTestHelper helper) {
        BlockPos from = helper.absolutePos(new BlockPos(0, 0, 0));
        BlockPos to = helper.absolutePos(new BlockPos(6, 6, 6));
        return ContainmentArea.between(UUID.randomUUID(), "Test " + UUID.randomUUID(),
                helper.getLevel().dimension().location().toString(),
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
    }

    private FoundationGameTests() {}
}
