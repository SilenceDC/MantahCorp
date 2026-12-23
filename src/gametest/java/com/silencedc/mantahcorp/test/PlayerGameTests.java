package com.silencedc.mantahcorp.test;

import java.util.ArrayList;
import net.minecraft.world.entity.Mob;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.Util;
import com.mojang.authlib.GameProfile;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.PatrolRoute;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.tablet.TabletAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** What a person does with the items and robots, performed by a simulated player. */
@GameTestHolder(MantahCorpTests.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {
    private static final String BATCH = "players";

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void robotFollowsStaysAndStandsBy(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(2, 2, 2));
        ServerPlayer player = player(helper, AccessLevel.STAFF);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    stand(helper, player, 13, 13);
                    use(player, brad, ItemStack.EMPTY);
                    helper.assertTrue(brad.order() == UnitOrder.FOLLOW, "order is " + brad.order());
                })
                .thenWaitUntil(() -> helper.assertTrue(brad.distanceTo(player) < 4, "%.1f blocks behind".formatted(brad.distanceTo(player))))
                .thenExecute(() -> {
                    use(player, brad, ItemStack.EMPTY);
                    helper.assertTrue(brad.order() == UnitOrder.STAY, "order is " + brad.order());
                    player.setShiftKeyDown(true);
                    use(player, brad, ItemStack.EMPTY);
                    helper.assertTrue(brad.order() == UnitOrder.STANDBY, "order is " + brad.order());
                    use(player, brad, ItemStack.EMPTY);
                    helper.assertTrue(brad.order() == UnitOrder.STAY, "order is " + brad.order());
                    leave(helper, player);
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void strangersAreRefused(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(2, 2, 2));
        ServerPlayer player = player(helper, AccessLevel.NONE);
        helper.runAfterDelay(20, () -> {
            use(player, brad, ItemStack.EMPTY);
            facility().tablets().perform(player, TabletAction.ORDER_FOLLOW, brad.unitId());
            helper.assertTrue(brad.order() == UnitOrder.STAY, "a stranger gave it an order");
            leave(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 600)
    public static void plannerMarksARouteAndStartsAPatrol(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(2, 2, 2));
        ServerPlayer player = player(helper, AccessLevel.STAFF);
        ItemStack planner = ModItems.PATROL_PLANNER.toStack();
        BlockPos end = new BlockPos(12, 2, 4);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    mark(helper, player, planner, new BlockPos(4, 1, 4));
                    use(player, brad, planner);
                    helper.assertTrue(brad.order() == UnitOrder.STAY, "started a route with one waypoint");
                    mark(helper, player, planner, new BlockPos(9, 1, 9));
                    player.setShiftKeyDown(true);
                    mark(helper, player, planner, new BlockPos(9, 1, 9)); // Undo.
                    player.setShiftKeyDown(false);
                    mark(helper, player, planner, end.below());
                    PatrolRoute route = planner.get(ModItems.PATROL_ROUTE.get());
                    helper.assertTrue(route != null && route.waypoints().equals(
                            List.of(helper.absolutePos(new BlockPos(4, 2, 4)), helper.absolutePos(end))), "route: " + route);
                    use(player, brad, planner);
                    helper.assertTrue(brad.order() == UnitOrder.PATROL, "order is " + brad.order());
                    leave(helper, player);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        brad.position().distanceTo(helper.absoluteVec(Vec3.atBottomCenterOf(end))) < 2, "not at the last waypoint"))
                .thenSucceed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void tabletOrdersReachTheRobot(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(2, 2, 2));
        ServerPlayer player = player(helper, AccessLevel.STAFF);
        helper.runAfterDelay(20, () -> {
            for (TabletAction action : TabletAction.values()) {
                if (action.order() != null && action.order() != UnitOrder.PATROL) {
                    facility().tablets().perform(player, action, brad.unitId());
                    helper.assertTrue(brad.order() == action.order(), action + " led to " + brad.order());
                }
            }
            leave(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void redstoneRestartsAnEmptyRobot(GameTestHelper helper) {
        BradEntity brad = helper.spawn(ModEntities.BRAD.get(), new BlockPos(2, 2, 2));
        ServerPlayer player = player(helper, AccessLevel.STAFF);
        brad.setBattery(0);
        helper.runAfterDelay(20, () -> {
            use(player, brad, new ItemStack(Items.REDSTONE, 3));
            helper.assertTrue(brad.batteryLevel() > 0.05F, "battery: " + brad.batteryLevel());
            leave(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void robotAndStationCanBePlaced(GameTestHelper helper) {
        ServerPlayer player = player(helper, AccessLevel.STAFF);
        useOnFloor(helper, player, ModItems.BRAD.toStack(), new BlockPos(4, 1, 4));
        useOnFloor(helper, player, ModItems.BRAD_STATION.toStack(), new BlockPos(10, 1, 10));
        helper.assertEntityPresent(ModEntities.BRAD.get(), new BlockPos(4, 2, 4));
        helper.assertBlockPresent(ModBlocks.BRAD_STATION.get(), new BlockPos(10, 2, 10));
        BlockPos at = helper.absolutePos(new BlockPos(10, 2, 10));
        helper.assertTrue(facility().stations().all().stream().anyMatch(s -> s.x() == at.getX() && s.z() == at.getZ()), "station not listed");
        leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void everyRecipeLoads(GameTestHelper helper) {
        for (String name : List.of("command_tablet", "brad", "brad_station", "brad_x", "brad_x_station", "patrol_planner", "control_chip", "control_remote", "drone", "drone_station", "transporter", "transporter_station", "security_door", "containment_gate", "elevator_platform", "floor_marker", "control_panel",
                "warning_light", "emergency_button", "builder_tool", "keycard", "wall_panel", "banded_wall_panel", "wall_vent", "facility_floor", "hazard_floor", "ceiling_light",
                "command_screen", "command_console", "security_camera", "research_terminal",
                "supply_depot", "feeding_station", "water_trough", "landing_beacon", "repair_parts", "meat_feed", "plant_feed", "fish_feed",
                "power_generator", "battery_bank", "power_distributor", "power_cable", "solar_panel")) {
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(MantahCorp.id(name)).isPresent(), "no recipe for " + name);
        }
        helper.succeed();
    }

    private static Facility facility() {
        return FacilityEvents.facility();
    }

    /** In the world, but without a client, so nothing is sent to it. */
    static ServerPlayer player(GameTestHelper helper, AccessLevel level) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "Tester"));
        facility().setAccess(player.getUUID(), "Tester", level);
        stand(helper, player, 5, 5);
        helper.getLevel().addNewPlayer(player);
        return player;
    }

    static void stand(GameTestHelper helper, ServerPlayer player, int x, int z) {
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(x, 2, z)));
        player.moveTo(at.x, at.y, at.z);
    }

    static void leave(GameTestHelper helper, ServerPlayer player) {
        helper.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
    }

    static void use(ServerPlayer player, SecurityRobot brad, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.interactOn(brad, InteractionHand.MAIN_HAND);
    }

    private static void mark(GameTestHelper helper, ServerPlayer player, ItemStack planner, BlockPos floor) {
        useOnFloor(helper, player, planner, floor);
    }

    private static void useOnFloor(GameTestHelper helper, ServerPlayer player, ItemStack held, BlockPos floor) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos at = helper.absolutePos(floor);
        held.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false)));
    }

    /** Only the dead can be taken off the list, and only by those who may. */
    @GameTest(template = "empty", batch = "remove_deceased", timeoutTicks = 400)
    public static void deceasedDinosaursAreTakenOffTheList(GameTestHelper helper) {
        ServerPlayer guard = player(helper, AccessLevel.SECURITY);
        ServerPlayer staff = player(helper, AccessLevel.STAFF);
        List<Mob> dinosaurs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Mob raptor = (Mob) helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")), new BlockPos(4 + i * 4, 2, 8));
            raptor.setNoAi(true);
            FacilityEvents.facility().register(raptor, "Old " + i).orElseThrow();
            dinosaurs.add(raptor);
        }
        UUID alive = dinosaurs.get(0).getUUID();
        UUID dead = dinosaurs.get(1).getUUID();
        UUID alsoDead = dinosaurs.get(2).getUUID();
        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> {
                    FacilityEvents.facility().tablets().perform(guard, TabletAction.DINOSAUR_REMOVE, alive);
                    helper.assertTrue(FacilityEvents.facility().data().dinosaur(alive) != null, "removed one that is alive");
                    dinosaurs.subList(1, 3).forEach(raptor -> raptor.hurt(raptor.damageSources().genericKill(), Float.MAX_VALUE));
                })
                .thenWaitUntil(() -> {
                    for (UUID id : List.of(dead, alsoDead)) {
                        helper.assertTrue(!FacilityEvents.facility().data().dinosaur(id).alive(), "not noticed");
                    }
                })
                .thenExecute(() -> {
                    FacilityEvents.facility().tablets().perform(staff, TabletAction.DINOSAUR_REMOVE, dead);
                    helper.assertTrue(FacilityEvents.facility().data().dinosaur(dead) != null, "removed without permission");
                    FacilityEvents.facility().tablets().perform(guard, TabletAction.DINOSAUR_REMOVE, dead);
                    helper.assertTrue(FacilityEvents.facility().data().dinosaur(dead) == null, "still on the list");
                    helper.assertTrue(FacilityEvents.facility().data().dinosaur(alsoDead) != null, "removed the wrong one");
                    FacilityEvents.facility().tablets().perform(guard, TabletAction.DINOSAUR_REMOVE_ALL, Util.NIL_UUID);
                    helper.assertTrue(FacilityEvents.facility().data().dinosaur(alsoDead) == null, "still on the list after all were removed");
                    helper.assertTrue(FacilityEvents.facility().data().dinosaur(alive) != null, "removed one that is alive");
                    FacilityEvents.facility().unregister(alive);
                    dinosaurs.forEach(Entity::discard);
                    leave(helper, guard);
                    leave(helper, staff);
                })
                .thenSucceed();
    }

    private PlayerGameTests() {}
}
