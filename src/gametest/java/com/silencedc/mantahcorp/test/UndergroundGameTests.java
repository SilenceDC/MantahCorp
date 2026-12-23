package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * A dome whose airlock can only be reached through a corridor under it and an elevator, which comes up in a closed
 * lobby right in front of the gate. There is no way around it on the surface, and the floor markers touch the shaft.
 */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UndergroundGameTests {
    /** The floor of the dome, above the corridor. */
    private static final int UP = 9;
    private static final BlockPos MIDDLE = new BlockPos(24, UP, 40);

    /** The elevator is upstairs, so the truck has to call it. */
    @GameTest(template = "field", batch = "under_truck", timeoutTicks = 6000, skyAccess = true)
    public static void truckCarriesADinosaurThroughTheCorridorIntoTheDome(GameTestHelper helper) {
        carried(helper, new BlockPos(16, 2, 40), new BlockPos(8, 2, 40));
    }

    /** Somebody helped it all the way to the airlock. */
    @GameTest(template = "field", batch = "under_lobby", timeoutTicks = 6000, skyAccess = true)
    public static void truckGoesStraightInFromTheLobby(GameTestHelper helper) {
        carried(helper, new BlockPos(56, UP, 38), new BlockPos(58, UP, 41));
    }

    private static void carried(GameTestHelper helper, BlockPos dinosaurAt, BlockPos truckAt) {
        UUID id = build(helper);
        Mob raptor = dinosaur(helper, "velociraptor", new BlockPos(16, 2, 40));
        raptor.setNoAi(true);
        TransporterEntity[] truck = new TransporterEntity[1];
        StringBuilder way = new StringBuilder();
        helper.onEachTick(() -> {
            if (truck[0] != null && truck[0].tickCount % 100 == 0) {
                way.append(' ').append(at(helper, truck[0]));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> ready(helper, id))
                .thenExecute(() -> {
                    lobby(helper);
                    truck[0] = helper.spawn(ModEntities.TRANSPORTER.get(), truckAt);
                    Vec3 to = helper.absoluteVec(Vec3.atBottomCenterOf(dinosaurAt));
                    raptor.moveTo(to.x, to.y, to.z);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    raptor.setNoAi(false);
                    FacilityEvents.GATEWAY.tranquilize(raptor, 2400);
                    facility().register(raptor, "").orElseThrow();
                    facility().transfer(raptor.getUUID(), dome(id).area().orElseThrow());
                })
                .thenWaitUntil(() -> helper.assertTrue(truck[0].cargo().isPresent(), "not loaded:" + way))
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(raptor.getUUID()).isEmpty() && truck[0].cargo().isEmpty(), "not home:" + way))
                .thenExecute(() -> {
                    helper.assertTrue(dome(id).contains(raptor.position(), 1), "not in the dome: " + at(helper, raptor));
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    // --- Setting up ---

    private static UUID build(GameTestHelper helper) {
        BatchCleanup.reset(helper.getLevel());
        helper.setDayTime(4000);
        fill(helper, new BlockPos(0, UP - 1, 0), new BlockPos(79, UP - 1, 79), Blocks.STONE);
        facility().domes().build(helper.getLevel(), helper.absolutePos(MIDDLE), "Above", new DomeShape(16, 16), Direction.EAST, DomeEntrances.LARGE, false, false);
        return facility().domes().byName("Above").orElseThrow().id();
    }

    /** The corridor from x 4 to the shaft, and the lobby above its end. The car waits upstairs. */
    private static void lobby(GameTestHelper helper) {
        for (int z : new int[]{36, 44}) {
            fill(helper, new BlockPos(3, 2, z), new BlockPos(70, UP - 2, z), Blocks.STONE);
            fill(helper, new BlockPos(54, UP, z), new BlockPos(70, UP + 7, z), Blocks.STONE);
        }
        fill(helper, new BlockPos(3, 2, 36), new BlockPos(3, UP - 2, 44), Blocks.STONE);
        fill(helper, new BlockPos(70, 2, 36), new BlockPos(70, UP + 7, 44), Blocks.STONE);
        fill(helper, new BlockPos(54, UP + 7, 36), new BlockPos(70, UP + 7, 44), Blocks.STONE);
        BlockPos a = new BlockPos(61, UP - 1, 38);
        BlockPos b = new BlockPos(69, UP - 1, 42);
        fill(helper, a, b, ModBlocks.ELEVATOR_PLATFORM.get());
        fill(helper, new BlockPos(61, 1, 38), new BlockPos(69, 1, 42), Blocks.AIR); // The bottom of the shaft.
        helper.setBlock(new BlockPos(60, UP - 1, 40), ModBlocks.FLOOR_MARKER.get());
        helper.setBlock(new BlockPos(60, 1, 40), ModBlocks.FLOOR_MARKER.get());
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(a), helper.absolutePos(b));
        helper.assertTrue(result.equals("connected_elevator"), result);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), block));
    }

    private static Mob dinosaur(GameTestHelper helper, String species, BlockPos at) {
        return (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
    }

    private static void ready(GameTestHelper helper, UUID id) {
        helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "still building");
    }

    private static String at(GameTestHelper helper, Entity entity) {
        Vec3 at = helper.relativeVec(entity.position());
        return "(%.0f, %.0f, %.0f)".formatted(at.x, at.y, at.z);
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private UndergroundGameTests() {}
}
