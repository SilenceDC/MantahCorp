package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeBuilder;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.facility.Domes;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Domes built block by block on an open site, with everything that can be in their way. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DomeGameTests {
    private static final BlockPos MIDDLE = new BlockPos(20, 2, 20);

    @GameTest(template = "site", batch = "dome_build", timeoutTicks = 1200, skyAccess = true)
    public static void domeIsClosedAndCanBeTakenDown(GameTestHelper helper) {
        DomeShape shape = new DomeShape(10, 8);
        UUID id = build(helper, "Test", MIDDLE, shape, DomeEntrances.PEOPLE, false);
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    helper.assertTrue(bars(helper) == 0, bars(helper) + " bars nobody asked for");
                    helper.assertTrue(facility().domes().setSupports(id, true), "no bars");
                })
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    helper.assertTrue(bars(helper) > 80, "only " + bars(helper) + " bars");
                    helper.assertTrue(leak(helper, dome(id)) == null, "open after the bars came");
                    DomeShape.Entrance tunnel = dome(id).tunnels().getFirst();
                    for (int along = 0; along < tunnel.to(); along++) {
                        if (along == tunnel.from()) {
                            continue; // The door.
                        }
                        helper.assertTrue(helper.getBlockState(MIDDLE.offset(tunnel.at(along, 0, 0))).isAir(), "the tunnel is blocked");
                    }
                    facility().domes().setSupports(id, false);
                })
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    helper.assertTrue(bars(helper) == 0, bars(helper) + " bars left");
                    DomeRecord dome = dome(id);
                    helper.assertTrue(dome.doors().size() == 2, dome.doors().size() + " doors");
                    helper.assertTrue(facility().doors().door(dome.doors().getFirst()).orElseThrow().airlock().equals(Optional.of(dome.doors().getLast())), "no airlock");
                    ContainmentArea area = facility().data().area(dome.area().orElseThrow());
                    helper.assertTrue(area.name().equals("Test") && area.maxX() - area.minX() == 20, "wrong area " + area);
                    helper.assertTrue(leak(helper, dome) == null, "open at " + leak(helper, dome));
                    var zombie = helper.spawn(EntityType.ZOMBIE, MIDDLE);
                    helper.assertTrue(!EventHooks.checkSpawnPosition(zombie, helper.getLevel(), MobSpawnType.NATURAL), "monsters may come into the dome");
                    zombie.discard();
                    helper.assertTrue(facility().domes().remove(id), "not removed");
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().domes().dome(id).isEmpty(), "still there"))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(new BlockPos(0, 2, 0), new BlockPos(69, 25, 41)).forEach(pos ->
                            helper.assertTrue(helper.getBlockState(pos).isAir(), helper.getBlockState(pos) + " left at " + pos));
                    helper.assertTrue(facility().doors().all().isEmpty() && facility().data().areas().isEmpty(), "doors or areas left");
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** Everything from phases 6 to 8 together: a truck brings a sleeping dinosaur into a dome through its airlock. */
    @GameTest(template = "site", batch = "dome_truck", timeoutTicks = 6000, skyAccess = true)
    public static void transporterBringsADinosaurIntoADome(GameTestHelper helper) {
        UUID id = build(helper, "Home", MIDDLE, new DomeShape(17, 16), DomeEntrances.LARGE, false);
        TransporterEntity truck = helper.spawn(ModEntities.TRANSPORTER.get(), new BlockPos(60, 2, 32));
        BradEntity driver = helper.spawn(ModEntities.BRAD.get(), new BlockPos(60, 2, 28));
        driver.drive(truck);
        helper.setDayTime(4000);
        Mob raptor = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")), new BlockPos(60, 2, 8));
        raptor.setNoAi(true);
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    raptor.setNoAi(false);
                    facility().register(raptor, "").orElseThrow();
                    FacilityEvents.GATEWAY.tranquilize(raptor, 1200);
                    facility().assign(raptor.getUUID(), dome(id).area());
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isPresent(), "not noticed"))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isEmpty(), "not home: raptor %s, truck %s %s".formatted(
                        helper.relativeVec(raptor.position()), helper.relativeVec(truck.position()), truck.activity())))
                .thenExecute(() -> {
                    helper.assertTrue(dome(id).contains(raptor.position(), 1), "not in the dome: " + helper.relativeVec(raptor.position()));
                    helper.assertTrue(dome(id).doors().stream().filter(facility().doors()::isPassable).count() < 2, "both doors of the airlock are open");
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    /** From inside, the door is a piece of sky until a hand is put on it. From the tunnel it is a door. */
    @GameTest(template = "site", batch = "dome_door", timeoutTicks = 1200, skyAccess = true)
    public static void hiddenDoorOpensWhenTouched(GameTestHelper helper) {
        DomeShape shape = new DomeShape(10, 8);
        UUID id = build(helper, "Touch", MIDDLE, shape, DomeEntrances.PEOPLE, false);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        staff.setInvulnerable(true);
        BlockPos door = MIDDLE.offset(10, 1, 0);
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> staff.moveTo(helper.absoluteVec(new Vec3(28.5, 2, 20.5))))
                .thenIdle(50)
                .thenExecute(() -> {
                    UUID inner = facility().doors().at(helper.getLevel(), helper.absolutePos(door)).orElseThrow().id();
                    helper.assertTrue(!facility().doors().isOpen(inner), "opened by itself");
                    BlockPos at = helper.absolutePos(door);
                    helper.getBlockState(door).useWithoutItem(helper.getLevel(), staff, new BlockHitResult(at.getCenter(), Direction.WEST, at, false));
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(door).getCollisionShape(helper.getLevel(), helper.absolutePos(door)).isEmpty(), "does not open"))
                .thenExecute(() -> staff.moveTo(helper.absoluteVec(new Vec3(26.5, 2, 20.5))))
                .thenWaitUntil(() -> helper.assertTrue(!facility().doors().isOpen(dome(id).doors().getFirst()), "stays open"))
                .thenExecute(() -> staff.moveTo(helper.absoluteVec(new Vec3(32.5, 2, 20.5))))
                .thenIdle(50)
                .thenExecute(() -> {
                    helper.assertTrue(!facility().doors().isOpen(dome(id).doors().getFirst()), "opened by itself from the tunnel");
                    facility().devices().press(staff, helper.absolutePos(MIDDLE.offset(12, 1, 1)));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().doors().isOpen(dome(id).doors().getFirst()), "the panel does nothing"))
                .thenExecute(() -> PlayerGameTests.leave(helper, staff))
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    @GameTest(template = "site", batch = "dome_nature", timeoutTicks = 1200, skyAccess = true)
    public static void treesMakeWayAndBuildingsStay(GameTestHelper helper) {
        // The wall of the dome passes ten blocks west of the middle.
        for (int y = 2; y <= 6; y++) {
            helper.setBlock(new BlockPos(9, y, 20), Blocks.OAK_LOG);
        }
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(7, 5, 18), new BlockPos(11, 7, 22))) {
            int distance = Math.abs(pos.getX() - 9) + Math.abs(pos.getZ() - 20) + Math.max(0, pos.getY() - 6);
            if (distance > 0) {
                helper.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, Math.min(distance, 6)));
            }
        }
        BlockPos built = new BlockPos(20, 2, 10);
        fill(helper, built, built.above(3), Blocks.BRICKS);
        helper.setBlock(built.above(4), Blocks.CHEST);
        UUID id = build(helper, "Forest", MIDDLE, new DomeShape(10, 8), DomeEntrances.PEOPLE, false);
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    BlockPos.betweenClosed(new BlockPos(5, 2, 16), new BlockPos(13, 9, 24)).forEach(pos ->
                            helper.assertTrue(!helper.getBlockState(pos).is(Blocks.OAK_LOG) && !helper.getBlockState(pos).is(Blocks.OAK_LEAVES), "part of the tree is left at " + pos));
                    for (int y = 0; y <= 3; y++) {
                        helper.assertBlockPresent(Blocks.BRICKS, built.above(y));
                    }
                    helper.assertBlockPresent(Blocks.CHEST, built.above(4));
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    @GameTest(template = "site", batch = "dome_dig", timeoutTicks = 2400, skyAccess = true)
    public static void domeDigsItsOwnRoom(GameTestHelper helper) {
        fill(helper, new BlockPos(4, 2, 4), new BlockPos(36, 15, 36), Blocks.STONE);
        fill(helper, new BlockPos(14, 7, 8), new BlockPos(26, 8, 14), Blocks.WATER);
        fill(helper, new BlockPos(18, 13, 18), new BlockPos(22, 14, 22), Blocks.SAND);
        DomeShape shape = new DomeShape(9, 8);
        UUID id = build(helper, "Deep", MIDDLE, shape, DomeEntrances.PEOPLE, true);
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenIdle(60) // Time for anything to flow or fall.
                .thenExecute(() -> {
                    DomeRecord dome = dome(id);
                    for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(7, 2, 7), new BlockPos(33, 14, 33))) {
                        BlockPos in = pos.subtract(MIDDLE);
                        BlockState state = helper.getBlockState(pos);
                        if (shape.isShell(in.getX(), in.getY(), in.getZ()) || inTunnel(dome, in)) {
                            continue;
                        }
                        if (shape.contains(in.getX(), in.getY(), in.getZ(), DomeShape.GAP)) {
                            helper.assertTrue(state.isAir(), state + " in the room at " + pos);
                        }
                    }
                    helper.assertTrue(leak(helper, dome) == null, "open at " + leak(helper, dome));
                    helper.assertBlockPresent(Blocks.STONE, new BlockPos(20, 14, 6));
                })
                .thenExecute(() -> BatchCleanup.reset(helper.getLevel()))
                .thenSucceed();
    }

    @GameTest(template = "site", batch = "dome_climate", timeoutTicks = 200, skyAccess = true)
    public static void everyDomeHasItsOwnClimate(GameTestHelper helper) {
        Domes domes = facility().domes();
        UUID hot = build(helper, "Hot", new BlockPos(12, 2, 12), new DomeShape(8, 8), DomeEntrances.PEOPLE, false);
        UUID cold = build(helper, "Cold", new BlockPos(50, 2, 12), new DomeShape(8, 8), DomeEntrances.PEOPLE, false);
        helper.assertTrue(plan(helper, "Third", new BlockPos(20, 2, 12), new DomeShape(8, 8), DomeEntrances.PEOPLE) == Domes.Plan.OVERLAPS, "built into another dome");
        helper.assertTrue(plan(helper, "hot", new BlockPos(30, 2, 34), new DomeShape(8, 8), DomeEntrances.PEOPLE) == Domes.Plan.NAME_TAKEN, "same name twice");
        helper.assertTrue(plan(helper, "Small", new BlockPos(30, 2, 34), new DomeShape(10, 8), DomeEntrances.LARGE) == Domes.Plan.TOO_SMALL, "a gate larger than the dome");

        domes.setClimate(hot, dome(hot).climate().with(ClimatePreset.DESERT).with(DomeWeather.SANDSTORM), "Tester");
        domes.setClimate(cold, dome(cold).climate().with(ClimatePreset.ARCTIC).with(DomeWeather.RAIN).withClock(false, 18000), "Tester");
        domes.setSky(hot, false);
        helper.assertTrue(dome(hot).climate().sky() == DomeWeather.SANDSTORM && dome(cold).climate().sky() == DomeWeather.SNOW, "climates mixed up");
        helper.assertTrue(!helper.getLevel().isRaining(), "changed the real weather");

        var registries = helper.getLevel().registryAccess();
        FacilityData loaded = FacilityData.load(facility().data().save(new CompoundTag(), registries), registries);
        helper.assertTrue(List.copyOf(loaded.domes()).equals(List.copyOf(facility().data().domes())), "domes changed when saved");
        BatchCleanup.reset(helper.getLevel());
        helper.succeed();
    }

    /** Building must not be noticed by anybody who is just playing. */
    @GameTest(template = "site", batch = "dome_speed", timeoutTicks = 200, skyAccess = true)
    public static void buildingDoesNotSlowTheServer(GameTestHelper helper) {
        DomeRecord plan = new DomeRecord(UUID.randomUUID(), "Speed", helper.getLevel().dimension().location().toString(), helper.absolutePos(MIDDLE), new DomeShape(17, 20),
                Direction.EAST, DomeEntrances.LARGE, true, true, DomeRecord.Stage.BUILDING, 0, true, Climate.of(ClimatePreset.TROPICAL), Optional.empty(), List.of(), true);
        DomeBuilder builder = new DomeBuilder(helper.getLevel(), plan);
        double total = 0;
        double worst = 0;
        int ticks = 0;
        while (!builder.isDone() && ticks < 5000) {
            long start = System.nanoTime();
            helper.assertTrue(builder.tick(), "waits for chunks");
            double took = (System.nanoTime() - start) / 1e6;
            total += took;
            worst = Math.max(worst, took);
            ticks++;
        }
        MantahCorp.LOGGER.info("Server load, building a dome of radius 17 takes {} ticks, ms per tick on average {} and at most {}",
                ticks, "%.2f".formatted(total / ticks), "%.2f".formatted(worst));
        helper.assertTrue(builder.isDone(), "never finished");
        helper.assertTrue(total / ticks < 5, "%.1f ms per tick".formatted(total / ticks));
        helper.succeed();
    }

    // --- Helpers ---

    private static Domes.Plan plan(GameTestHelper helper, String name, BlockPos middle, DomeShape shape, DomeEntrances entrances) {
        return facility().domes().check(helper.getLevel(), helper.absolutePos(middle), name, shape, entrances, false);
    }

    private static UUID build(GameTestHelper helper, String name, BlockPos middle, DomeShape shape, DomeEntrances entrances, boolean dig) {
        Domes.Plan plan = facility().domes().build(helper.getLevel(), helper.absolutePos(middle), name, shape, Direction.EAST, entrances, dig, false);
        helper.assertTrue(plan == Domes.Plan.STARTED, name + ": " + plan);
        return facility().domes().byName(name).orElseThrow().id();
    }

    private static void ready(GameTestHelper helper, UUID id) {
        helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "at step " + dome(id).step());
    }

    private static long bars(GameTestHelper helper) {
        return BlockPos.betweenClosedStream(new BlockPos(0, 2, 0), new BlockPos(69, 25, 41)).filter(pos -> helper.getBlockState(pos).is(ModBlocks.DOME_FRAME.get())).count();
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static boolean inTunnel(DomeRecord dome, BlockPos in) {
        for (DomeShape.Entrance e : dome.tunnels()) {
            int along = in.getX() * e.direction().getStepX() + in.getZ() * e.direction().getStepZ();
            int across = Math.abs(in.getX() * e.direction().getStepZ()) + Math.abs(in.getZ() * e.direction().getStepX());
            if (along >= e.mouth() && across <= e.half() + 1 && in.getY() <= e.height()) {
                return true;
            }
        }
        return false;
    }

    /** Walks through every free block from the middle. Returns where it gets out, or null if it does not. */
    private static BlockPos leak(GameTestHelper helper, DomeRecord dome) {
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>(List.of(BlockPos.ZERO));
        seen.add(BlockPos.ZERO);
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            if (!dome.shape().contains(at.getX(), at.getY(), at.getZ()) && !inTunnel(dome, at)) {
                return at;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = at.relative(direction);
                BlockPos real = dome.center().offset(next);
                if (next.getY() >= 0 && helper.getLevel().getBlockState(real).getCollisionShape(helper.getLevel(), real).isEmpty() && seen.add(next)) {
                    open.add(next);
                }
            }
        }
        return null;
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos, block));
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private DomeGameTests() {}
}
