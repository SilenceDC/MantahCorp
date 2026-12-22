package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.facility.Areas;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.Tracking.Result;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.network.TrackingPayloads;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tracking.Hologram;
import com.silencedc.mantahcorp.tracking.TrackerRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Transmitters, containment areas made by hand, their doors, and the panels in domes. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TrackingGameTests {
    // --- Transmitters ---

    @GameTest(template = "empty", batch = "tracking_implant", timeoutTicks = 200)
    public static void implantNeedsSleepAndAccessAndComesOutAgain(GameTestHelper helper) {
        Mob raptor = still(helper, "velociraptor", new BlockPos(4, 2, 4));
        UUID id = raptor.getUUID();
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer stranger = PlayerGameTests.player(helper, AccessLevel.NONE);
        ItemStack implants = new ItemStack(ModItems.TRACKING_IMPLANT.get(), 2);
        use(staff, raptor, implants);
        helper.assertTrue(!facility().tracking().isTracked(id), "implanted while awake");
        FacilityEvents.GATEWAY.tranquilize(raptor, 400);
        helper.runAfterDelay(5, () -> {
            use(stranger, raptor, implants);
            helper.assertTrue(!facility().tracking().isTracked(id), "implanted by a stranger");
            use(staff, raptor, implants);
            helper.assertTrue(facility().tracking().isTracked(id) && facility().data().dinosaur(id) != null, "not implanted");
            use(staff, raptor, implants);
            helper.assertTrue(implants.getCount() == 1, implants.getCount() + " implants left");

            // A chip sends as well, and taking it out leaves the implant working.
            facility().mindControl().implant(raptor, true);
            facility().mindControl().remove(id);
            helper.assertTrue(facility().tracking().isTracked(id), "the implant went with the chip");
            staff.setShiftKeyDown(true);
            staff.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            use(staff, raptor, ModItems.TRACKING_IMPLANT.toStack());
            helper.assertTrue(!facility().tracking().isTracked(id), "not taken out");
            helper.assertTrue(staff.getInventory().countItem(ModItems.TRACKING_IMPLANT.get()) == 2, "the implant was lost");

            facility().mindControl().implant(raptor, true);
            helper.assertTrue(facility().tracking().isTracked(id), "a chip does not send");
            helper.assertTrue(facility().tracking().remove(raptor, true) == Result.HAS_CHIP, "took out an implant that is not there");
            facility().mindControl().remove(id);
            helper.assertTrue(!facility().tracking().isTracked(id), "sends without a chip");
            PlayerGameTests.leave(helper, staff);
            PlayerGameTests.leave(helper, stranger);
            raptor.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "tracking_trail", timeoutTicks = 400)
    public static void trailRemembersWhereItWasAndIsSaved(GameTestHelper helper) {
        Mob raptor = still(helper, "velociraptor", new BlockPos(2, 2, 2));
        UUID id = raptor.getUUID();
        helper.assertTrue(facility().tracking().implant(raptor, true) == Result.IMPLANTED, "not implanted");
        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    helper.assertTrue(trail(id).size() == 1, "a trail without moving: " + trail(id));
                    move(helper, raptor, new BlockPos(12, 2, 2));
                })
                .thenIdle(30)
                .thenExecute(() -> move(helper, raptor, new BlockPos(12, 2, 12)))
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.assertTrue(trail(id).size() == 3, trail(id).size() + " points");
                    helper.assertTrue(Math.abs(trail(id).getLast().z() - raptor.getZ()) < 0.01, "the last point is not where it is");
                    var registries = helper.getLevel().registryAccess();
                    FacilityData loaded = FacilityData.load(facility().data().save(new CompoundTag(), registries), registries);
                    helper.assertTrue(facility().data().tracker(id).equals(loaded.tracker(id)), "changed when saved");
                    raptor.discard();
                })
                .thenSucceed();
    }

    /** It disappears from the middle of loaded chunks, which no dinosaur does by itself. */
    @GameTest(template = "empty", batch = "tracking_signal", timeoutTicks = 600)
    public static void missingSignalRaisesAnAlarmAndComesBack(GameTestHelper helper) {
        Mob raptor = still(helper, "velociraptor", new BlockPos(6, 2, 6));
        UUID id = raptor.getUUID();
        facility().tracking().implant(raptor, true);
        CompoundTag kept = new CompoundTag();
        helper.startSequence()
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(tracker(id).signal(), "a false alarm");
                    raptor.saveAsPassenger(kept);
                    raptor.discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(!tracker(id).signal(), "nobody noticed"))
                .thenExecute(() -> {
                    helper.assertTrue(logged("signal_lost"), "not in the log");
                    var again = EntityType.loadEntityRecursive(kept, helper.getLevel(), entity -> entity);
                    helper.assertTrue(again != null && helper.getLevel().addFreshEntity(again), "could not come back");
                })
                .thenWaitUntil(() -> helper.assertTrue(tracker(id).signal(), "still silent"))
                .thenExecute(() -> facility().liveDinosaurs().find(id).ifPresent(Entity::discard))
                .thenSucceed();
    }

    // --- Areas ---

    @GameTest(template = "empty", batch = "area_tools", timeoutTicks = 200)
    public static void areaIsMarkedNamedAndManaged(GameTestHelper helper) {
        ServerPlayer admin = PlayerGameTests.player(helper, AccessLevel.ADMIN);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ItemStack tool = ModItems.BOUNDARY_TOOL.toStack();
        useTool(helper, guard, tool, new BlockPos(1, 1, 1));
        helper.assertTrue(!tool.has(ModItems.MARKED.get()), "marked without permission");
        useTool(helper, admin, tool, new BlockPos(1, 1, 1));
        helper.assertTrue(tool.has(ModItems.MARKED.get()), "not marked");
        useTool(helper, admin, tool, new BlockPos(9, 1, 9));
        helper.assertTrue(!tool.has(ModItems.MARKED.get()), "the mark stayed");

        // The door stands in the border, so it belongs to the area without being told.
        BlockPos door = new BlockPos(9, 2, 5);
        buildDoor(helper, door, door.above());
        BlockPos from = helper.absolutePos(new BlockPos(1, 0, 1));
        BlockPos to = helper.absolutePos(new BlockPos(9, 6, 9));
        Areas areas = facility().areas();
        helper.assertTrue(areas.create(helper.getLevel(), from, from.above(), "Flat") == Areas.Plan.TOO_SMALL, "accepted a flat area");
        helper.assertTrue(areas.create(helper.getLevel(), from, to.offset(600, 0, 0), "Endless") == Areas.Plan.TOO_LARGE, "accepted an endless area");
        helper.assertTrue(areas.create(helper.getLevel(), to, from, "  Raptor \u00a7kRun ") == Areas.Plan.CREATED, "not created");
        ContainmentArea area = facility().areaByName("Raptor kRun").orElseThrow();
        helper.assertTrue(areas.create(helper.getLevel(), from, to, "raptor krun") == Areas.Plan.NAME_TAKEN, "two areas with one name");
        helper.assertTrue(area.doors().equals(List.of(door(helper, door).id())), "doors " + area.doors());
        helper.assertTrue(areas.at(helper.getLevel(), helper.absoluteVec(new Vec3(5, 2, 5))).equals(Optional.of(area)), "not found where it is");

        TrackingPayloads.rename(facility(), guard, new TrackingPayloads.Rename(true, area.id(), "Stolen"));
        helper.assertTrue(facility().areaByName("Stolen").isEmpty(), "renamed without permission");
        TrackingPayloads.rename(facility(), admin, new TrackingPayloads.Rename(true, area.id(), "North"));
        helper.assertTrue(facility().areaByName("North").isPresent(), "not renamed");

        Mob raptor = still(helper, "velociraptor", new BlockPos(5, 2, 5));
        facility().register(raptor, "").orElseThrow();
        TrackingPayloads.rename(facility(), guard, new TrackingPayloads.Rename(false, raptor.getUUID(), "Whiskers"));
        TrackingPayloads.transfer(facility(), guard, new TrackingPayloads.Transfer(raptor.getUUID(), Optional.of(area.id())));
        helper.assertTrue(facility().data().dinosaur(raptor.getUUID()).name().equals("Whiskers"), "dinosaur not renamed");
        helper.assertTrue(areas.residents(area.id()).size() == 1, "population " + areas.residents(area.id()).size());

        facility().doors().disconnect(door(helper, door).id());
        helper.assertTrue(facility().data().area(area.id()).doors().isEmpty(), "belongs to a door that is gone");
        facility().tablets().perform(guard, TabletAction.AREA_REMOVE, area.id());
        helper.assertTrue(facility().areaByName("North").isPresent(), "removed without permission");
        facility().tablets().perform(admin, TabletAction.AREA_REMOVE, area.id());
        helper.assertTrue(facility().data().areas().isEmpty() && facility().data().dinosaur(raptor.getUUID()).areaId().isEmpty(), "not removed");
        PlayerGameTests.leave(helper, admin);
        PlayerGameTests.leave(helper, guard);
        raptor.discard();
        helper.succeed();
    }

    /** A lockdown of one area shuts its own doors for staff and leaves all others alone. */
    @GameTest(template = "empty", batch = "area_seal", timeoutTicks = 600)
    public static void sealedAreaShutsItsDoorsOnly(GameTestHelper helper) {
        BlockPos inside = new BlockPos(4, 2, 8);
        BlockPos other = new BlockPos(12, 2, 8);
        buildDoor(helper, inside, inside.offset(1, 1, 0));
        buildDoor(helper, other, other.offset(1, 1, 0));
        BlockPos from = helper.absolutePos(new BlockPos(1, 0, 8));
        BlockPos to = helper.absolutePos(new BlockPos(8, 6, 15));
        facility().areas().create(helper.getLevel(), from, to, "Sealed");
        UUID area = facility().areaByName("Sealed").orElseThrow().id();
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        PlayerGameTests.stand(helper, guard, 15, 1);
        PlayerGameTests.stand(helper, staff, 15, 1);
        facility().tablets().perform(staff, TabletAction.AREA_SEAL, area);
        helper.assertTrue(facility().data().area(area).sealed(), "staff cannot start it");
        facility().tablets().perform(staff, TabletAction.AREA_SEAL, area);
        helper.assertTrue(facility().data().area(area).sealed(), "staff can end it");
        helper.startSequence()
                .thenExecute(() -> PlayerGameTests.stand(helper, staff, 12, 6))
                .thenWaitUntil(() -> helper.assertBlockProperty(other, DoorBlock.PHASE, DoorPhase.OPEN))
                .thenExecute(() -> PlayerGameTests.stand(helper, staff, 4, 6))
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertBlockProperty(inside, DoorBlock.PHASE, DoorPhase.CLOSED);
                    PlayerGameTests.stand(helper, guard, 4, 6);
                })
                .thenWaitUntil(() -> helper.assertBlockProperty(inside, DoorBlock.PHASE, DoorPhase.OPEN))
                .thenExecute(() -> {
                    facility().tablets().perform(guard, TabletAction.AREA_SEAL, area);
                    helper.assertTrue(!facility().data().area(area).sealed(), "security cannot end it");
                    PlayerGameTests.leave(helper, staff);
                    PlayerGameTests.leave(helper, guard);
                })
                .thenSucceed();
    }

    /** The area of a dome ends at the glass, and its panels show who is there. */
    @GameTest(template = "site", batch = "area_dome", timeoutTicks = 1200, skyAccess = true)
    public static void domeKnowsItsShapeAndItsDinosaurs(GameTestHelper helper) {
        BlockPos middle = new BlockPos(20, 2, 20);
        facility().domes().build(helper.getLevel(), helper.absolutePos(middle), "Glass", new DomeShape(12, 10), Direction.EAST, DomeEntrances.PEOPLE, false, false);
        UUID id = facility().domes().byName("Glass").orElseThrow().id();
        Mob raptor = still(helper, "velociraptor", middle);
        Mob visitor = still(helper, "compsognathus", middle.offset(3, 0, 0));
        UUID one = raptor.getUUID();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(dome(id).stage() == DomeRecord.Stage.READY, "still building"))
                .thenExecute(() -> {
                    ContainmentArea area = facility().data().area(dome(id).area().orElseThrow());
                    helper.assertTrue(area.doors().equals(dome(id).doors()) && area.doors().size() == 2, "its doors do not belong to it");
                    FacilityPos corner = place(helper, middle.offset(11, 1, 11));
                    helper.assertTrue(area.contains(corner) && !facility().areas().contains(area, corner), "outside the glass counts as inside");
                    helper.assertTrue(facility().areas().contains(area, place(helper, middle.offset(10, 1, 0))), "inside the glass counts as outside");
                    facility().register(raptor, "Whiskers").orElseThrow();
                    facility().assign(one, Optional.of(area.id()));
                    facility().register(visitor, "Guest").orElseThrow();
                    facility().tracking().implant(raptor, true);
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    List<Hologram> panels = facility().displays().holograms(dome(id));
                    helper.assertTrue(panels.size() == 2 && panels.stream().allMatch(Hologram::present), "panels " + panels);
                    helper.assertTrue(panels.getFirst().name().equals("Whiskers") && panels.getFirst().tracked() && !panels.getLast().tracked(), "wrong panels " + panels);
                    move(helper, raptor, middle.offset(30, 0, 0));
                    move(helper, visitor, middle.offset(32, 0, 0));
                })
                .thenWaitUntil(() -> helper.assertTrue(facility().security().incident(one).isPresent(), "no alarm"))
                .thenExecute(() -> {
                    List<Hologram> panels = facility().displays().holograms(dome(id));
                    helper.assertTrue(panels.size() == 1 && !panels.getFirst().present() && panels.getFirst().escaped(), "panels after the escape " + panels);
                    facility().areas().rename(dome(id).area().orElseThrow(), "Crystal");
                    helper.assertTrue(dome(id).name().equals("Crystal"), "the dome kept its old name");
                    ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
                    facility().tablets().perform(staff, TabletAction.DOME_HOLOGRAMS, id);
                    helper.assertTrue(facility().displays().holograms(dome(id)).isEmpty(), "still on");
                    ServerPlayer admin = PlayerGameTests.player(helper, AccessLevel.ADMIN);
                    facility().tablets().perform(admin, TabletAction.AREA_REMOVE, dome(id).area().orElseThrow());
                    helper.assertTrue(dome(id).area().map(facility().data()::area).isPresent(), "a dome lost its area");
                    PlayerGameTests.leave(helper, staff);
                    PlayerGameTests.leave(helper, admin);
                    raptor.discard();
                    visitor.discard();
                    BatchCleanup.reset(helper.getLevel());
                })
                .thenSucceed();
    }

    /** Every page and profile can be built with one of everything, and with nothing. */
    @GameTest(template = "empty", batch = "map", timeoutTicks = 200)
    public static void everyPageAndProfileCanBeBuilt(GameTestHelper helper) {
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        Mob raptor = still(helper, "velociraptor", new BlockPos(5, 2, 5));
        facility().tracking().implant(raptor, true);
        facility().areas().create(helper.getLevel(), helper.absolutePos(new BlockPos(1, 0, 1)), helper.absolutePos(new BlockPos(9, 6, 9)), "Mapped");
        UUID area = facility().areaByName("Mapped").orElseThrow().id();
        for (TabletSection section : TabletSection.values()) {
            facility().tablets().view(staff, section);
        }
        facility().tablets().view(staff, TabletSection.DINOSAURS, raptor.getUUID());
        facility().tablets().view(staff, TabletSection.PADDOCKS, area);
        facility().tablets().view(staff, TabletSection.PADDOCKS, UUID.randomUUID());
        facility().tablets().close(staff.getUUID());
        PlayerGameTests.leave(helper, staff);
        raptor.discard();
        helper.succeed();
    }

    // --- Helpers ---

    private static Mob still(GameTestHelper helper, String species, BlockPos at) {
        Mob mob = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)), at);
        mob.setNoAi(true);
        return mob;
    }

    private static void move(GameTestHelper helper, Mob mob, BlockPos to) {
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(to));
        mob.moveTo(at.x, at.y, at.z);
    }

    private static FacilityPos place(GameTestHelper helper, BlockPos at) {
        Vec3 pos = helper.absoluteVec(Vec3.atBottomCenterOf(at));
        return new FacilityPos(helper.getLevel().dimension().location().toString(), pos.x, pos.y, pos.z);
    }

    private static void buildDoor(GameTestHelper helper, BlockPos from, BlockPos to) {
        BlockPos.betweenClosed(from, to).forEach(pos -> helper.setBlock(pos.immutable(), ModBlocks.SECURITY_DOOR.get()));
        String result = BuilderToolItem.connect(facility(), helper.getLevel(), helper.absolutePos(from), helper.absolutePos(to));
        helper.assertTrue(result.equals("connected_door"), result);
    }

    private static DoorRecord door(GameTestHelper helper, BlockPos at) {
        return facility().doors().at(helper.getLevel(), helper.absolutePos(at)).orElseThrow();
    }

    private static void useTool(GameTestHelper helper, Player player, ItemStack tool, BlockPos on) {
        BlockPos at = helper.absolutePos(on);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        tool.onItemUseFirst(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
    }

    private static void use(ServerPlayer player, Entity on, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.interactOn(on, InteractionHand.MAIN_HAND);
    }

    private static List<FacilityPos> trail(UUID id) {
        return tracker(id).trail();
    }

    private static TrackerRecord tracker(UUID id) {
        return facility().tracking().tracker(id).orElseThrow();
    }

    private static boolean logged(String key) {
        return facility().data().log().stream().anyMatch(entry -> entry.key().endsWith("." + key));
    }

    private static DomeRecord dome(UUID id) {
        return facility().domes().dome(id).orElseThrow();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private TrackingGameTests() {}
}
