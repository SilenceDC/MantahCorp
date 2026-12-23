package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Domes;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.MindControl;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.tablet.OverviewBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The last phase: every species, several escapes at once, and a whole facility at work. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FinalGameTests {
    /** Registered, put to sleep, chipped, shown on every screen, and forgotten: with every dinosaur there is. */
    @GameTest(template = "field", batch = "final_species", timeoutTicks = 1200, skyAccess = true)
    public static void everySpeciesWorksWithTheFacility(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        Map<String, Mob> all = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (id.getNamespace().equals("jurassicreborn") && type.create(helper.getLevel()) instanceof Mob mob && FacilityEvents.GATEWAY.isDinosaur(mob)) {
                all.put(id.getPath(), mob);
            }
        }
        List<Map.Entry<String, Mob>> order = List.copyOf(all.entrySet());
        for (int i = 0; i < order.size(); i++) {
            Mob mob = order.get(i).getValue();
            Vec3 at = helper.absoluteVec(new Vec3(4 + i % 12 * 6.5, 2, 4 + i / 12 * 7.5));
            mob.moveTo(at.x, at.y, at.z);
            mob.setNoAi(true);
            helper.getLevel().addFreshEntity(mob);
        }
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> all.forEach((name, mob) -> check(problems, name, () -> {
                    if (facility().register(mob, "Test " + name).isEmpty()) {
                        problems.add(name + " cannot be registered");
                    }
                    FacilityEvents.GATEWAY.tranquilize(mob, 400);
                })))
                .thenIdle(20)
                .thenExecute(() -> all.forEach((name, mob) -> check(problems, name, () -> {
                    DinosaurReading reading = FacilityEvents.GATEWAY.read(mob);
                    if (!reading.asleep()) {
                        problems.add(name + " cannot be put to sleep");
                    }
                    MindControl.ImplantResult chip = facility().mindControl().implant(mob, false);
                    if (chip != MindControl.ImplantResult.IMPLANTED) {
                        problems.add(name + " cannot be chipped: " + chip);
                    }
                })))
                .thenIdle(60)
                .thenExecute(() -> {
                    String dimension = helper.getLevel().dimension().location().toString();
                    int shown = OverviewBuilder.build(facility(), dimension).dinosaurs().size();
                    if (shown < Math.min(all.size(), 60)) {
                        problems.add("the command center shows only " + shown);
                    }
                    all.forEach((name, mob) -> check(problems, name, () -> {
                        if (facility().data().dinosaur(mob.getUUID()) == null || mob.isRemoved()) {
                            problems.add(name + " was lost");
                        }
                        facility().mindControl().remove(mob.getUUID());
                        facility().unregister(mob.getUUID());
                        mob.discard();
                    }));
                    MantahCorp.LOGGER.info("Read {} dinosaur species through the whole facility; {} problems {}", all.size(), problems.size(), problems);
                    helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems);
                    helper.assertTrue(all.size() >= 100, "only " + all.size() + " species");
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    private static void check(List<String> problems, String name, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            problems.add(name + ": " + e);
        }
    }

    /**
     * Four dinosaurs get out in the same moment, and there are not enough robots for all of them. Each has to be brought
     * home. Predators go for the others at once, and no robot is as fast as a raptor, so one may be lost to it.
     */
    @GameTest(template = "field", batch = "final_breach", timeoutTicks = 12000, skyAccess = true)
    public static void fourEscapesAtOnce(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(3000);
        List<SecurityRobot> units = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            units.add(helper.spawn(ModEntities.BRAD.get(), new BlockPos(30 + i * 4, 2, 36)));
        }
        for (int i = 0; i < 3; i++) {
            units.add(helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(32 + i * 6, 2, 40)));
        }
        for (int i = 0; i < 12; i++) {
            units.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(20 + i * 3, 2, 44)));
        }
        for (int i = 0; i < 2; i++) {
            TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(34 + i * 10, 2, 50));
            BradEntity driver = helper.spawn(ModEntities.BRAD.get(), new BlockPos(34 + i * 10, 2, 56));
            driver.drive(truck);
            units.add(truck);
        }
        String[] species = {"velociraptor", "triceratops", "parasaurolophus", "stegosaurus"};
        int[][] homes = {{0, 0}, {54, 0}, {0, 54}, {54, 54}};
        int[][] places = {{36, 14}, {40, 26}, {30, 62}, {48, 66}};
        Mob[] loose = new Mob[4];
        Set<UUID> noticed = new HashSet<>();
        Set<UUID> home = new HashSet<>();
        Set<UUID> killed = new HashSet<>();
        for (int i = 0; i < 4; i++) {
            helper.setDayTime(4000);
            loose[i] = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species[i])), new BlockPos(places[i][0], 2, places[i][1]));
            UUID id = loose[i].getUUID();
            BlockPos a = helper.absolutePos(new BlockPos(homes[i][0], 0, homes[i][1]));
            BlockPos b = helper.absolutePos(new BlockPos(homes[i][0] + 25, 25, homes[i][1] + 25));
            facility().register(loose[i], "Breach " + species[i]);
            facility().addArea(ContainmentArea.between(id, "Breach " + id, helper.getLevel().dimension().location().toString(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
            facility().assign(id, Optional.of(id));
        }
        double[] worst = new double[1];
        long start = facility().now();
        helper.onEachTick(() -> {
            worst[0] = Math.max(worst[0], helper.getLevel().getServer().getAverageTickTimeNanos() / 1e6);
            for (Mob dinosaur : loose) {
                UUID id = dinosaur.getUUID();
                boolean open = facility().security().incident(id).isPresent();
                if (!dinosaur.isAlive() && killed.add(id)) {
                    MantahCorp.LOGGER.info("Breach: another dinosaur killed the {} after {} seconds", dinosaur.getType().toShortString(), (facility().now() - start) / 20);
                }
                if (open) {
                    noticed.add(id);
                } else if (noticed.contains(id) && facility().isAtHome(id, dinosaur.position())) {
                    home.add(id);
                }
            }
        });
        helper.startSequence()
                .thenIdle(200)
                .thenWaitUntil(() -> {
                    long done = Arrays.stream(loose).filter(dinosaur -> home.contains(dinosaur.getUUID()) || !dinosaur.isAlive()).count();
                    helper.assertTrue(done == 4, "home are only " + home.size() + ": " + where(helper, loose, home));
                })
                .thenExecute(() -> {
                    MantahCorp.LOGGER.info("Server load, four escapes at once with {} robots took {} seconds, at most {} ms per tick on average",
                            units.size() + 2, (facility().now() - start) / 20, "%.2f".formatted(worst[0]));
                    helper.assertTrue(killed.size() < 2, "lost " + killed.size() + " dinosaurs");
                    helper.assertTrue(units.stream().allMatch(Entity::isAlive), "robots were lost: " + units.stream().filter(unit -> !unit.isAlive()).map(unit -> unit.getName().getString()).toList());
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** A raptor goes for another dinosaur of the facility, with drones near enough to do something about it. */
    @GameTest(template = "hall", batch = "final_hunter", timeoutTicks = 1500, skyAccess = true)
    public static void dronesStopAHunterTheyCanReach(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        for (int i = 0; i < 4; i++) {
            helper.spawn(ModEntities.DRONE.get(), new BlockPos(6 + i * 5, 2, 12));
        }
        Mob prey = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "triceratops")), new BlockPos(14, 2, 26));
        Mob hunter = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")), new BlockPos(14, 2, 18));
        prey.setNoAi(true);
        // It cannot run or fight back here, so it gets time instead. What counts is how soon the hunt is over.
        prey.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        prey.setHealth(1000);
        long began = facility().now();
        facility().register(prey, "Prey");
        facility().register(hunter, "Hunter");
        UUID id = hunter.getUUID();
        BlockPos a = helper.absolutePos(new BlockPos(30, 0, 0));
        BlockPos b = helper.absolutePos(new BlockPos(39, 17, 39));
        facility().addArea(ContainmentArea.between(id, "Hunter " + id, helper.getLevel().dimension().location().toString(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        facility().assign(id, Optional.of(id));
        helper.onEachTick(() -> {
            if (!FacilityEvents.GATEWAY.read(hunter).asleep()) {
                hunter.setTarget(prey);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(FacilityEvents.GATEWAY.read(hunter).asleep(), "it still hunts"))
                .thenExecute(() -> helper.assertTrue(prey.isAlive() && facility().now() - began < 600, "it took " + (facility().now() - began) / 20 + " seconds"))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    private static String where(GameTestHelper helper, Mob[] loose, Set<UUID> home) {
        StringBuilder text = new StringBuilder();
        for (Mob dinosaur : loose) {
            UUID id = dinosaur.getUUID();
            if (!home.contains(id)) {
                Vec3 at = dinosaur.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)));
                text.append(dinosaur.getType().toShortString()).append(dinosaur.isAlive() ? " at " : " DEAD at ").append("%.0f %.0f %.0f".formatted(at.x, at.y, at.z))
                        .append(facility().security().incident(id).map(i -> ", crew " + i.crew().size() + " of " + i.totalRequired() + ", " + i.state()).orElse(", no incident")).append("; ");
            }
        }
        return text.toString();
    }

    /** Three domes, thirty dinosaurs, a wall of twenty drones and twenty-five robots on their rounds, all at the same time. */
    @GameTest(template = "field", batch = "final_load", timeoutTicks = 6000, skyAccess = true)
    public static void wholeFacilityRunsSmoothly(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        double[] idle = new double[1];
        List<UUID> domes = new ArrayList<>();
        helper.startSequence()
                .thenIdle(200)
                .thenExecute(() -> {
                    idle[0] = helper.getLevel().getServer().getAverageTickTimeNanos() / 1e6;
                    int[][] middles = {{14, 14}, {40, 14}, {66, 14}};
                    for (int i = 0; i < 3; i++) {
                        Domes.Plan plan = facility().domes().build(helper.getLevel(), helper.absolutePos(new BlockPos(middles[i][0], 2, middles[i][1])), "Load " + i,
                                new DomeShape(8, 8), Direction.SOUTH, DomeEntrances.PEOPLE, false, false);
                        helper.assertTrue(plan == Domes.Plan.STARTED, "dome " + i + ": " + plan);
                        domes.add(facility().domes().byName("Load " + i).orElseThrow().id());
                    }
                })
                .thenWaitUntil(() -> domes.forEach(id -> helper.assertTrue(facility().domes().dome(id).orElseThrow().stage() == DomeRecord.Stage.READY, "still building")))
                .thenExecute(() -> {
                    String[] species = {"triceratops", "parasaurolophus", "gallimimus"};
                    for (int i = 0; i < 30; i++) {
                        Mob mob = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species[i % 3])),
                                new BlockPos(6 + i % 10 * 7, 2, 62 + i / 10 * 6));
                        facility().register(mob, "Load " + i);
                    }
                    for (int i = 0; i < 25; i++) {
                        SecurityRobot robot = i % 5 == 0 ? helper.spawn(ModEntities.BRAD_X.get(), new BlockPos(6 + i * 2, 2, 34)) : helper.spawn(ModEntities.BRAD.get(), new BlockPos(6 + i * 2, 2, 38));
                        robot.patrol(List.of(robot.blockPosition(), helper.absolutePos(new BlockPos(70 - i * 2, 2, 46)), helper.absolutePos(new BlockPos(6 + i * 2, 2, 48))));
                    }
                    List<DroneEntity> drones = new ArrayList<>();
                    for (int i = 0; i < 20; i++) {
                        drones.add(helper.spawn(ModEntities.DRONE.get(), new BlockPos(4 + i * 3, 2, 54)));
                    }
                    List<Vec3> line = List.of(helper.absoluteVec(new Vec3(2.5, 2, 57.5)), helper.absoluteVec(new Vec3(77.5, 2, 57.5)));
                    helper.assertTrue(facility().fences().raise(helper.getLevel(), line, drones, line.getFirst()).drones() == 20, "not all twenty came");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().fences().links(helper.getLevel()) == 19, "links " + facility().fences().links(helper.getLevel())))
                .thenIdle(300)
                .thenExecute(() -> {
                    double busy = helper.getLevel().getServer().getAverageTickTimeNanos() / 1e6;
                    MantahCorp.LOGGER.info("Server load, ms per tick (50 is the limit) of an empty world {}, and with 3 domes, 30 dinosaurs, 25 patrolling robots and a wall of 20 drones {}",
                            "%.2f".formatted(idle[0]), "%.2f".formatted(busy));
                    helper.assertTrue(busy < 30, "%.1f ms per tick".formatted(busy));
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private FinalGameTests() {}
}
