package com.silencedc.mantahcorp.test;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.control.ControlOrder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityData;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.MindControl;
import com.silencedc.mantahcorp.facility.MindControl.ImplantResult;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Mind control of real Jurassic Reborn dinosaurs with their own AI running. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ControlGameTests {
    private static final String BATCH = "control";
    private static final BlockPos NEAR = new BlockPos(3, 2, 3);
    private static final BlockPos FAR = new BlockPos(12, 2, 12);

    @GameTest(template = "empty", batch = BATCH)
    public static void chipGoesIntoASleepingDinosaurAndComesOut(GameTestHelper helper) {
        Mob raptor = spawn(helper, "velociraptor", NEAR);
        raptor.setNoAi(true);
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        ItemStack chips = new ItemStack(ModItems.CONTROL_CHIP.get(), 2);
        use(guard, raptor, chips);
        helper.assertTrue(control().chip(raptor.getUUID()).isEmpty(), "implanted while awake");
        FacilityEvents.GATEWAY.tranquilize(raptor, 400);
        helper.runAfterDelay(5, () -> {
            use(staff, raptor, chips);
            helper.assertTrue(control().chip(raptor.getUUID()).isEmpty(), "implanted without permission");
            use(guard, raptor, chips);
            helper.assertTrue(control().chip(raptor.getUUID()).isPresent(), "not implanted");
            helper.assertTrue(facility().data().dinosaur(raptor.getUUID()) != null, "not registered");
            use(guard, raptor, chips);
            helper.assertTrue(chips.getCount() == 1, chips.getCount() + " chips left");

            guard.setShiftKeyDown(true);
            use(guard, raptor, ModItems.CONTROL_REMOTE.toStack());
            helper.assertTrue(control().chip(raptor.getUUID()).isEmpty(), "not removed");
            helper.assertTrue(guard.getInventory().countItem(ModItems.CONTROL_CHIP.get()) == 1, "the chip was lost");
            PlayerGameTests.leave(helper, guard);
            PlayerGameTests.leave(helper, staff);
            finish(helper, raptor);
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void velociraptorGoesAndStays(GameTestHelper helper) {
        goesAndStays(helper, "velociraptor");
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void compsognathusGoesAndStays(GameTestHelper helper) {
        goesAndStays(helper, "compsognathus");
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void triceratopsGoesAndStays(GameTestHelper helper) {
        goesAndStays(helper, "triceratops");
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void tyrannosaurusGoesAndStays(GameTestHelper helper) {
        goesAndStays(helper, "tyrannosaurus");
    }

    @GameTest(template = "empty", batch = "control_air", timeoutTicks = 1500)
    public static void pteranodonGoesAndStays(GameTestHelper helper) {
        goesAndStays(helper, "pteranodon");
    }

    @GameTest(template = "empty", batch = "control_water", timeoutTicks = 900)
    public static void megapiranhaGoesAndStays(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 0, 15, 5, 15)) {
            boolean wall = pos.getX() == 0 || pos.getZ() == 0 || pos.getX() == 15 || pos.getZ() == 15;
            helper.setBlock(pos, wall ? Blocks.GLASS : Blocks.WATER);
        }
        goesAndStays(helper, "megapiranha");
    }

    private static void goesAndStays(GameTestHelper helper, String species) {
        Mob dinosaur = chipped(helper, species, NEAR);
        UUID id = dinosaur.getUUID();
        Vec3[] stopped = new Vec3[1];
        double[] drift = new double[1];
        // A failed check in a sequence is tried again, so the worst value is what must be remembered.
        helper.onEachTick(() -> {
            if (stopped[0] != null) {
                drift[0] = Math.max(drift[0], dinosaur.position().subtract(stopped[0]).horizontalDistance());
            }
        });
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> helper.assertTrue(control().move(id, place(helper, FAR)), "refused"))
                .thenWaitUntil(() -> {
                    helper.assertTrue(order(id) == ControlOrder.STAY, "%s is %.1f blocks away".formatted(species, distance(helper, dinosaur, FAR)));
                    double within = 3 + dinosaur.getBbWidth();
                    helper.assertTrue(distance(helper, dinosaur, FAR) < within, "gave up %.1f blocks away".formatted(distance(helper, dinosaur, FAR)));
                })
                .thenIdle(40)
                .thenExecute(() -> stopped[0] = dinosaur.position())
                .thenIdle(80)
                .thenExecute(() -> helper.assertTrue(drift[0] < 1.5, "%s drifted %.1f blocks".formatted(species, drift[0])))
                .thenExecute(() -> finish(helper, dinosaur));
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void followsAPersonAndIsReleased(GameTestHelper helper) {
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        UUID id = raptor.getUUID();
        ServerPlayer leader = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        leader.setInvulnerable(true);
        PlayerGameTests.stand(helper, leader, 13, 13);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> facility().tablets().perform(leader, TabletAction.CONTROL_FOLLOW, id))
                .thenWaitUntil(() -> helper.assertTrue(raptor.distanceTo(leader) < 5, "%.1f blocks behind".formatted(raptor.distanceTo(leader))))
                .thenExecute(() -> PlayerGameTests.stand(helper, leader, 2, 13))
                .thenWaitUntil(() -> helper.assertTrue(raptor.distanceTo(leader) < 5, "did not keep up"))
                .thenExecute(() -> {
                    helper.assertTrue(controlled(raptor), "nothing controls it");
                    facility().tablets().perform(leader, TabletAction.CONTROL_RELEASE, id);
                    PlayerGameTests.leave(helper, leader);
                })
                .thenIdle(110)
                .thenExecute(() -> {
                    helper.assertTrue(!controlled(raptor), "still controlled after its release");
                    finish(helper, raptor);
                });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void attacksOnlyWhatItIsToldTo(GameTestHelper helper) {
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        UUID id = raptor.getUUID();
        LivingEntity target = helper.spawn(EntityType.COW, FAR);
        LivingEntity other = helper.spawn(EntityType.COW, new BlockPos(5, 2, 3));
        control().stay(id);
        helper.startSequence()
                .thenIdle(100)
                .thenExecute(() -> {
                    helper.assertTrue(other.isAlive() && target.isAlive(), "hunted although told to stay");
                    helper.assertTrue(control().attack(id, target, "Tester"), "refused");
                })
                .thenWaitUntil(() -> helper.assertTrue(!target.isAlive(), "target has %.0f health at %s, raptor at %s in water %s, %s, prey %s, goals %s, path %s".formatted(
                        target.getHealth(), helper.relativeVec(target.position()), helper.relativeVec(raptor.position()), raptor.isInWater(), control().chip(id), raptor.getTarget(),
                        raptor.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().getClass().getSimpleName()).toList(),
                        raptor.getNavigation().getPath())))
                .thenWaitUntil(() -> helper.assertTrue(order(id) == ControlOrder.STAY, "order is " + order(id)))
                .thenExecute(() -> {
                    helper.assertTrue(other.isAlive(), "killed a bystander");
                    finish(helper, raptor);
                });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void sleepsUntilToldOtherwise(GameTestHelper helper) {
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        UUID id = raptor.getUUID();
        control().sleep(id);
        boolean[] woke = new boolean[1];
        helper.onEachTick(() -> woke[0] |= order(id) == ControlOrder.SLEEP && !FacilityEvents.GATEWAY.read(raptor).asleep());
        helper.startSequence()
                .thenIdle(150)
                .thenExecute(() -> {
                    helper.assertTrue(!woke[0], "woke up by itself");
                    control().stay(id);
                    helper.assertTrue(!FacilityEvents.GATEWAY.read(raptor).asleep(), "did not wake");
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(!FacilityEvents.GATEWAY.read(raptor).asleep(), "fell asleep again");
                    finish(helper, raptor);
                });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 400)
    public static void switchedOffChipTakesNoOrders(GameTestHelper helper) {
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        UUID id = raptor.getUUID();
        control().stay(id);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(controlled(raptor), "not controlled");
                    control().setActive(id, false);
                    helper.assertTrue(!control().stay(id) && !control().move(id, place(helper, FAR)), "accepted an order");
                })
                .thenIdle(110)
                .thenExecute(() -> {
                    helper.assertTrue(!controlled(raptor), "still controlled");
                    control().setActive(id, true);
                    helper.assertTrue(control().stay(id), "refused after switching on");
                    finish(helper, raptor);
                });
    }

    /** In its own batch, because it stops every chipped dinosaur on the server. */
    @GameTest(template = "empty", batch = "control_emergency", timeoutTicks = 300)
    public static void emergencyStopReachesEveryChip(GameTestHelper helper) {
        List<Mob> group = List.of(chipped(helper, "velociraptor", NEAR), chipped(helper, "triceratops", FAR),
                chipped(helper, "compsognathus", new BlockPos(3, 2, 12)));
        control().move(group.get(0).getUUID(), place(helper, FAR));
        control().setActive(group.get(2).getUUID(), false);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> facility().tablets().perform(staff, TabletAction.CONTROL_EMERGENCY, UUID.randomUUID()))
                .thenIdle(100)
                .thenExecute(() -> {
                    for (Mob mob : group) {
                        helper.assertTrue(FacilityEvents.GATEWAY.read(mob).asleep(), mob.getType() + " is awake");
                    }
                    PlayerGameTests.leave(helper, staff);
                    finish(helper, group.toArray(Mob[]::new));
                });
    }

    /** Its own batch, so no robot of another test answers the alarm. */
    @GameTest(template = "empty", batch = "control_escape", timeoutTicks = 900)
    public static void controlledDinosaurRaisesNoAlarm(GameTestHelper helper) {
        Facility facility = facility();
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        raptor.setNoAi(true);
        UUID id = raptor.getUUID();
        BlockPos from = helper.absolutePos(BlockPos.ZERO);
        BlockPos to = helper.absolutePos(new BlockPos(6, 6, 6));
        ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), "Test " + UUID.randomUUID(),
                helper.getLevel().dimension().location().toString(),
                from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        facility.addArea(area);
        facility.assign(id, Optional.of(area.id()));
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        control().stay(id);
        Vec3 outside = helper.absoluteVec(Vec3.atBottomCenterOf(FAR));
        raptor.moveTo(outside);
        helper.startSequence()
                .thenIdle(120)
                .thenExecute(() -> {
                    helper.assertTrue(facility.security().incident(id).isEmpty(), "alarm although controlled");
                    control().release(id);
                })
                .thenWaitUntil(() -> helper.assertTrue(facility.security().incident(id).isPresent(), "no alarm after its release"))
                .thenExecute(() -> {
                    raptor.setNoAi(false);
                    facility.tablets().perform(guard, TabletAction.CONTROL_HOME, id);
                    helper.assertTrue(order(id) == ControlOrder.MOVE, "order is " + order(id));
                    helper.assertTrue(facility.security().incident(id).isEmpty(), "alarm continues");
                })
                .thenWaitUntil(() -> helper.assertTrue(order(id) == ControlOrder.STAY
                        && area.contains(FacilityEvents.GATEWAY.read(raptor).position()), "not home: %s, asleep %s, %s".formatted(
                        helper.relativeVec(raptor.position()), FacilityEvents.GATEWAY.read(raptor).asleep(), control().chip(id))))
                .thenExecute(() -> {
                    facility.removeArea(area.id());
                    PlayerGameTests.leave(helper, guard);
                    finish(helper, raptor);
                });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 900)
    public static void remoteCommandsAGroup(GameTestHelper helper) {
        Mob first = chipped(helper, "velociraptor", new BlockPos(3, 2, 4));
        Mob second = chipped(helper, "velociraptor", new BlockPos(6, 2, 4));
        Mob left = chipped(helper, "velociraptor", new BlockPos(12, 2, 3));
        control().stay(first.getUUID());
        control().stay(second.getUUID());
        control().stay(left.getUUID());
        ServerPlayer guard = PlayerGameTests.player(helper, AccessLevel.SECURITY);
        guard.setInvulnerable(true);
        ItemStack remote = ModItems.CONTROL_REMOTE.toStack();
        Vec3 aim = helper.absoluteVec(new Vec3(8.5, 2, 11.5));
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    use(guard, first, remote);
                    use(guard, second, remote);
                    List<UUID> selected = remote.get(ModItems.CONTROL_SELECTION.get());
                    helper.assertTrue(selected != null && selected.equals(List.of(first.getUUID(), second.getUUID())), "selection: " + selected);
                    use(guard, guard, remote);
                    helper.assertTrue(order(first.getUUID()) == ControlOrder.STAY, "it may attack a person");

                    // Points at the floor from above, as a person on a catwalk would.
                    guard.moveTo(aim.x, aim.y + 5, aim.z, 0, 90);
                    guard.setItemInHand(InteractionHand.MAIN_HAND, remote);
                    remote.use(helper.getLevel(), guard, InteractionHand.MAIN_HAND);
                    helper.assertTrue(order(first.getUUID()) == ControlOrder.MOVE && order(second.getUUID()) == ControlOrder.MOVE, "not sent");
                    helper.assertTrue(order(left.getUUID()) == ControlOrder.STAY, "sent one that was not selected");
                    PlayerGameTests.leave(helper, guard);
                })
                .thenWaitUntil(() -> {
                    for (Mob mob : List.of(first, second)) {
                        helper.assertTrue(order(mob.getUUID()) == ControlOrder.STAY && mob.position().distanceTo(aim) < 7,
                                "%.1f blocks away, both at %s, %s, %s health, asleep %s, goals %s, moving %s, path %s".formatted(mob.position().distanceTo(aim), List.of(helper.relativeVec(first.position()), helper.relativeVec(second.position())),
                                        control().chip(mob.getUUID()), mob.getHealth(), FacilityEvents.GATEWAY.read(mob).asleep(),
                                        mob.goalSelector.getAvailableGoals().stream().filter(goal -> goal.isRunning()).map(goal -> goal.getGoal().getClass().getSimpleName()).toList(),
                                        mob.getDeltaMovement(), mob.getNavigation().getPath()));
                    }
                })
                .thenExecute(() -> finish(helper, first, second, left));
    }

    /** A triceratops wants to sleep at night. Orders and robots interrupt that, and must not knock it out. */
    @GameTest(template = "empty", batch = "bedtime", timeoutTicks = 600)
    public static void bedtimeDoesNotStopACommandedDinosaur(GameTestHelper helper) {
        helper.setDayTime(18000);
        Mob trike = chipped(helper, "triceratops", NEAR);
        control().move(trike.getUUID(), place(helper, FAR));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(order(trike.getUUID()) == ControlOrder.STAY, "asleep %s at %s".formatted(
                        FacilityEvents.GATEWAY.read(trike).asleep(), helper.relativeVec(trike.position()))))
                .thenExecute(() -> {
                    helper.assertTrue(trike.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(FAR))) < 4, "gave up");
                    helper.setDayTime(4000);
                    finish(helper, trike);
                });
    }

    @GameTest(template = "empty", batch = "bedtime_driven", timeoutTicks = 600)
    public static void bedtimeDoesNotStopADrivenDinosaur(GameTestHelper helper) {
        helper.setDayTime(18000);
        Mob trike = spawn(helper, "triceratops", NEAR);
        Vec3 goal = helper.absoluteVec(Vec3.atBottomCenterOf(FAR));
        FacilityEvents.GATEWAY.drive(trike, goal);
        helper.onEachTick(() -> FacilityEvents.GATEWAY.drive(trike, goal));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(trike.position().distanceTo(goal) < 4, "asleep %s at %s".formatted(
                        FacilityEvents.GATEWAY.read(trike).asleep(), helper.relativeVec(trike.position()))))
                .thenExecute(() -> {
                    helper.setDayTime(4000);
                    trike.discard();
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void chipsSurviveSavingAndLoading(GameTestHelper helper) {
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        raptor.setNoAi(true);
        control().move(raptor.getUUID(), place(helper, FAR));
        ChipRecord chip = control().chip(raptor.getUUID()).orElseThrow();
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = facility().data().save(new CompoundTag(), registries);
        ChipRecord loaded = FacilityData.load(saved, registries).chip(raptor.getUUID());
        helper.assertTrue(chip.equals(loaded), "saved " + chip + ", loaded " + loaded);
        finish(helper, raptor);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void tabletRefusesStaffWithoutClearance(GameTestHelper helper) {
        Mob raptor = chipped(helper, "velociraptor", NEAR);
        raptor.setNoAi(true);
        ServerPlayer staff = PlayerGameTests.player(helper, AccessLevel.STAFF);
        facility().tablets().perform(staff, TabletAction.CONTROL_STAY, raptor.getUUID());
        helper.assertTrue(order(raptor.getUUID()) == ControlOrder.NONE, "accepted");
        PlayerGameTests.leave(helper, staff);
        finish(helper, raptor);
    }

    private static Mob chipped(GameTestHelper helper, String species, BlockPos at) {
        Mob dinosaur = spawn(helper, species, at);
        ImplantResult result = control().implant(dinosaur, true);
        helper.assertTrue(result == ImplantResult.IMPLANTED, species + ": " + result);
        return dinosaur;
    }

    private static Mob spawn(GameTestHelper helper, String species, BlockPos at) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species));
        return (Mob) helper.spawn(type, at);
    }

    /** Leaves nothing behind in the facility that other tests share. */
    private static void finish(GameTestHelper helper, Mob... dinosaurs) {
        for (Mob dinosaur : dinosaurs) {
            facility().unregister(dinosaur.getUUID());
            helper.assertTrue(control().chip(dinosaur.getUUID()).isEmpty(), "the chip outlived the registration");
            dinosaur.discard();
        }
        helper.succeed();
    }

    private static void use(ServerPlayer player, Entity on, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.interactOn(on, InteractionHand.MAIN_HAND);
    }

    private static boolean controlled(Mob dinosaur) {
        return dinosaur.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.isRunning() && goal.getPriority() < -1);
    }

    private static ControlOrder order(UUID id) {
        return control().chip(id).map(ChipRecord::order).orElse(ControlOrder.NONE);
    }

    private static double distance(GameTestHelper helper, Entity entity, BlockPos to) {
        return entity.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(to)));
    }

    private static FacilityPos place(GameTestHelper helper, BlockPos at) {
        Vec3 pos = helper.absoluteVec(Vec3.atBottomCenterOf(at));
        return new FacilityPos(helper.getLevel().dimension().location().toString(), pos.x, pos.y, pos.z);
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    private static MindControl control() {
        return facility().mindControl();
    }

    private ControlGameTests() {}
}
