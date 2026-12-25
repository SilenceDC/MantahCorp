package com.silencedc.mantahcorp.test;

import net.minecraft.world.phys.Vec3;
import com.mojang.serialization.JsonOps;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.medical.BayRecord;
import com.silencedc.mantahcorp.medical.HistoryEntry;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.medical.MedicalCase.Stage;
import com.silencedc.mantahcorp.medical.MedicalRecord;
import com.silencedc.mantahcorp.medical.MonitorBlock;
import com.silencedc.mantahcorp.medical.MonitorBlockEntity;
import com.silencedc.mantahcorp.medical.QuarantinePanelBlock;
import com.silencedc.mantahcorp.medical.ScanReport;
import com.silencedc.mantahcorp.medical.TreatmentArmBlockEntity;
import com.silencedc.mantahcorp.medical.Triage;
import com.silencedc.mantahcorp.medical.VeterinaryScannerItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEffects;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Scanner, medicine, treatment bays, and whole rescues with real dinosaurs. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MedicalGameTests {
    private static final BlockPos PADDOCK_FROM = new BlockPos(24, 0, 12);
    private static final BlockPos PADDOCK_TO = new BlockPos(39, 17, 28);

    // --- Tools ---

    @GameTest(template = "empty", batch = "medical_scanner")
    public static void scannerShowsWhatIsTrue(GameTestHelper helper) {
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(5, 2, 5));
        Mob trike = dinosaur(helper, "triceratops", new BlockPos(11, 2, 11));
        raptor.setNoAi(true);
        trike.setNoAi(true);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        helper.runAfterDelay(5, () -> {
            ScanReport stranger = VeterinaryScannerItem.scan(staff, trike);
            helper.assertTrue(!stranger.registered() && !stranger.needsAttention() && stranger.advice().equals("none"), "healthy trike: " + stranger);
            helper.assertTrue(stranger.vitals().health() == trike.getHealth() && stranger.species().equals("jurassicreborn:triceratops"), "trike: " + stranger);

            facility().register(raptor, "Blue");
            facility().tracking().implant(raptor, true);
            raptor.setHealth(raptor.getMaxHealth() * 0.4F);
            raptor.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
            raptor.addEffect(new MobEffectInstance(ModEffects.ELECTRIFIED, 200));
            ScanReport report = VeterinaryScannerItem.scan(staff, raptor);
            helper.assertTrue(report.name().equals("Blue") && report.registered() && report.tracked() && report.chip().equals("none"), "raptor: " + report);
            helper.assertTrue(report.vitals().triage() == Triage.SERIOUS && report.needsAttention() && report.advice().equals("bay"), "raptor: " + report);
            helper.assertTrue(report.vitals().ailments().equals(List.of("effect.minecraft.poison")), "ailments: " + report.vitals().ailments());
            helper.assertTrue(!report.vitals().asleep() && report.growth() == FacilityEvents.GATEWAY.read(raptor).growthPercent(), "raptor: " + report);
            FacilityEvents.GATEWAY.tranquilize(raptor, 100);
            helper.assertTrue(VeterinaryScannerItem.scan(staff, raptor).vitals().asleep(), "does not notice that it sleeps");
            PlayerGameTests.leave(helper, staff);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "medical_injector", timeoutTicks = 900)
    public static void injectorHealsSlowlyAndCures(GameTestHelper helper) {
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(5, 2, 5));
        raptor.setNoAi(true);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        ItemStack medicine = new ItemStack(ModItems.DINOSAUR_MEDICINE.get(), 3);
        staff.getInventory().setItem(9, medicine);
        stranger.getInventory().setItem(9, new ItemStack(ModItems.DINOSAUR_MEDICINE.get(), 3));
        ItemStack injector = ModItems.MEDICINE_INJECTOR.toStack();
        float[] before = new float[1];
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    ModItems.MEDICINE_INJECTOR.get().useOnEntity(staff, injector, raptor);
                    helper.assertTrue(count(staff) == 3, "wasted a dose on a healthy dinosaur");
                    raptor.setHealth(raptor.getMaxHealth() * 0.6F);
                    raptor.addEffect(new MobEffectInstance(MobEffects.POISON, 4000));
                    before[0] = raptor.getHealth();
                    ModItems.MEDICINE_INJECTOR.get().useOnEntity(stranger, injector, raptor);
                    helper.assertTrue(!raptor.hasEffect(ModEffects.MENDING) && count(stranger) == 3, "a stranger used it");
                    ModItems.MEDICINE_INJECTOR.get().useOnEntity(staff, injector, raptor);
                    helper.assertTrue(raptor.hasEffect(ModEffects.MENDING) && count(staff) == 2, "no dose given, left " + count(staff));
                    helper.assertTrue(!raptor.hasEffect(MobEffects.POISON), "still poisoned");
                    helper.assertTrue(raptor.getHealth() == before[0], "healed at once");
                })
                .thenIdle(200)
                .thenExecute(() -> helper.assertTrue(raptor.getHealth() > before[0] && raptor.getHealth() < raptor.getMaxHealth(), "after 10 seconds: " + raptor.getHealth()))
                .thenWaitUntil(() -> helper.assertTrue(!raptor.hasEffect(ModEffects.MENDING), "still working"))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.getHealth() >= before[0] + raptor.getMaxHealth() * 0.15F, "healed only from %s to %s".formatted(before[0], raptor.getHealth()));
                    PlayerGameTests.leave(helper, staff);
                    PlayerGameTests.leave(helper, stranger);
                })
                .thenSucceed();
    }

    // --- Bays ---

    @GameTest(template = "hall", batch = "medical_bay", timeoutTicks = 400, skyAccess = true)
    public static void bayIsBuiltByMarkingItsFloor(GameTestHelper helper) {
        fill(helper, new BlockPos(3, 1, 3), new BlockPos(20, 1, 16), ModBlocks.MEDICAL_FLOOR.get());
        connect(helper, new BlockPos(3, 1, 3), new BlockPos(6, 1, 16), "too_small");
        helper.setBlock(new BlockPos(5, 1, 7), Blocks.STONE);
        connect(helper, new BlockPos(3, 1, 3), new BlockPos(9, 1, 14), "gaps");
        helper.setBlock(new BlockPos(5, 1, 7), ModBlocks.MEDICAL_FLOOR.get());
        connect(helper, new BlockPos(3, 1, 3), new BlockPos(9, 1, 14), "connected_bay");
        connect(helper, new BlockPos(9, 1, 14), new BlockPos(15, 1, 3), "already_used");
        BayRecord bay = facility().bays().at(helper.getLevel(), helper.absolutePos(new BlockPos(5, 1, 5))).orElseThrow();
        helper.assertTrue(!facility().bays().isFree(bay), "usable without an arm");
        helper.setBlock(new BlockPos(2, 2, 8), ModBlocks.TREATMENT_ARM.get());
        helper.setBlock(new BlockPos(10, 2, 8), ModBlocks.MEDICAL_CABINET.get());
        helper.setBlock(new BlockPos(30, 2, 30), ModBlocks.MEDICAL_CABINET.get()); // Too far away.
        cabinet(helper, new BlockPos(10, 2, 8)).setItem(0, new ItemStack(ModItems.DINOSAUR_MEDICINE.get(), 5));
        cabinet(helper, new BlockPos(30, 2, 30)).setItem(0, new ItemStack(ModItems.DINOSAUR_MEDICINE.get(), 5));
        helper.assertTrue(facility().bays().isFree(bay) && facility().bays().supplies(bay) == 5, "supplies: " + facility().bays().supplies(bay));
        Direction entry = bay.entry();
        connect(helper, new BlockPos(4, 1, 4), new BlockPos(6, 1, 6), "connected_bay_turned");
        helper.assertTrue(facility().bays().bay(bay.id()).orElseThrow().entry() == entry.getOpposite(), "not turned around");
        helper.setBlock(new BlockPos(6, 1, 6), Blocks.STONE);
        helper.succeedWhen(() -> helper.assertTrue(facility().data().bays().isEmpty(), "the bay is still there without its floor"));
    }

    // --- Rescues ---

    /** Not bad enough for a bay: a B.R.A.D. goes there, looks at it and gives it medicine. */
    @GameTest(template = "hall", batch = "medical_first_aid", timeoutTicks = 3000, skyAccess = true)
    public static void bradTreatsALightWoundOnTheSpot(GameTestHelper helper) {
        clinic(helper);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(12, 2, 5));
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(6, 2, 8));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(32, 2, 20));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor);
        long start = facility().now();
        Set<Stage> stages = watch(helper, id);
        boolean[] scanned = new boolean[1];
        helper.onEachTick(() -> scanned[0] |= brad.scanned() == raptor);
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(facility().medical().cases().isEmpty(), "a case for a healthy dinosaur");
                    raptor.setHealth(raptor.getMaxHealth() * 0.6F);
                })
                .thenWaitUntil(() -> helper.assertTrue(stages.contains(Stage.FIRST_AID), "stages " + stages + where(helper, id)))
                .thenExecute(() -> helper.assertTrue(!brad.isAlert(), "alarmed by a patient"))
                .thenWaitUntil(() -> helper.assertTrue(facility().medical().caseOf(id).isEmpty(), "still in care at " + raptor.getHealth() + where(helper, id)))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.getHealth() >= raptor.getMaxHealth() * Triage.WELL, "closed at " + raptor.getHealth());
                    helper.assertTrue(scanned[0], "never scanned");
                    helper.assertTrue(truck.cargo().isEmpty() && !stages.contains(Stage.TRANSPORT), "took it to a bay: " + stages);
                    helper.assertTrue(events(id, start).containsAll(List.of("found", "examined", "first_aid")), "history: " + events(id, start));
                    helper.assertTrue(facility().security().assignmentOf(brad.unitId()).isEmpty(), "the B.R.A.D. is still busy");
                })
                .thenSucceed();
    }

    @GameTest(template = "hall", batch = "medical_raptor", timeoutTicks = 8000, skyAccess = true)
    public static void hurtRaptorIsTreatedInTheBayAndBroughtHome(GameTestHelper helper) {
        rescue(helper, "velociraptor", 0.2F);
    }

    @GameTest(template = "hall", batch = "medical_trike", timeoutTicks = 12000, skyAccess = true)
    public static void hurtTriceratopsIsTreatedInTheBayAndBroughtHome(GameTestHelper helper) {
        rescue(helper, "triceratops", 0.3F);
    }

    /** Alert, examination, sleep, transport through a gate, treatment, and all the way back, without anybody's help. */
    private static void rescue(GameTestHelper helper, String species, float health) {
        BatchCleanup.reset(helper.getLevel()); // Repeated tests leave their robots behind.
        BayRecord bay = clinic(helper);
        // Platforms leave a slot of five blocks, a little wider than the truck.
        fill(helper, new BlockPos(3, 2, 27), new BlockPos(3, 2, 37), Blocks.STONE);
        fill(helper, new BlockPos(9, 2, 27), new BlockPos(9, 2, 37), Blocks.STONE);
        TransporterEntity truck = team(helper);
        Mob patient = dinosaur(helper, species, new BlockPos(32, 2, 20));
        UUID id = assign(helper, patient);
        long start = facility().now();
        Set<Stage> stages = watch(helper, id);
        boolean[] docked = new boolean[1];
        double[] healed = new double[1];
        float[] last = {-1};
        boolean[] arm = new boolean[1];
        List<String> course = new ArrayList<>();
        List<String> track = new ArrayList<>();
        helper.onEachTick(() -> {
            Vec3 place = helper.relativeVec(truck.position());
            if (truck.tickCount % 20 == 0 && track.size() < 1000) {
                track.add("%.0f,%.0f,%.0f".formatted(place.x, place.y, place.z));
                if (place.x < 0 || place.z < 0 || place.x > 40 || place.z > 40) {
                    course.add("truck got out: " + track.subList(Math.max(0, track.size() - 25), track.size()));
                    while (track.size() < 1000) {
                        track.add(""); // Once is enough.
                    }
                }
            }
            String now = facility().medical().caseOf(id).map(c -> c.stage().name()).orElse("-") + " %.0f%%".formatted(patient.getHealth() / patient.getMaxHealth() * 100);
            if (course.isEmpty() || !course.getLast().equals(now)) {
                course.add(now);
            }
            // Asleep, it recovers by itself so quickly that it might not need the bay any more.
            if (facility().medical().caseOf(id).filter(c -> c.stage() == Stage.EXAMINING).isPresent() && patient.getHealth() > patient.getMaxHealth() * health) {
                patient.setHealth(patient.getMaxHealth() * health);
            }
            if (facility().medical().caseOf(id).filter(c -> c.stage() == Stage.TREATMENT).isPresent()) {
                docked[0] |= truck.isDockedAt(bay);
                if (last[0] >= 0) {
                    healed[0] = Math.max(healed[0], (patient.getHealth() - last[0]) / patient.getMaxHealth());
                }
                last[0] = patient.getHealth();
                arm[0] |= helper.getBlockEntity(new BlockPos(2, 2, 31)) instanceof TreatmentArmBlockEntity a && a.work() != null;
            }
        });
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> patient.setHealth(patient.getMaxHealth() * health))
                .thenWaitUntil(() -> helper.assertTrue(stages.contains(Stage.TREATMENT), "not in the bay: " + course.subList(0, Math.min(30, course.size())) + where(helper, id) + ", truck " + at(helper, truck)))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(docked[0] && arm[0], "docked %s, arm %s".formatted(docked[0], arm[0]));
                    MonitorBlockEntity monitor = helper.getBlockEntity(new BlockPos(6, 4, 38));
                    helper.assertTrue(monitor.shown().state().equals("treating") && monitor.shown().hasPatient(), "the monitor shows " + monitor.shown());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().medical().caseOf(id).isEmpty(), "not finished: " + stages + where(helper, id) + ", truck " + at(helper, truck)))
                .thenExecute(() -> {
                    helper.assertTrue(patient.isAlive() && patient.getHealth() >= patient.getMaxHealth() * Triage.WELL, "health " + patient.getHealth());
                    helper.assertTrue(facility().isAtHome(id, patient.position()), "not at home: " + at(helper, patient));
                    helper.assertTrue(healed[0] < 0.1, "healed %.0f%% in one tick".formatted(healed[0] * 100));
                    helper.assertTrue(cabinet(helper, new BlockPos(10, 2, 34)).countItem(ModItems.DINOSAUR_MEDICINE.get()) < 64, "used no medicine");
                    helper.assertTrue(events(id, start).containsAll(List.of("found", "admitted", "treated", "returned")), "history: " + events(id, start));
                    helper.assertTrue(facility().bays().isFree(bay), "the bay is still taken");
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(near(helper, truck, new BlockPos(12, 2, 14), 5), "the truck does not go back to its place, it is at " + at(helper, truck));
                    for (SecurityRobot unit : units(helper)) {
                        helper.assertTrue(facility().security().assignmentOf(unit.unitId()).isEmpty(), unit.getName().getString() + " is still busy");
                    }
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** The bay is upstairs, and the patient below. The truck takes the elevator both ways. */
    @GameTest(template = "hall", batch = "medical_elevator", timeoutTicks = 12000, skyAccess = true)
    public static void patientRidesTheElevatorToTheBay(GameTestHelper helper) {
        int upper = 9;
        fill(helper, new BlockPos(0, upper, 0), new BlockPos(22, upper, 39), Blocks.STONE);
        fill(helper, new BlockPos(23, upper, 14), new BlockPos(31, upper, 18), ModBlocks.ELEVATOR_PLATFORM.get());
        helper.setBlock(new BlockPos(20, upper, 16), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(20, 1, 16), ModBlocks.FLOOR_MARKER.get());
        fill(helper, new BlockPos(23, 1, 14), new BlockPos(31, 1, 18), Blocks.AIR);
        connect(helper, new BlockPos(23, upper, 14), new BlockPos(31, upper, 18), "connected_elevator");
        BayRecord bay = clinic(helper, upper);
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(8, upper + 1, 8));
        helper.spawn(ModEntities.BRAD.get(), new BlockPos(3, 2, 6));
        helper.spawn(ModEntities.DRONE.get(), new BlockPos(3, 2, 10));
        helper.spawn(ModEntities.DRONE.get(), new BlockPos(7, 2, 10));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(8, 2, 20));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor, new BlockPos(0, 0, 0), new BlockPos(18, 7, 39));
        Set<Stage> stages = watch(helper, id);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> raptor.setHealth(raptor.getMaxHealth() * 0.35F))
                .thenWaitUntil(() -> helper.assertTrue(stages.contains(Stage.TREATMENT), "not in the bay: " + stages + where(helper, id) + ", truck " + at(helper, truck)))
                .thenExecute(() -> helper.assertTrue(truck.isDockedAt(bay) && raptor.getY() > helper.absolutePos(new BlockPos(0, upper, 0)).getY(), "treated in the wrong place"))
                .thenWaitUntil(() -> helper.assertTrue(facility().medical().caseOf(id).isEmpty(), "not finished: " + stages + where(helper, id) + ", truck " + at(helper, truck)))
                .thenExecute(() -> helper.assertTrue(facility().isAtHome(id, raptor.position()) && raptor.getY() < helper.absolutePos(new BlockPos(0, 5, 0)).getY(),
                        "not at home: " + at(helper, raptor)))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** One bay and one truck for two patients. The one that is worse goes first, and nobody is forgotten. */
    @GameTest(template = "hall", batch = "medical_two", timeoutTicks = 16000, skyAccess = true)
    public static void twoPatientsShareOneBay(GameTestHelper helper) {
        clinic(helper);
        TransporterEntity truck = team(helper);
        Mob first = dinosaur(helper, "velociraptor", new BlockPos(36, 2, 15));
        Mob second = dinosaur(helper, "dilophosaurus", new BlockPos(36, 2, 26));
        first.setNoAi(true);
        second.setNoAi(true);
        UUID a = assign(helper, first);
        facility().register(second, "Second");
        facility().assign(second.getUUID(), Optional.of(a));
        UUID b = second.getUUID();
        Set<Stage> stagesA = watch(helper, a);
        Set<Stage> stagesB = watch(helper, b);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    first.setHealth(first.getMaxHealth() * 0.4F);
                    second.setHealth(second.getMaxHealth() * 0.3F);
                })
                .thenWaitUntil(() -> {
                    long inBays = facility().medical().cases().stream().filter(c -> c.stage() == Stage.TREATMENT).count();
                    helper.assertTrue(inBays <= 1, "two in one bay");
                    helper.assertTrue(stagesA.contains(Stage.TREATMENT) && stagesB.contains(Stage.TREATMENT) && facility().medical().cases().isEmpty(),
                            "first %s%s, second %s%s, truck %s".formatted(stagesA, where(helper, a), stagesB, where(helper, b), at(helper, truck)));
                })
                .thenExecute(() -> {
                    helper.assertTrue(first.isAlive() && second.isAlive() && facility().isAtHome(a, first.position()) && facility().isAtHome(b, second.position()), "not both at home");
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Nobody moves before a person says so, and only people with access may. */
    @GameTest(template = "hall", batch = "medical_manual", timeoutTicks = 1200, skyAccess = true)
    public static void manualResponseWaitsForApproval(GameTestHelper helper) {
        clinic(helper);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(18, 2, 10));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(32, 2, 20));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ServerPlayer admin = PlayerGameTests.player(helper, AccessLevel.ADMIN);
        facility().tablets().perform(guard, TabletAction.TOGGLE_AUTOMATIC_MEDICINE, id);
        helper.assertTrue(facility().data().automaticMedicine(), "security may not change that");
        facility().tablets().perform(admin, TabletAction.TOGGLE_AUTOMATIC_MEDICINE, id);
        raptor.setHealth(raptor.getMaxHealth() * 0.6F);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(stage(id) == Stage.WAITING, "stage " + stage(id)))
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(stage(id) == Stage.WAITING && facility().security().assignmentOf(brad.unitId()).isEmpty(), "went without approval");
                    facility().tablets().perform(staff, TabletAction.MEDICAL_DISPATCH, id);
                    helper.assertTrue(stage(id) == Stage.WAITING, "staff approved it");
                    facility().tablets().perform(guard, TabletAction.MEDICAL_DISPATCH, id);
                    helper.assertTrue(stage(id) == Stage.EXAMINING, "stage " + stage(id));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().assignmentOf(brad.unitId()).isPresent(), "nobody goes"))
                .thenExecute(() -> facility().tablets().perform(guard, TabletAction.MEDICAL_DISMISS, id))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(stage(id) == Stage.DISMISSED && facility().security().assignmentOf(brad.unitId()).isEmpty(), "not called off: " + stage(id));
                    facility().medical().setAutomatic(true, "Test");
                    List.of(staff, guard, admin).forEach(player -> PlayerGameTests.leave(helper, player));
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** By truck into quarantine, behind doors that only let security in, and home when it is over. */
    @GameTest(template = "hall", batch = "medical_quarantine", timeoutTicks = 16000, skyAccess = true)
    public static void quarantineHoldsUntilSomebodyLetsItOut(GameTestHelper helper) {
        TransporterEntity truck = team(helper);
        paddock(helper);
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(10, 2, 24));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor, new BlockPos(4, 0, 20), new BlockPos(18, 17, 39));
        UUID ward = area(helper, UUID.randomUUID(), PADDOCK_FROM, PADDOCK_TO);
        helper.setBlock(new BlockPos(22, 3, 14), ModBlocks.QUARANTINE_PANEL.get().defaultBlockState().setValue(QuarantinePanelBlock.FACING, Direction.WEST));
        helper.assertTrue(!facility().medical().quarantine(id, "Test"), "there is no quarantine area yet");
        facility().areas().dedicate(ward, AreaPurpose.QUARANTINE);
        DoorRecord gate = facility().doors().at(helper.getLevel(), helper.absolutePos(new BlockPos(23, 2, 20))).orElseThrow();
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(facility().doors().isRestricted(gate), "anybody can get in");
                    facility().tablets().perform(staff, TabletAction.MEDICAL_QUARANTINE, id);
                    helper.assertTrue(facility().medical().caseOf(id).isEmpty(), "staff put it into quarantine");
                    facility().tablets().perform(guard, TabletAction.MEDICAL_QUARANTINE, id);
                    helper.assertTrue(stage(id) == Stage.QUARANTINED, "stage " + stage(id));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().isAtHome(id, raptor.position()) && facility().security().incident(id).isEmpty(),
                        "not in quarantine: " + where(helper, id) + ", truck " + at(helper, truck)))
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(panel(helper) == QuarantinePanelBlock.Screen.OCCUPIED, "the panel shows " + panel(helper)))
                .thenWaitUntil(() -> helper.assertTrue(stage(id) == Stage.READY, "stage " + stage(id)))
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(panel(helper) == QuarantinePanelBlock.Screen.READY, "the panel shows " + panel(helper));
                    facility().tablets().perform(guard, TabletAction.MEDICAL_RETURN, id);
                    helper.assertTrue(facility().medical().caseOf(id).isEmpty(), "stage " + stage(id));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().isAtHome(id, raptor.position()) && facility().security().incident(id).isEmpty(), "not back home: " + at(helper, raptor)))
                .thenExecute(() -> {
                    List.of(staff, guard).forEach(player -> PlayerGameTests.leave(helper, player));
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** A dinosaur that follows orders of its chip is left alone until somebody asks for help. An escape comes first, too. */
    @GameTest(template = "hall", batch = "medical_chip", timeoutTicks = 1500, skyAccess = true)
    public static void chipAndEscapeComeBeforeMedicine(GameTestHelper helper) {
        clinic(helper);
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(18, 2, 10));
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(32, 2, 20));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor);
        facility().mindControl().implant(raptor, true);
        facility().mindControl().stay(id);
        raptor.setHealth(raptor.getMaxHealth() * 0.6F);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(hold(id).equals("controlled"), "holds for " + hold(id)))
                .thenExecute(() -> {
                    helper.assertTrue(facility().security().assignmentOf(brad.unitId()).isEmpty(), "disturbs a dinosaur under orders");
                    helper.assertTrue(facility().medical().dispatch(id, "Test") && !facility().mindControl().isCommanded(id), "help was refused");
                    raptor.moveTo(helper.absoluteVec(new BlockPos(12, 2, 34).getCenter()));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).filter(i -> i.care().isEmpty() && !i.quiet()).isPresent(), "no alarm"))
                .thenWaitUntil(() -> helper.assertTrue(hold(id).equals("busy"), "holds for " + hold(id)))
                .thenExecute(() -> raptor.moveTo(helper.absoluteVec(new BlockPos(32, 2, 20).getCenter())))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(id).filter(i -> i.care().isPresent()).isPresent(), "no help after the escape" + where(helper, id)))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Everything about medical care survives being written and read. */
    @GameTest(template = "hall", batch = "medical_saving", skyAccess = true)
    public static void medicalRecordsAreSaved(GameTestHelper helper) {
        clinic(helper);
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(32, 2, 20));
        raptor.setNoAi(true);
        UUID id = assign(helper, raptor);
        facility().medical().setAutomatic(false, "Test");
        facility().medical().dispatch(id, "Test");
        var written = MedicalRecord.CODEC.encodeStart(JsonOps.INSTANCE, new MedicalRecord(
                facility().data().automaticMedicine(), List.copyOf(facility().data().cases()), List.copyOf(facility().data().bays()),
                List.copyOf(facility().data().medicalHistory()))).getOrThrow();
        var read = MedicalRecord.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow();
        helper.assertTrue(!read.automatic() && read.cases().equals(List.copyOf(facility().data().cases())) && read.bays().equals(List.copyOf(facility().data().bays()))
                && read.history().equals(List.copyOf(facility().data().medicalHistory())) && !read.history().isEmpty(), "read " + read);
        facility().medical().setAutomatic(true, "Test");
        helper.succeed();
    }

    // --- Setting up ---

    private static BayRecord clinic(GameTestHelper helper) {
        paddock(helper);
        return clinic(helper, 1);
    }

    /** A bay of 7 by 11 blocks at the far end of the hall, with two arms, a cabinet and a monitor on a wall. */
    private static BayRecord clinic(GameTestHelper helper, int floor) {
        fill(helper, new BlockPos(3, floor, 27), new BlockPos(9, floor, 37), ModBlocks.MEDICAL_FLOOR.get());
        fill(helper, new BlockPos(2, floor + 1, 39), new BlockPos(10, floor + 5, 39), ModBlocks.BUILDING_BLOCKS.getFirst().get());
        helper.setBlock(new BlockPos(6, floor + 3, 38), ModBlocks.MEDICAL_MONITOR.get().defaultBlockState().setValue(MonitorBlock.FACING, Direction.NORTH));
        helper.setBlock(new BlockPos(2, floor + 1, 31), ModBlocks.TREATMENT_ARM.get());
        helper.setBlock(new BlockPos(10, floor + 1, 31), ModBlocks.TREATMENT_ARM.get());
        helper.setBlock(new BlockPos(10, floor + 1, 34), ModBlocks.MEDICAL_CABINET.get());
        cabinet(helper, new BlockPos(10, floor + 1, 34)).setItem(0, new ItemStack(ModItems.DINOSAUR_MEDICINE.get(), 64));
        connect(helper, new BlockPos(3, floor, 27), new BlockPos(9, floor, 37), "connected_bay");
        BayRecord bay = facility().bays().at(helper.getLevel(), helper.absolutePos(new BlockPos(5, floor, 30))).orElseThrow();
        helper.assertTrue(bay.entry() == Direction.NORTH, "the entry is at the wall");
        return bay;
    }

    /** Everybody who is needed. Returns the truck. */
    private static TransporterEntity team(GameTestHelper helper) {
        helper.spawn(ModEntities.BRAD.get(), new BlockPos(18, 2, 8));
        helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(18, 2, 4));
        helper.spawn(ModEntities.DRONE.get(), new BlockPos(4, 2, 4));
        helper.spawn(ModEntities.DRONE.get(), new BlockPos(8, 2, 4));
        return helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(12, 2, 14));
    }

    private static void paddock(GameTestHelper helper) {
        fill(helper, new BlockPos(23, 2, 11), new BlockPos(23, 5, 29), Blocks.STONE);
        fill(helper, new BlockPos(23, 2, 11), new BlockPos(39, 5, 11), Blocks.STONE);
        fill(helper, new BlockPos(23, 2, 29), new BlockPos(39, 5, 29), Blocks.STONE);
        fill(helper, new BlockPos(23, 2, 17), new BlockPos(23, 5, 23), ModBlocks.CONTAINMENT_GATE.get());
        connect(helper, new BlockPos(23, 2, 17), new BlockPos(23, 5, 23), "connected_door");
    }

    private static void connect(GameTestHelper helper, BlockPos from, BlockPos to, String expected) {
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
        helper.assertTrue(result.equals(expected), "expected " + expected + " but got " + result);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        helper.setDayTime(4000);
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static UUID assign(GameTestHelper helper, Mob dinosaur) {
        return assign(helper, dinosaur, PADDOCK_FROM, PADDOCK_TO);
    }

    /** The area gets the id of its dinosaur. */
    private static UUID assign(GameTestHelper helper, Mob dinosaur, BlockPos from, BlockPos to) {
        UUID id = dinosaur.getUUID();
        facility().register(dinosaur, "Test " + dinosaur.getType().toShortString());
        area(helper, id, from, to);
        facility().assign(id, Optional.of(id));
        return id;
    }

    private static UUID area(GameTestHelper helper, UUID id, BlockPos from, BlockPos to) {
        BlockPos a = helper.absolutePos(from);
        BlockPos b = helper.absolutePos(to);
        facility().addArea(ContainmentArea.between(id, "Hall " + id, helper.getLevel().dimension().location().toString(),
                a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        return id;
    }

    // --- Looking ---

    private static Set<Stage> watch(GameTestHelper helper, UUID id) {
        Set<Stage> seen = EnumSet.noneOf(Stage.class);
        helper.onEachTick(() -> facility().medical().caseOf(id).ifPresent(c -> seen.add(c.stage())));
        return seen;
    }

    private static List<String> events(UUID id, long since) {
        return facility().data().medicalHistory().stream().filter(entry -> entry.dinosaurId().equals(id) && entry.gameTime() >= since).map(HistoryEntry::event).toList();
    }

    private static Stage stage(UUID id) {
        return facility().medical().caseOf(id).map(MedicalCase::stage).orElse(null);
    }

    private static String hold(UUID id) {
        return facility().medical().caseOf(id).map(MedicalCase::hold).orElse("-");
    }

    private static String where(GameTestHelper helper, UUID id) {
        return " (stage %s, holds for '%s', crew %s, dinosaur %s)".formatted(stage(id), hold(id),
                facility().security().incident(id).map(i -> i.care() + " " + i.crew().size() + " sedate " + i.sedate()).orElse("none"),
                facility().liveDinosaurs().find(id).map(entity -> at(helper, entity) + " asleep " + FacilityEvents.GATEWAY.read(entity).asleep()).orElse("gone"));
    }

    private static List<SecurityRobot> units(GameTestHelper helper) {
        List<SecurityRobot> units = new ArrayList<>();
        helper.getLevel().getAllEntities().forEach(entity -> {
            if (entity instanceof SecurityRobot robot) {
                units.add(robot);
            }
        });
        return units;
    }

    private static QuarantinePanelBlock.Screen panel(GameTestHelper helper) {
        return helper.getBlockState(new BlockPos(22, 3, 14)).getValue(QuarantinePanelBlock.SCREEN);
    }

    private static Container cabinet(GameTestHelper helper, BlockPos at) {
        return helper.getBlockEntity(at);
    }

    private static int count(ServerPlayer player) {
        return player.getInventory().countItem(ModItems.DINOSAUR_MEDICINE.get());
    }

    private static boolean near(GameTestHelper helper, Entity entity, BlockPos at, double distance) {
        return entity.position().distanceTo(helper.absoluteVec(at.getBottomCenter())) < distance;
    }

    private static String at(GameTestHelper helper, Entity entity) {
        return helper.relativePos(entity.blockPosition()).toShortString();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private MedicalGameTests() {}
}
