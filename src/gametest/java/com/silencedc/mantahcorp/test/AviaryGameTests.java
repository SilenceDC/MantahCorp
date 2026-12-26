package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Collars.Result;
import com.silencedc.mantahcorp.facility.Domes;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Optional;
import java.util.UUID;

/** Nets for dinosaurs that fly, and shock collars. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AviaryGameTests {
    private static final BlockPos MIDDLE = new BlockPos(20, 2, 20);

    /** Rain and light come in, and the pteranodon does not get out. */
    @GameTest(template = "site", batch = "aviary_net", timeoutTicks = 6000, skyAccess = true)
    public static void netKeepsFliersButNotTheRain(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        Domes.Plan plan = facility().domes().build(helper.getLevel(), helper.absolutePos(MIDDLE), "Aviary", new DomeShape(14, 20), Direction.EAST, DomeEntrances.PEOPLE, true, false, true);
        helper.assertTrue(plan == Domes.Plan.STARTED, "not built: " + plan);
        UUID id = facility().domes().byName("Aviary").orElseThrow().id();
        Mob[] flier = new Mob[1];
        double[] most = new double[2];
        helper.onEachTick(() -> {
            if (flier[0] != null) {
                Vec3 at = helper.relativeVec(flier[0].position());
                most[0] = Math.max(most[0], Math.hypot(at.x - 20.5, at.z - 20.5));
                most[1] = Math.max(most[1], at.y);
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "still building"))
                .thenExecute(() -> {
                    DomeRecord dome = dome(id);
                    helper.assertTrue(dome.net() && !dome.sky() && !dome.dig(), "a dome like any other: " + dome);
                    facility().domes().setSky(id, true);
                    helper.assertFalse(dome(id).sky(), "a net has no panels");
                    BlockPos middle = helper.absolutePos(MIDDLE);
                    int rain = helper.getLevel().getHeight(Heightmap.Types.MOTION_BLOCKING, middle.getX() + 3, middle.getZ() + 2);
                    helper.assertTrue(rain <= middle.getY() + 1, "rain falls down to " + (rain - middle.getY()));
                    long nets = BlockPos.betweenClosedStream(middle.offset(-14, 0, -14), middle.offset(14, 20, 14)).filter(pos -> helper.getLevel().getBlockState(pos).is(ModBlocks.AVIARY_NET.get())).count();
                    long glass = BlockPos.betweenClosedStream(middle.offset(-14, 0, -14), middle.offset(14, 20, 14)).filter(pos -> helper.getLevel().getBlockState(pos).is(ModBlocks.DOME_GLASS.get())).count();
                    helper.assertTrue(nets > 500 && glass == 0, nets + " nets and " + glass + " glass");
                    var registries = helper.getLevel().registryAccess();
                    helper.assertTrue(FacilityData.load(facility().data().save(new CompoundTag(), registries), registries).dome(id).net(), "not saved");
                    flier[0] = spawn(helper, "pteranodon", MIDDLE);
                    facility().register(flier[0], "Wings");
                    facility().assign(flier[0].getUUID(), dome.area());
                })
                .thenIdle(1500)
                .thenExecute(() -> {
                    MantahCorp.LOGGER.info("The pteranodon flew {} far and {} high", most[0], most[1]);
                    helper.assertTrue(flier[0].isAlive() && most[0] < 15 && most[1] < 23, "it got to %.1f and %.1f".formatted(most[0], most[1]));
                    helper.assertTrue(facility().security().incident(flier[0].getUUID()).isEmpty(), "counts as escaped");
                    flier[0].discard();
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** It wants to get away all the time. It gets one shock, turns back, and there is no other before it has healed. */
    @GameTest(template = "field", batch = "collar_raptor", timeoutTicks = 6000, skyAccess = true)
    public static void collarShocksOnceAndBringsItBack(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        Mob raptor = spawn(helper, "velociraptor", new BlockPos(14, 2, 32));
        UUID id = raptor.getUUID();
        BlockPos a = helper.absolutePos(new BlockPos(8, 0, 26));
        BlockPos b = helper.absolutePos(new BlockPos(20, 10, 38));
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), "Small pen", helper.getLevel().dimension().location().toString(), a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        helper.assertTrue(facility().collars().putOn(raptor, false) == Result.AWAKE, "put on while it is awake");
        facility().register(raptor, "Runner");
        facility().addArea(area);
        facility().assign(id, Optional.of(area.id()));
        helper.assertTrue(facility().collars().putOn(raptor, true) == Result.PUT_ON && facility().collars().putOn(raptor, true) == Result.ALREADY_ON, "not put on");
        facility().collars().change(id, 24, true, facility().collars().collar(id).orElseThrow().home());
        Vec3 away = helper.absoluteVec(new Vec3(60.5, 2, 32.5));
        double[] far = new double[1];
        float[] health = new float[1];
        boolean[] escaped = new boolean[1];
        helper.onEachTick(() -> {
            FacilityEvents.GATEWAY.drive(raptor, away); // The collar is stronger than this.
            facility().collars().collar(id).ifPresent(collar -> far[0] = Math.max(far[0], away(collar, raptor)));
            escaped[0] |= facility().security().incident(id).isPresent();
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().collars().collar(id).orElseThrow().hurting(), "no shock at " + helper.relativeVec(raptor.position())))
                .thenExecute(() -> {
                    health[0] = raptor.getHealth();
                    helper.assertTrue(health[0] < raptor.getMaxHealth() && health[0] >= raptor.getMaxHealth() * 0.85, "health " + health[0]);
                    helper.assertTrue(!facility().areas().contains(area, facility().data().dinosaur(id).lastPosition()), "still in its pen");
                })
                .thenWaitUntil(() -> helper.assertTrue(!facility().collars().isReturning(id) && away(facility().collars().collar(id).orElseThrow(), raptor) < 16, "does not come back"))
                .thenExecute(() -> far[0] = 0)
                .thenWaitUntil(() -> helper.assertTrue(facility().collars().isReturning(id), "does not turn back a second time"))
                .thenExecute(() -> {
                    helper.assertTrue(raptor.getHealth() >= health[0], "another shock: " + raptor.getHealth());
                    helper.assertTrue(far[0] < 24, "got to the border while it is hurt: " + far[0]);
                    raptor.setHealth(raptor.getMaxHealth());
                })
                .thenWaitUntil(() -> helper.assertTrue(!facility().collars().collar(id).orElseThrow().hurting(), "never heals"))
                .thenWaitUntil(() -> helper.assertTrue(facility().collars().collar(id).orElseThrow().hurting(), "no shock after it healed"))
                .thenExecute(() -> {
                    helper.assertFalse(escaped[0], "an alarm although it wears a collar");
                    var registries = helper.getLevel().registryAccess();
                    helper.assertTrue(FacilityData.load(facility().data().save(new CompoundTag(), registries), registries).collar(id).equals(facility().data().collar(id)), "not saved");
                    helper.assertTrue(facility().collars().takeOff(raptor, true) == Result.TAKEN_OFF, "not taken off");
                })
                .thenWaitUntil(() -> helper.assertTrue(escaped[0], "no alarm without a collar"))
                .thenExecute(() -> {
                    raptor.discard();
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** A flier too far away turns around in the air. */
    @GameTest(template = "field", batch = "collar_flier", timeoutTicks = 4000, skyAccess = true)
    public static void collarBringsAFlierBack(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        Mob flier = spawn(helper, "pteranodon", new BlockPos(54, 8, 32));
        UUID id = flier.getUUID();
        facility().collars().putOn(flier, true);
        Vec3 home = helper.absoluteVec(new Vec3(14.5, 2, 32.5));
        facility().collars().change(id, 24, true, new FacilityPos(helper.getLevel().dimension().location().toString(), home.x, home.y, home.z));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(facility().collars().collar(id).orElseThrow().hurting() && facility().collars().isReturning(id), "no shock"))
                .thenWaitUntil(() -> helper.assertTrue(!facility().collars().isReturning(id) && away(facility().collars().collar(id).orElseThrow(), flier) < 16, "is at " + helper.relativeVec(flier.position())))
                .thenExecute(() -> {
                    helper.assertTrue(flier.isAlive() && flier.getHealth() >= flier.getMaxHealth() * 0.6, "health " + flier.getHealth());
                    flier.discard();
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    private static double away(CollarRecord collar, Mob dinosaur) {
        return Math.hypot(dinosaur.getX() - collar.home().x(), dinosaur.getZ() - collar.home().z());
    }

    private static Mob spawn(GameTestHelper helper, String species, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private AviaryGameTests() {}
}
