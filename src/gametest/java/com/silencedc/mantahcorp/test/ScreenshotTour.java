package com.silencedc.mantahcorp.test;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import com.silencedc.mantahcorp.client.tracking.CollarScreen;
import com.silencedc.mantahcorp.vehicle.Column;
import net.minecraft.util.Mth;
import java.util.ArrayList;
import com.silencedc.mantahcorp.client.tracking.ConvoyScreen;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.CameraBlock;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.client.center.CenterClient;
import com.silencedc.mantahcorp.client.center.CenterLayout;
import com.silencedc.mantahcorp.client.center.CenterScreen;
import com.silencedc.mantahcorp.client.center.WallPointer;
import com.silencedc.mantahcorp.client.dome.ClientDomes;
import com.silencedc.mantahcorp.client.dome.ClimateScreen;
import com.silencedc.mantahcorp.client.dome.PlannerScreen;
import com.silencedc.mantahcorp.client.infrastructure.FloorScreen;
import com.silencedc.mantahcorp.client.medical.ScanScreen;
import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletLayout;
import com.silencedc.mantahcorp.client.tablet.TabletScreen;
import com.silencedc.mantahcorp.client.tracking.AreaScreen;
import com.silencedc.mantahcorp.client.tracking.BoundaryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.BlockHitResult;
import com.silencedc.mantahcorp.client.tracking.HologramPanels;
import com.silencedc.mantahcorp.client.tracking.ProfileScreen;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.facility.FacilitySettings;
import com.silencedc.mantahcorp.facility.LabSettings;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Sample;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.infrastructure.DoorBlockEntity;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import com.silencedc.mantahcorp.infrastructure.StorageBayBlock;
import com.silencedc.mantahcorp.medical.MedicalCase;
import com.silencedc.mantahcorp.registry.ModBlocks;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.BradEntity;
import com.silencedc.mantahcorp.robot.BradXEntity;
import com.silencedc.mantahcorp.robot.ChargingStationBlock;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.EmpPulseEntity;
import com.silencedc.mantahcorp.robot.PatrolRoute;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.supply.SeaplaneEntity;
import com.silencedc.mantahcorp.supply.SupplyBlock;
import com.silencedc.mantahcorp.tablet.TabletSection;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * Plays the game by itself for CI: creates a world, stages an escape, opens the tablet the way a
 * player does, and photographs every page at several window sizes. Active only in the screenshots run.
 */
@EventBusSubscriber(modid = MantahCorpTests.MOD_ID, value = Dist.CLIENT)
public final class ScreenshotTour {
    private record Step(String name, BooleanSupplier ready, Runnable action) {}

    private record View(String name, int width, int height, int guiScale) {}

    private static final List<View> VIEWS = List.of(
            new View("1280x720", 1280, 720, 2),
            new View("smallest", 854, 480, 2),
            new View("1920x1080", 1920, 1080, 3));

    private static final Queue<Step> STEPS = new ArrayDeque<>();
    private static int wait;
    private static volatile BlockPos studio;
    private static volatile BlockPos home;
    private static int stuck;

    static {
        if (Boolean.getBoolean("mantahcorp.screenshots")) {
            plan();
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        measureRide();
        Step step = STEPS.peek();
        if (step == null || wait-- > 0) {
            return;
        }
        if (!step.ready.getAsBoolean()) {
            if (++stuck > 6000) {
                throw new IllegalStateException("Screenshot tour is stuck at: " + step.name + ", screen " + minecraft().screen);
            }
            return;
        }
        stuck = 0;
        MantahCorp.LOGGER.info("Screenshot tour: {}", step.name);
        STEPS.remove();
        step.action.run();
    }

    private static void plan() {
        add("create world", () -> minecraft().screen instanceof TitleScreen && minecraft().getOverlay() == null, ScreenshotTour::createWorld);
        add("stage facility", () -> minecraft().player != null && minecraft().screen == null, () -> {
            onServer(ScreenshotTour::stage);
            wait = 200; // Long enough to confirm the escape and render the dinosaurs.
        });
        add("photograph world", () -> true, () -> photograph("world"));
        add("select with the remote", () -> true, () -> {
            onServer(player -> {
                ItemStack remote = ModItems.CONTROL_REMOTE.toStack();
                remote.set(ModItems.CONTROL_SELECTION.get(), FacilityEvents.facility().mindControl().chips().stream()
                        .filter(ChipRecord::active).map(ChipRecord::dinosaurId).toList());
                player.setItemInHand(InteractionHand.MAIN_HAND, remote);
                player.teleportTo(player.serverLevel(), player.getX(), player.getY(), player.getZ(), 0, 10);
            });
            wait = 60;
        });
        add("photograph the remote", () -> true, () -> photograph("control_remote"));
        // While something is being built, only its part of the tour, see build.gradle.
        String part = System.getProperty("mantahcorp.tour", "");
        if (!part.isEmpty()) {
            add("find the ground", () -> true, () -> {
                home = minecraft().player.blockPosition();
                wait = 5;
            });
            if (part.equals("behavior")) {
                photographBehavior();
            } else if (part.equals("sea")) {
                photographSea();
            } else if (part.equals("cars")) {
                photographVehicles();
            } else {
                photographCommandCenter();
            }
            add("finish", () -> true, () -> {
                MantahCorp.LOGGER.info("Screenshot tour complete");
                wait = 20;
                add("quit", () -> true, () -> minecraft().stop());
            });
            return;
        }
        photographRobots(ModEntities.BRAD, "brad", ModBlocks.BRAD_STATION, -200, 4);
        photographPatrol();
        photographRobots(ModEntities.BRAD_X, "brad_x", ModBlocks.BRAD_X_STATION, -400, 6);
        measureFrames();
        photographPulse();
        photographDrones();
        photographInfrastructure();
        photographTransporter();
        photographMedical();
        photographSupplies();
        photographPower();
        photographVehicles();
        photographBehavior();
        photographSea();
        photographLaboratory();
        photographDomes();
        photographHolograms();
        photographUndergroundDome();
        photographBoundaries();
        photographCommandCenter();
        returnHome();
        add("use tablet", () -> minecraft().player.getMainHandItem().is(ModItems.COMMAND_TABLET.get()),
                () -> minecraft().gameMode.useItem(minecraft().player, InteractionHand.MAIN_HAND));
        for (View view : VIEWS) {
            add("resize to " + view.name, () -> tablet() != null, () -> {
                minecraft().options.guiScale().set(view.guiScale);
                minecraft().getWindow().setWindowed(view.width, view.height);
                wait = 10;
            });
            add("apply scale", () -> true, () -> minecraft().resizeDisplay());
            for (TabletSection section : TabletSection.values()) {
                add("open " + section, () -> tablet() != null, () -> {
                    tablet().open(section);
                    wait = 5;
                });
                add("photograph " + section, () -> tablet().isLoaded() && tablet().section() == section,
                        () -> photograph(view.name + "_" + section.name().toLowerCase(Locale.ROOT)));
            }
        }
        photographProfiles();
        add("open units again", () -> tablet() != null, () -> tablet().open(TabletSection.UNITS));
        add("select all units", () -> tablet().isLoaded(), () -> {
            TabletLayout.Rect button = TabletLayout.compute(tablet().width, tablet().height, 2).footerCell(0, 0, 3);
            tablet().mouseClicked(button.x() + 5, button.y() + 5, 0);
            wait = 5;
        });
        add("photograph selected units", () -> true, () -> photograph("units_selected"));
        add("open control again", () -> tablet() != null, () -> tablet().open(TabletSection.CONTROL));
        add("select all chips", () -> tablet().isLoaded(), () -> {
            TabletLayout.Rect button = TabletLayout.compute(tablet().width, tablet().height, 3).footerCell(0, 0, 3);
            tablet().mouseClicked(button.x() + 5, button.y() + 5, 0);
            wait = 5;
        });
        add("photograph selected chips", () -> true, () -> photograph("control_selected"));
        add("open alerts again", () -> tablet() != null, () -> tablet().open(TabletSection.ALERTS));
        add("click the incident", () -> tablet().isLoaded(), () -> {
            TabletLayout layout = TabletLayout.compute(tablet().width, tablet().height, 1);
            tablet().mouseClicked(layout.list().x() + 10, layout.list().y() + 10, 0);
            tablet().mouseClicked(layout.footer().right() - 10, layout.footer().y() + 5, 0);
        });
        add("wait for the server to stand down", () -> FacilityEvents.facility().security().incidents().stream()
                .allMatch(incident -> incident.state() == Incident.State.STOOD_DOWN), () -> wait = 20);
        add("photograph stand down", () -> true, () -> photograph("stand_down"));
        add("finish", () -> true, () -> {
            MantahCorp.LOGGER.info("Screenshot tour complete");
            wait = 20;
            add("quit", () -> true, () -> minecraft().stop());
        });
    }

    /** Portraits against the sky, each a still robot in one state, then one walking and running past. */
    private static void photographRobots(Supplier<? extends EntityType<? extends SecurityRobot>> type, String prefix,
                                         Supplier<ChargingStationBlock> station, int row, double distance) {
        add("line up " + prefix, () -> true, () -> {
            minecraft().getWindow().setWindowed(1280, 720);
            minecraft().options.fov().set(42);
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                if (home == null) {
                    home = player.blockPosition();
                }
                BlockPos at = home.offset(0, 0, row);
                studio = at;
                portrait(type, level, at, 0, 60, RobotStance.STANDING, false);
                portrait(type, level, at, 20, 60, RobotStance.SITTING, false);
                portrait(type, level, at, 40, 60, RobotStance.CHARGING, false);
                portrait(type, level, at, 60, 60, RobotStance.STANDING, true);
                portrait(type, level, at, 80, 90, RobotStance.STANDING, false);
                portrait(type, level, at, 100, 200, RobotStance.STANDING, false);
                portrait(type, level, at, 120, 0, RobotStance.STANDING, false);
            });
            wait = 20;
        });
        String[] names = {"idle", "sitting", "charging", "alert", "side", "back", "front"};
        for (int i = 0; i < names.length; i++) {
            int x = i * 20;
            String name = names[i];
            add("walk to " + name, () -> true, () -> {
                camera(x, distance);
                minecraft().options.hideGui = true;
                wait = 60; // Chunks and models load, and animations blend in.
            });
            add("photograph " + name, () -> true, () -> photograph(prefix + "_" + name));
        }
        add("wait for its check", () -> true, () -> {
            camera(120, distance);
            wait = 60;
        });
        add("photograph the check", () -> minecraft().level.getEntitiesOfClass(SecurityRobot.class, new AABB(studio.offset(120, 0, 0)).inflate(4)).stream()
                .anyMatch(robot -> robot.checkingFor() > 40 && robot.checkingFor() < 60), () -> photograph(prefix + "_check"));
        for (boolean run : new boolean[]{false, true}) {
            String name = run ? "run" : "walk";
            add("send past at a " + name, () -> true, () -> {
                onServer(player -> {
                    SecurityRobot brad = robot(type, player.serverLevel(), studio.offset(150, 0, 0), -90);
                    brad.goalSelector.removeAllGoals(goal -> true);
                    player.serverLevel().addFreshEntity(brad);
                });
                camera(156, distance + 0.2);
                wait = 40; // Paths are refused until it stands on the ground.
            });
            add("go", () -> true, () -> onServer(player -> player.serverLevel()
                    .getEntitiesOfClass(SecurityRobot.class, player.getBoundingBox().inflate(24))
                    .forEach(brad -> brad.getNavigation().moveTo(studio.getX() + 175, studio.getY(), studio.getZ(), run ? brad.runFactor() : 1))));
            for (int i = 0; i < 4; i++) {
                double from = trackPosition(i);
                String frame = prefix + "_" + name + "_" + i;
                add("photograph " + frame, () -> passing(from), () -> photograph(frame));
            }
            add("clear the track", () -> true, () -> {
                onServer(player -> player.serverLevel().getEntitiesOfClass(SecurityRobot.class, player.getBoundingBox().inflate(24)).forEach(SecurityRobot::discard));
                wait = 20;
            });
        }
        add("send a tired robot to its station", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                level.setBlockAndUpdate(studio.offset(200, 0, 0), station.get().defaultBlockState()
                        .setValue(ChargingStationBlock.FACING, Direction.SOUTH));
                player.teleportTo(level, studio.getX() + 0.5 + 200 + distance * 0.52, studio.getY() + 0.6, studio.getZ() + 0.5 + distance, 153, 16);
            });
            wait = 80;
        });
        add("photograph the station", () -> minecraft().level.getBlockState(studio.offset(200, 0, 0)).is(station.get()),
                () -> {
                    photograph(prefix + "_station_empty");
                    onServer(player -> {
                        ServerLevel level = player.serverLevel();
                        SecurityRobot brad = robot(type, level, studio.offset(204, 0, -3), 0);
                        brad.setBattery(0.2F);
                        level.addFreshEntity(brad);
                    });
                });
        add("wait for docking", () -> minecraft().level.getBlockState(studio.offset(200, 0, 0)).getOptionalValue(ChargingStationBlock.CHARGING).orElse(false),
                () -> wait = 50);
        add("photograph docked", () -> true, () -> photograph(prefix + "_station_docked"));
    }

    /** How much slower the game draws with many robots in view. Without a graphics card only the comparison means something. */
    private static void measureFrames() {
        int[] counts = {0, 1, 5, 10, 25};
        for (int step = 0; step < counts.length; step++) {
            int from = step == 0 ? 0 : counts[step - 1];
            int count = counts[step];
            add("line up " + count, () -> true, () -> {
                minecraft().options.framerateLimit().set(260);
                minecraft().options.enableVsync().set(false);
                onServer(player -> {
                    BlockPos at = studio.offset(300, 0, 0);
                    for (int i = from; i < count; i++) {
                        SecurityRobot brad = robot(ModEntities.BRAD, player.serverLevel(), at.offset(-8 + i % 5 * 4, 0, -i / 5 * 4), 0);
                        player.serverLevel().addFreshEntity(brad);
                    }
                    player.teleportTo(player.serverLevel(), at.getX() + 0.5, at.getY() + 3, at.getZ() + 10.5, 180, 15);
                });
                wait = 120;
            });
            add("count frames with " + count, () -> true, () -> {
                MantahCorp.LOGGER.info("Frames: {} a second with {} B.R.A.D.s in view", minecraft().getFps(), count);
                if (count == 25) {
                    photograph("robots_25");
                    onServer(player -> player.serverLevel().getEntitiesOfClass(SecurityRobot.class, player.getBoundingBox().inflate(40)).forEach(Entity::discard));
                }
            });
        }
    }

    private static void photographPatrol() {
        add("plan a route", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                BlockPos at = studio.offset(240, 0, 0);
                List<BlockPos> points = List.of(at.offset(-4, 0, -6), at.offset(4, 0, -7), at.offset(5, 0, -1), at.offset(-3, 0, -2));
                ItemStack planner = ModItems.PATROL_PLANNER.toStack();
                planner.set(ModItems.PATROL_ROUTE.get(), new PatrolRoute(level.dimension().location().toString(), points));
                player.setItemInHand(InteractionHand.MAIN_HAND, planner);
                SecurityRobot brad = robot(ModEntities.BRAD, level, points.get(0), -90);
                level.addFreshEntity(brad);
                brad.patrol(points);
                player.teleportTo(level, at.getX() + 0.5, at.getY() + 3.5, at.getZ() + 5.5, 180, 32);
            });
            minecraft().options.hideGui = false;
            minecraft().options.fov().set(60);
            wait = 120;
        });
        add("photograph patrol", () -> true, () -> photograph("patrol_route"));
    }

    /** A raptor eight blocks away, a charging mouth, the pulse in flight, and the hit. */
    private static void photographPulse() {
        add("stage the pulse", () -> true, () -> {
            minecraft().options.fov().set(50);
            minecraft().options.hideGui = true;
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                portrait(ModEntities.BRAD_X, level, studio, 240, -90, RobotStance.STANDING, true);
                Mob raptor = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")).create(level);
                raptor.setNoAi(true);
                raptor.moveTo(studio.getX() + 248.5, studio.getY(), studio.getZ() + 0.5, 90, 0);
                level.addFreshEntity(raptor);
            });
            camera(244, 8);
            wait = 60;
        });
        for (boolean low : new boolean[]{false, true}) {
            String suffix = low ? "_low" : "";
            add("charge" + suffix, () -> true, () -> {
                shooter(robot -> {
                    robot.setLow(low);
                    robot.chargePulse();
                });
                wait = 14;
            });
            add("photograph the charge" + suffix, () -> true, () -> {
                photograph("brad_x_charging_pulse" + suffix);
                shooter(robot -> robot.firePulse(robot.level().getEntitiesOfClass(Mob.class, robot.getBoundingBox().inflate(12),
                        mob -> !(mob instanceof SecurityRobot)).getFirst()));
            });
            add("photograph the pulse" + suffix, () -> minecraft().level.getEntitiesOfClass(EmpPulseEntity.class, new AABB(studio).move(244, 1, 0).inflate(8)).stream()
                    .anyMatch(pulse -> pulse.getX() > studio.getX() + 242.5), () -> {
                photograph("brad_x_pulse" + suffix);
                wait = 10;
            });
            add("photograph the hit" + suffix, () -> true, () -> {
                photograph("brad_x_electrified" + suffix);
                wait = 40;
            });
        }
    }

    /** Hovering, docked, and around a tyrannosaur that has left its paddock. */
    private static void photographDrones() {
        add("line up drones", () -> true, () -> {
            minecraft().options.fov().set(42);
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                studio = home.offset(0, 0, -600);
                for (int i = 0; i < 4; i++) {
                    DroneEntity drone = ModEntities.DRONE.get().create(level);
                    drone.moveTo(studio.getX() + i * 20 + 0.5, studio.getY() + 1.2, studio.getZ() + 0.5, new float[]{40, 0, 90, 200}[i], 0);
                    drone.yBodyRot = drone.getYRot();
                    drone.setNoAi(true);
                    level.addFreshEntity(drone);
                }
                level.setBlockAndUpdate(studio.offset(80, 0, 0), ModBlocks.DRONE_STATION.get().defaultBlockState()
                        .setValue(ChargingStationBlock.FACING, Direction.SOUTH));
            });
            wait = 20;
        });
        String[] names = {"idle", "front", "side", "back"};
        for (int i = 0; i < names.length; i++) {
            int x = i * 20;
            String name = names[i];
            add("fly to " + name, () -> true, () -> {
                camera(x, 4.5);
                minecraft().options.hideGui = true;
                wait = 60;
            });
            add("photograph drone " + name, () -> true, () -> photograph("drone_" + name));
        }
        add("walk to the dock", () -> true, () -> {
            camera(80, 5);
            wait = 60;
        });
        add("send a tired drone", () -> true, () -> {
            photograph("drone_station_empty");
            onServer(player -> {
                DroneEntity drone = ModEntities.DRONE.get().create(player.serverLevel());
                drone.moveTo(studio.getX() + 83.5, studio.getY(), studio.getZ() - 2.5, 0, 0);
                drone.setBattery(0.2F);
                player.serverLevel().addFreshEntity(drone);
            });
        });
        add("wait for the drone", () -> minecraft().level.getBlockState(studio.offset(80, 0, 0)).getOptionalValue(ChargingStationBlock.CHARGING).orElse(false),
                () -> wait = 30);
        add("photograph the docked drone", () -> true, () -> photograph("drone_station_docked"));
        add("send a drone past", () -> true, () -> {
            onServer(player -> {
                DroneEntity drone = ModEntities.DRONE.get().create(player.serverLevel());
                drone.moveTo(studio.getX() + 100.5, studio.getY() + 1, studio.getZ() + 0.5, -90, 0);
                player.serverLevel().addFreshEntity(drone);
                drone.patrol(List.of(studio.offset(125, -2, 0), studio.offset(100, -2, 0)));
            });
            camera(110, 6);
            wait = 20;
        });
        add("photograph the flyby", () -> minecraft().level.getEntitiesOfClass(DroneEntity.class, new AABB(studio).move(110, 0, 0).inflate(1.5, 5, 2)).stream()
                .anyMatch(drone -> drone.shownVelocity().length() > 0.15), () -> {
            photograph("drone_flying_right");
            onServer(player -> player.serverLevel().getEntitiesOfClass(DroneEntity.class, player.getBoundingBox().inflate(20)).forEach(DroneEntity::discard));
        });
        add("stage the containment", () -> true, () -> {
            minecraft().options.fov().set(55);
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                Facility facility = FacilityEvents.facility();
                BlockPos at = studio.offset(130, 0, 0);
                player.teleportTo(level, at.getX() + 0.5, at.getY() + 4, at.getZ() + 12, 180, 14);
                ContainmentArea valley = ContainmentArea.between(UUID.randomUUID(), "Valley", level.dimension().location().toString(),
                        at.getX() - 60, at.getY() - 3, at.getZ() - 10, at.getX() - 30, at.getY() + 20, at.getZ() + 10);
                facility.addArea(valley);
                dinosaur(facility, level, "tyrannosaurus", "Rexy", at, valley);
                for (int i = 0; i < 4; i++) {
                    DroneEntity drone = ModEntities.DRONE.get().create(level);
                    drone.moveTo(at.getX() + 8 + i * 2, at.getY(), at.getZ() + 4 - i * 4, 90, 0);
                    level.addFreshEntity(drone);
                }
            });
            wait = 60;
        });
        add("wait for the barrier", () -> minecraft().level.getEntitiesOfClass(DroneEntity.class, minecraft().player.getBoundingBox().inflate(40)).stream()
                .filter(DroneEntity::hasBarrier).count() == 4, () -> wait = 40);
        for (int i = 0; i < 2; i++) {
            String frame = "drone_barrier_" + i;
            add("photograph " + frame, () -> true, () -> {
                photograph(frame);
                wait = 6;
            });
        }
        add("provoke it", () -> true, () -> {
            onServer(player -> FacilityEvents.facility().liveDinosaurs().all().stream()
                    .filter(entity -> entity.distanceTo(player) < 40 && entity instanceof Mob)
                    .forEach(entity -> ((Mob) entity).setTarget(player.serverLevel().getEntitiesOfClass(DroneEntity.class, entity.getBoundingBox().inflate(30)).getFirst())));
            wait = 75;
        });
        add("photograph the gas", () -> true, () -> photograph("drone_gas"));
        add("wait for sleep", () -> true, () -> wait = 80);
        add("photograph the sleeping dinosaur", () -> true, () -> {
            photograph("drone_asleep");
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                facility.data().dinosaurs().stream().filter(record -> record.name().equals("Rexy")).map(DinosaurRecord::id).toList().forEach(id -> {
                    facility.liveDinosaurs().find(id).ifPresent(Entity::discard);
                    facility.unregister(id);
                });
                facility.areaByName("Valley").ifPresent(area -> facility.removeArea(area.id()));
                player.serverLevel().getEntitiesOfClass(DroneEntity.class, player.getBoundingBox().inflate(200)).forEach(DroneEntity::discard);
            });
        });
    }

    /** A corridor end with a security door, a dinosaur gate, and an elevator on its way. */
    private static void photographInfrastructure() {
        add("build doors", () -> true, () -> {
            minecraft().options.fov().set(60);
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                studio = home.offset(0, 0, -800);
                BlockPos at = studio;
                fill(level, at.offset(-7, -1, -1), at.offset(7, -1, 9), "facility_floor");
                fill(level, at.offset(-5, -1, 1), at.offset(5, -1, 5), "hazard_floor");
                fill(level, at.offset(-4, -1, 2), at.offset(4, -1, 4), "facility_floor");
                fill(level, at.offset(-7, 0, 0), at.offset(7, 5, 0), "wall_panel");
                fill(level, at.offset(-7, 1, 0), at.offset(7, 1, 0), "banded_wall_panel");
                fill(level, at.offset(-7, 0, 1), at.offset(-7, 5, 9), "wall_panel");
                fill(level, at.offset(-7, 1, 1), at.offset(-7, 1, 9), "banded_wall_panel");
                fill(level, at.offset(-7, 6, 0), at.offset(7, 6, 9), "facility_floor");
                fill(level, at.offset(-3, 6, 3), at.offset(3, 6, 4), "ceiling_light");
                fill(level, at.offset(-5, 3, 0), at.offset(-4, 3, 0), "wall_vent");
                build(level, at.offset(-2, 0, 0), at.offset(1, 3, 0), "security_door");
                device(level, at.offset(3, 1, 1), "control_panel");
                device(level, at.offset(-4, 1, 1), "emergency_button");
                device(level, at.offset(3, 4, 1), "warning_light");
                BlockPos gate = at.offset(40, 0, 0);
                fill(level, gate.offset(-10, 0, 0), gate.offset(10, 9, 0), "wall_panel");
                fill(level, gate.offset(-10, 3, 0), gate.offset(10, 3, 0), "banded_wall_panel");
                build(level, gate.offset(-5, 0, 0), gate.offset(4, 6, 0), "containment_gate");
                BlockPos fence = at.offset(130, 0, 0);
                fill(level, fence.offset(-9, -1, -4), fence.offset(9, -1, 9), "facility_floor");
                build(level, fence.offset(-5, 0, 0), fence.offset(4, 3, 0), "security_barrier");
                for (int i = 0; i < 2; i++) {
                    level.setBlockAndUpdate(fence.offset(-3 + 3 * i, 0, 4), block("storage_bay").defaultBlockState()
                            .setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH).setValue(StorageBayBlock.STORED, i == 0 ? 0 : 3));
                }
                BlockPos lift = at.offset(80, 0, 0);
                fill(level, lift.offset(-1, 0, -1), lift.offset(1, 0, 1), "elevator_platform");
                fill(level, lift.offset(-1, 1, -1), lift.offset(1, 3, -1), "wall_panel");
                fill(level, lift.offset(-1, 1, -1), lift.offset(-1, 3, 1), "banded_wall_panel");
                fill(level, lift.offset(-1, 4, -1), lift.offset(1, 4, 1), "ceiling_light");
                fill(level, lift.offset(3, 0, 0), lift.offset(3, 0, 0), "floor_marker");
                fill(level, lift.offset(3, 12, 0), lift.offset(3, 12, 0), "floor_marker");
                BuilderToolItem.connect(FacilityEvents.facility(), level, lift.offset(-1, 0, -1), lift.offset(1, 4, 1));
                device(level, lift.offset(0, 2, 0), "control_panel");
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(level, at.getX() + 0.5, at.getY() + 0.4, at.getZ() + 7.5, 180, 0);
            });
            minecraft().options.hideGui = true;
            wait = 80;
        });
        add("photograph the closed door", () -> true, () -> photograph("door_closed"));
        for (String which : new String[]{"half", "open"}) {
            add("open the door " + which, () -> true, () -> {
                onServer(player -> doorMode(player, DoorMode.OPEN));
                wait = which.equals("half") ? 21 : 40;
            });
            add("photograph door " + which, () -> true, () -> photograph("door_" + which));
        }
        add("lock down", () -> true, () -> {
            onServer(player -> {
                doorMode(player, DoorMode.LOCKED);
                FacilityEvents.facility().setLockdown(true, "Tour");
            });
            wait = 60;
        });
        add("photograph the lockdown", () -> true, () -> {
            photograph("door_lockdown");
            onServer(player -> {
                FacilityEvents.facility().setLockdown(false, "Tour");
                player.teleportTo(player.serverLevel(), studio.getX() + 40.5, studio.getY() + 1.5, studio.getZ() + 13, 180, 2);
            });
            wait = 80;
        });
        add("photograph the closed gate", () -> true, () -> {
            photograph("gate_closed");
            onServer(player -> doorMode(player, DoorMode.OPEN));
            wait = 40;
        });
        add("photograph the opening gate", () -> true, () -> {
            photograph("gate_half");
            onServer(player -> player.teleportTo(player.serverLevel(), studio.getX() + 86.5, studio.getY() + 5, studio.getZ() + 6.5, 135, 12));
            wait = 80;
        });
        for (boolean up : new boolean[]{false, true}) {
            add("go to the barrier", () -> true, () -> {
                onServer(player -> {
                    FacilityEvents.facility().setLockdown(up, "Tour");
                    player.teleportTo(player.serverLevel(), studio.getX() + 134.5, studio.getY() + 1.6, studio.getZ() + 11.5, 157, 10);
                });
                wait = 100;
            });
            add("photograph the barrier", () -> true, () -> photograph(up ? "barrier_up" : "barrier_down"));
        }
        add("send drones", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                BlockPos at = studio.offset(190, 0, 0);
                for (int i = 0; i < 8; i++) {
                    level.addFreshEntity(robot(ModEntities.DRONE, level, at.offset(-12 + 3 * i, 1, 6), 180));
                }
                for (int i = 0; i < 2; i++) {
                    Mob raptor = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "velociraptor")).create(level);
                    raptor.moveTo(at.getX() + 3 + 4 * i, at.getY(), at.getZ() - 4 - 2 * i, 20, 0);
                    raptor.yBodyRot = raptor.yHeadRot = 20;
                    raptor.setNoAi(true);
                    raptor.setPersistenceRequired();
                    level.addFreshEntity(raptor);
                }
                player.teleportTo(level, at.getX() + 0.5, at.getY() + 3, at.getZ() + 17.5, 180, 8);
            });
            wait = 60;
        });
        add("raise a wall", () -> true, () -> {
            onServer(player -> {
                Vec3 at = Vec3.atBottomCenterOf(studio.offset(190, 0, 0));
                FacilityEvents.facility().fences().raise(player.serverLevel(), List.of(at.add(-14, 0, 6), at.add(-6, 0, 0), at.add(8, 0, 0), at.add(16, 0, 7)), List.of(), at);
            });
            wait = 60;
        });
        add("photograph the wall of drones", () -> FacilityEvents.facility().fences().links(minecraft().getSingleplayerServer().overworld()) == 7, () -> {
            photograph("drone_wall");
            onServer(player -> player.serverLevel().setDayTime(17000));
            wait = 60;
        });
        add("photograph it at night", () -> true, () -> {
            photograph("drone_wall_night");
            onServer(player -> player.serverLevel().setDayTime(3000));
        });
        add("go back to the elevator", () -> true, () -> {
            onServer(player -> {
                FacilityEvents.facility().setLockdown(false, "Tour");
                player.teleportTo(player.serverLevel(), studio.getX() + 86.5, studio.getY() + 5, studio.getZ() + 6.5, 135, 12);
            });
            wait = 80;
        });
        add("send the elevator", () -> true, () -> {
            photograph("elevator_waiting");
            onServer(player -> {
                Mob cow = EntityType.COW.create(player.serverLevel());
                cow.moveTo(studio.getX() + 80.5, studio.getY() + 1, studio.getZ() + 0.8, -30, 0);
                player.serverLevel().addFreshEntity(cow);
                FacilityEvents.facility().elevators().all().forEach(e -> FacilityEvents.facility().elevators().call(e.id(), studio.getY() + 12));
            });
            wait = 50;
        });
        add("photograph the moving elevator", () -> !minecraft().level.getEntitiesOfClass(ElevatorCarEntity.class, new AABB(studio).move(80, 0, 0).inflate(20)).isEmpty(), () -> {
            photograph("elevator_moving");
            wait = 120;
        });
        add("get in", () -> FacilityEvents.facility().elevators().all().stream().allMatch(e -> e.moving().isEmpty()), () -> {
            onServer(player -> {
                player.setGameMode(GameType.SURVIVAL);
                player.teleportTo(player.serverLevel(), studio.getX() + 80.9, studio.getY() + 13, studio.getZ() + 0.9, 135, 5);
            });
            wait = 40;
        });
        add("open the floor selection", () -> true, () -> {
            minecraft().options.hideGui = false;
            onServer(player -> FacilityEvents.facility().elevators().all().forEach(e -> FacilityEvents.facility().elevators().offer(player, e)));
            wait = 10;
        });
        add("choose the lower floor", () -> minecraft().screen instanceof FloorScreen, () -> {
            photograph("elevator_floors");
            minecraft().setScreen(null);
            onServer(player -> FacilityEvents.facility().elevators().all().forEach(e -> FacilityEvents.facility().elevators().call(e.id(), studio.getY())));
        });
        for (int i = 0; i < 2; i++) {
            double below = studioHeight(i);
            String frame = "elevator_riding_" + i;
            add("photograph " + frame, () -> minecraft().player.getY() < studio.getY() + below, () -> photograph(frame));
        }
        add("check the ride", () -> FacilityEvents.facility().elevators().all().stream().allMatch(e -> e.moving().isEmpty() && e.y() == studio.getY()), () -> wait = 20);
        add("still standing in the car", () -> Math.abs(minecraft().player.getY() - studio.getY() - 1) < 0.01, () -> {
            String ride = "player %.3f off the floor, %.3f blocks in one tick, animal %.3f off the floor".formatted(worstGap, worstStep, worstCowGap);
            MantahCorp.LOGGER.info("Elevator ride: {}", ride);
            if (worstGap > 0.05 || worstStep > 0.22 || worstCowGap > 0.05) {
                throw new IllegalStateException("The ride was not smooth: " + ride);
            }
            if (minecraft().player.getHealth() < minecraft().player.getMaxHealth()) {
                throw new IllegalStateException("The elevator hurt its passenger");
            }
            onServer(player -> player.setGameMode(GameType.CREATIVE));
        });
    }

    /** How far feet and floor drift apart, and the largest step in one tick, as the client shows them. */
    private static double worstGap;
    private static double worstStep;
    private static double worstCowGap;

    private static void measureRide() {
        if (minecraft().level == null || minecraft().player == null) {
            return;
        }
        for (Entity entity : minecraft().level.entitiesForRendering()) {
            if (entity instanceof ElevatorCarEntity car) {
                double floor = car.getY() + 1;
                if (car.cabin().inflate(0, 0.5, 0).contains(minecraft().player.position())) {
                    worstGap = Math.max(worstGap, Math.abs(minecraft().player.getY() - floor));
                    worstStep = Math.max(worstStep, Math.abs(minecraft().player.getY() - minecraft().player.yo));
                }
                for (Mob mob : minecraft().level.getEntitiesOfClass(Mob.class, car.cabin().inflate(0, 1, 0))) {
                    double gap = Math.abs(mob.getY() - floor);
                    worstCowGap = Math.max(worstCowGap, gap);
                }
            }
        }
    }

    /** The truck alone, driven by hand, and fetching a sleeping tyrannosaur. */
    private static void photographTransporter() {
        add("park the truck", () -> true, () -> {
            minecraft().options.fov().set(50);
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                studio = home.offset(0, 0, -1000);
                TransporterEntity truck = ModEntities.TRANSPORTER.get().create(level);
                truck.moveTo(studio.getX() + 0.5, studio.getY(), studio.getZ() + 0.5, 50, 0);
                level.addFreshEntity(truck);
                level.setBlockAndUpdate(studio.offset(-12, 0, -4), ModBlocks.TRANSPORTER_STATION.get().defaultBlockState()
                        .setValue(ChargingStationBlock.FACING, Direction.SOUTH));
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(level, studio.getX() - 1, studio.getY() + 3, studio.getZ() + 12, 180, 14);
            });
            minecraft().options.hideGui = true;
            wait = 80;
        });
        add("photograph the truck", () -> true, () -> {
            photograph("truck_parked");
            onServer(player -> {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                trucks(player).forEach(player::startRiding);
            });
            wait = 20;
        });
        add("drive", () -> minecraft().player.getVehicle() instanceof TransporterEntity, () -> {
            minecraft().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            minecraft().options.keyUp.setDown(true);
            minecraft().options.keyLeft.setDown(true);
            wait = 40;
        });
        add("photograph driving", () -> true, () -> {
            photograph("truck_driving");
            minecraft().options.keyLeft.setDown(false);
            wait = 20;
        });
        add("stop", () -> true, () -> {
            minecraft().options.keyUp.setDown(false);
            minecraft().options.setCameraType(CameraType.FIRST_PERSON);
            double driven = minecraft().player.position().distanceTo(Vec3.atBottomCenterOf(studio));
            if (driven < 4) {
                throw new IllegalStateException("The truck only moved %.1f blocks".formatted(driven));
            }
            onServer(player -> {
                player.stopRiding();
                ServerLevel level = player.serverLevel();
                Facility facility = FacilityEvents.facility();
                BlockPos at = studio.offset(60, 0, 0);
                trucks(player).forEach(truck -> {
                    truck.moveTo(at.getX() + 14.5, at.getY(), at.getZ() + 0.5, 90, 0);
                });
                ContainmentArea ward = ContainmentArea.between(UUID.randomUUID(), "Ward", level.dimension().location().toString(),
                        at.getX() - 50, at.getY() - 3, at.getZ() - 12, at.getX() - 26, at.getY() + 20, at.getZ() + 12);
                facility.addArea(ward);
                Mob rex = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "tyrannosaurus")).create(level);
                rex.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 90, 0);
                level.addFreshEntity(rex);
                facility.gateway().tranquilize(rex, 1200);
                facility.register(rex, "Patient").orElseThrow();
                facility.assign(rex.getUUID(), Optional.of(ward.id()));
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(level, at.getX() + 3, at.getY() + 5, at.getZ() + 14, 180, 18);
            });
            wait = 20;
        });
        add("wait for the winch", () -> minecraft().level.getEntitiesOfClass(TransporterEntity.class, minecraft().player.getBoundingBox().inflate(30)).stream()
                .anyMatch(truck -> !truck.getPassengers().isEmpty()), () -> wait = 10);
        add("photograph the load", () -> true, () -> {
            photograph("truck_loaded");
            onServer(player -> trucks(player).forEach(truck -> player.teleportTo(player.serverLevel(), truck.getX() - 9, truck.getY() + 3, truck.getZ() + 10, -138, 12)));
            wait = 12;
        });
        add("photograph the transport", () -> true, () -> photograph("truck_transport"));
        add("wait for the ward", () -> FacilityEvents.facility().security().incidents().stream().noneMatch(Incident::quiet), () -> {
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                facility.data().dinosaurs().stream().filter(record -> record.name().equals("Patient")).map(DinosaurRecord::id).toList().forEach(id -> {
                    boolean home = facility.isAtHome(id, facility.liveDinosaurs().find(id).orElseThrow().position());
                    if (!home) {
                        throw new IllegalStateException("The patient did not get home");
                    }
                    facility.liveDinosaurs().find(id).ifPresent(Entity::discard);
                    facility.unregister(id);
                });
                facility.areaByName("Ward").ifPresent(area -> facility.removeArea(area.id()));
            });
        });
    }

    /**
     * A clinic: a hall with a bay between two platforms. A triceratops is found hurt outside, examined, put to
     * sleep, driven into the bay, treated and brought home. Nobody helps.
     */
    private static void photographMedical() {
        add("build the clinic", () -> true, () -> {
            minecraft().options.fov().set(60);
            minecraft().options.hideGui = true;
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                studio = home.offset(0, 0, -1300);
                player.teleportTo(level, studio.getX() + 0.5, studio.getY() + 6, studio.getZ() + 0.5, 0, 20);
            });
            wait = 60;
        });
        add("furnish the clinic", () -> true, () -> {
            onServer(ScreenshotTour::clinic);
            wait = 60;
            stand(-1.5, 4.2, -11, 6, 14);
        });
        add("photograph the empty bay", () -> true, () -> {
            photograph("medical_bay_empty");
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                Facility facility = FacilityEvents.facility();
                ContainmentArea pen = ContainmentArea.between(UUID.randomUUID(), "East Paddock", level.dimension().location().toString(),
                        studio.getX() - 14, studio.getY() - 3, studio.getZ() - 62, studio.getX() + 14, studio.getY() + 20, studio.getZ() - 40);
                facility.addArea(pen);
                dinosaur(facility, level, "triceratops", "Trixie", studio.offset(0, 0, -50), pen);
                level.addFreshEntity(robot(ModEntities.BRAD, level, studio.offset(-6, 0, -34), 180));
                level.addFreshEntity(robot(ModEntities.BRAD_X, level, studio.offset(9, 0, -34), 180));
                TransporterEntity truck = ModEntities.TRANSPORTER.get().create(level);
                truck.moveTo(studio.getX() + 12.5, studio.getY(), studio.getZ() - 24.5, 90, 0);
                level.addFreshEntity(truck);
                patient().setHealth(patient().getMaxHealth() * 0.4F);
            });
            stand(-7, 0.6, -44, -128, 2);
        });
        add("wait for the examination", () -> minecraft().level.getEntitiesOfClass(BradEntity.class, minecraft().player.getBoundingBox().inflate(40)).stream()
                .anyMatch(brad -> brad.scanned() != null), () -> wait = 25);
        add("photograph the examination", () -> true, () -> {
            photograph("medical_exam");
            stand(-6, 3.6, -13, -24, 12);
        });
        add("wait for the truck", () -> onDeck() != null && onDeck().getZ() > studio.getZ() - 10, () -> { });
        add("photograph the arrival", () -> true, () -> {
            photograph("medical_arrival");
            stand(-7.5, 4.6, -5, -50, 20);
        });
        add("wait for the treatment", () -> care() == MedicalCase.Stage.TREATMENT, () -> wait = 80);
        for (String[] view : new String[][]{{"treatment", "-7.5", "4.6", "-5", "-50", "20"}, {"treatment_front", "0", "3.8", "-10", "0", "12"},
                {"treatment_close", "3.4", "3.4", "-2.5", "28", "18"}, {"monitor", "0", "4.9", "2.2", "0", "0"}, {"treatment_above", "7.5", "6.4", "7", "140", "32"}}) {
            add("stand at " + view[0], () -> true, () -> {
                stand(Double.parseDouble(view[1]), Double.parseDouble(view[2]), Double.parseDouble(view[3]), Float.parseFloat(view[4]), Float.parseFloat(view[5]));
                wait = 25;
            });
            add("photograph " + view[0], () -> true, () -> {
                photograph("medical_" + view[0]);
                MantahCorp.LOGGER.info("Screenshot tour: {} fps in the clinic", minecraft().getFps());
            });
        }
        add("take the scanner", () -> true, () -> {
            onServer(player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.VETERINARY_SCANNER.toStack());
                player.setItemInHand(InteractionHand.OFF_HAND, ModItems.MEDICINE_INJECTOR.toStack());
            });
            minecraft().options.hideGui = false;
            stand(-4.5, 1.1, -1, -75, 2);
            wait = 25;
        });
        add("photograph the scanner", () -> true, () -> {
            photograph("medical_scanner");
            minecraft().gameMode.useItem(minecraft().player, InteractionHand.MAIN_HAND);
            minecraft().options.keyUse.setDown(true);
            wait = 14;
        });
        add("photograph scanning", () -> true, () -> photograph("medical_scanning"));
        for (View view : VIEWS) {
            add("scan result at " + view.name, () -> minecraft().screen instanceof ScanScreen, () -> {
                minecraft().options.keyUse.setDown(false);
                minecraft().options.guiScale().set(view.guiScale);
                minecraft().getWindow().setWindowed(view.width, view.height);
                wait = 10;
            });
            add("apply scale", () -> true, () -> {
                minecraft().resizeDisplay();
                wait = 5;
            });
            add("photograph the result", () -> true, () -> photograph("medical_scan_" + view.name));
        }
        add("close the result", () -> true, () -> {
            minecraft().setScreen(null);
            minecraft().getWindow().setWindowed(1280, 720);
            minecraft().options.guiScale().set(2);
            onServer(player -> player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
            wait = 10;
        });
        add("apply scale", () -> true, () -> minecraft().resizeDisplay());
        add("wait until it is home", () -> care() == null, () -> {
            stand(8, 1.5, -44, 125, 6);
            minecraft().options.hideGui = true;
            wait = 40;
        });
        add("photograph it at home", () -> true, () -> {
            photograph("medical_home");
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                if (!facility.isAtHome(patient().getUUID(), patient().position()) || patient().getHealth() < patient().getMaxHealth() * 0.9F) {
                    throw new IllegalStateException("Trixie is not home and well");
                }
                UUID id = patient().getUUID();
                patient().discard();
                facility.unregister(id);
                facility.areaByName("East Paddock").ifPresent(area -> facility.removeArea(area.id()));
                player.serverLevel().getEntitiesOfClass(SecurityRobot.class, player.getBoundingBox().inflate(90)).forEach(Entity::discard);
                // Something for the tablet: hurt, but under the orders of its chip.
                facility.data().dinosaurs().stream().filter(record -> record.name().equals("Harriet")).findFirst()
                        .flatMap(record -> facility.liveDinosaurs().find(record.id())).ifPresent(harriet -> ((Mob) harriet).setHealth(((Mob) harriet).getMaxHealth() * 0.55F));
            });
        });
    }

    /** On the server. */
    /** A harbour: the plane comes in, lands, unloads and leaves, and behind it a paddock is fed. */
    private static void photographSupplies() {
        add("find the harbour", () -> true, () -> {
            minecraft().options.fov().set(60);
            minecraft().options.hideGui = true;
            onServer(player -> {
                studio = home.offset(0, 0, -1700);
                player.teleportTo(player.serverLevel(), studio.getX() + 0.5, studio.getY() + 6, studio.getZ() + 0.5, 0, 20);
            });
            wait = 80;
        });
        add("build the harbour", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                Facility facility = FacilityEvents.facility();
                BlockPos.betweenClosed(studio.offset(-14, -1, -2), studio.offset(70, -1, 24)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState()));
                fill(level, studio.offset(-14, -1, 6), studio.offset(-4, -1, 16), "facility_floor");
                level.setBlockAndUpdate(studio.offset(-5, 0, 8), block("landing_beacon").defaultBlockState());
                device(level, studio.offset(-9, 0, 8), "supply_depot");
                device(level, studio.offset(-10, 0, 8), "supply_depot");
                level.setBlockAndUpdate(studio.offset(-22, 0, 10), block("feeding_station").defaultBlockState());
                level.setBlockAndUpdate(studio.offset(-22, 0, 12), block("water_trough").defaultBlockState());
                ContainmentArea pen = ContainmentArea.between(UUID.randomUUID(), "Harbour Paddock", level.dimension().location().toString(),
                        studio.getX() - 34, studio.getY() - 2, studio.getZ() + 2, studio.getX() - 18, studio.getY() + 12, studio.getZ() + 20);
                facility.addArea(pen);
                dinosaur(facility, level, "triceratops", "Rosie", studio.offset(-26, 0, 11), pen);
                BradEntity brad = new BradEntity(ModEntities.BRAD.get(), level);
                brad.moveTo(studio.getX() - 12, studio.getY(), studio.getZ() + 12, 90, 0);
                level.addFreshEntity(brad);
            });
            wait = 40;
            stand(-12, 5, 26, 215, 12);
        });
        add("photograph the harbour", () -> true, () -> {
            photograph("supply_harbour");
            onServer(player -> MantahCorp.LOGGER.info("Supply plane: {}", FacilityEvents.facility().flights().call(player)));
            wait = 20;
        });
        for (int i = 0; i < 3; i++) {
            int out = 80 - 30 * i;
            String name = "supply_plane_" + new String[]{"air", "low", "water"}[i];
            add("wait for " + name, () -> plane() != null && plane().getX() < studio.getX() + out && plane().getX() > studio.getX() - 20, () -> photograph(name));
        }
        add("wait for the plane to stop", () -> plane() != null && plane().phase() == SeaplaneEntity.Phase.UNLOADING, () -> {
            onServer(player -> {
                SeaplaneEntity plane = FacilityEvents.facility().flights().plane().orElseThrow();
                player.teleportTo(player.serverLevel(), plane.getX() - 9, plane.getY() + 2.5, plane.getZ() + 9, 225, 14);
            });
            wait = 50;
        });
        add("photograph the plane from ahead", () -> true, () -> {
            photograph("supply_plane_unloading");
            onServer(player -> {
                SeaplaneEntity plane = FacilityEvents.facility().flights().plane().orElseThrow();
                player.teleportTo(player.serverLevel(), plane.getX() + 7, plane.getY() + 3.5, plane.getZ() - 10, 35, 16);
            });
            wait = 30;
        });
        add("photograph the plane from behind", () -> true, () -> {
            photograph("supply_plane_back");
            stand(-12, 6, 24, 225, 14);
        });
        add("wait for it to leave", () -> plane() != null && plane().phase() == SeaplaneEntity.Phase.LEAVING && !plane().isAfloat(), () -> {
            photograph("supply_plane_leaving");
            stand(-16, 2.6, 5, 60, 18);
            wait = 100;
        });
        add("wait for the feed", () -> minecraft().level.getBlockState(studio.offset(-22, 0, 10)).getOptionalValue(SupplyBlock.FILL).orElse(0) > 0, () -> photograph("supply_feeding"));
    }

    /** A paddock with a behavior post, and three dinosaurs that play, one after the other. */
    private static void photographBehavior() {
        add("find the paddock with the post", () -> true, () -> {
            minecraft().options.fov().set(60);
            minecraft().options.hideGui = true;
            onServer(player -> {
                studio = home.offset(0, 0, -3400);
                player.serverLevel().setDayTime(6000);
                player.teleportTo(player.serverLevel(), studio.getX() + 0.5, studio.getY() + 6, studio.getZ() + 0.5, 0, 20);
            });
            wait = 80;
        });
        UUID[] players = new UUID[3];
        add("build the paddock with the post", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                Facility facility = FacilityEvents.facility();
                ContainmentArea pen = ContainmentArea.between(UUID.randomUUID(), "Behavior Paddock", level.dimension().location().toString(),
                        studio.getX() - 16, studio.getY() - 2, studio.getZ() - 16, studio.getX() + 16, studio.getY() + 12, studio.getZ() + 16);
                facility.addArea(pen);
                level.setBlockAndUpdate(studio, block("behavior_post").defaultBlockState());
                dinosaur(facility, level, "triceratops", "Daisy", studio.offset(-6, 0, 4), pen);
                dinosaur(facility, level, "velociraptor", "Ziggy", studio.offset(7, 0, 5), pen);
                facility.data().dinosaurs().stream().filter(d -> d.name().equals("Daisy") || d.name().equals("Ziggy")).forEach(d -> {
                    players[d.name().equals("Daisy") ? 0 : 1] = d.id();
                    facility.liveDinosaurs().find(d.id()).ifPresent(entity -> ((Mob) entity).setNoAi(false));
                });
            });
            stand(4, 2.2, -5, 40, 14);
            wait = 60;
        });
        add("start to play", () -> players[0] != null && players[1] != null, () -> {
            photograph("behavior_post");
            onServer(player -> {
                for (int i = 0; i < 2; i++) {
                    MantahCorp.LOGGER.info("Play: {}", FacilityEvents.facility().behavior().play(players[i]));
                }
            });
            stand(0, 5, -11, 0, 24);
            wait = 60;
        });
        add("photograph the game", () -> true, () -> {
            photograph("behavior_game");
            wait = 70;
        });
        add("photograph the game again", () -> true, () -> {
            photograph("behavior_game_2");
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                facility.liveDinosaurs().find(players[1]).ifPresent(entity -> facility.collars().putOn(entity, true));
                facility.tablets().collar(player, players[1]);
            });
            wait = 20;
        });
        add("photograph the settings of a collar", () -> minecraft().screen instanceof CollarScreen, () -> {
            photograph("collar_settings");
            minecraft().setScreen(null);
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                facility.areaByName("Behavior Paddock").ifPresent(area -> facility.removeArea(area.id()));
                facility.domes().build(player.serverLevel(), studio.offset(0, 0, 70), "Aviary", new DomeShape(20, 28), Direction.NORTH, DomeEntrances.BOTH, false, false, true);
            });
            stand(30, 14, 18, 30, 8);
            wait = 60;
        });
        boolean[] built = new boolean[1];
        add("wait for the aviary", () -> {
            onServer(player -> built[0] = FacilityEvents.facility().domes().byName("Aviary").filter(dome -> dome.stage() == DomeRecord.Stage.READY).isPresent());
            return built[0];
        }, () -> {
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                ServerLevel level = player.serverLevel();
                ContainmentArea area = facility.areaByName("Aviary").orElseThrow();
                for (int i = 0; i < 3; i++) {
                    dinosaur(facility, level, "pteranodon", "Flyer " + i, studio.offset(-6 + 6 * i, 0, 66 + 3 * i), area);
                }
                facility.data().dinosaurs().stream().filter(d -> d.name().startsWith("Flyer")).forEach(d -> facility.liveDinosaurs().find(d.id()).ifPresent(entity -> ((Mob) entity).setNoAi(false)));
            });
            wait = 80;
        });
        add("photograph the aviary", () -> true, () -> {
            photograph("aviary_outside");
            stand(0, 2, 82, 180, -20);
            wait = 60;
        });
        add("photograph the aviary from inside", () -> true, () -> {
            photograph("aviary_inside");
            onServer(player -> {
                // Later parts of the tour look for the only dome there is.
                Facility facility = FacilityEvents.facility();
                facility.data().dinosaurs().stream().filter(d -> d.name().startsWith("Flyer")).map(DinosaurRecord::id).toList().forEach(facility::unregister);
                facility.domes().byName("Aviary").ifPresent(dome -> facility.domes().forget(dome.id()));
            });
            minecraft().options.fov().set(70);
        });
    }

    /** All cars in a row, from both sides and from inside. Then the player drives one, and is driven. */
    private static void photographVehicles() {
        VehicleModel[] models = VehicleModel.values();
        add("find the car park", () -> true, () -> {
            minecraft().options.fov().set(50);
            minecraft().options.hideGui = true;
            onServer(player -> {
                studio = home.offset(0, 0, -3000);
                player.teleportTo(player.serverLevel(), studio.getX() + 0.5, studio.getY() + 6, studio.getZ() + 0.5, 0, 20);
            });
            wait = 80;
        });
        add("park the cars", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                level.setDayTime(6000);
                fill(level, studio.offset(-6, -1, -6), studio.offset(models.length * 12, -1, 6), "facility_floor");
                BlockPos.betweenClosed(studio.offset(68, -1, -6), studio.offset(models.length * 12 + 40, -1, 120)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.SNOW_BLOCK.defaultBlockState()));
                for (int i = 0; i < models.length; i++) {
                    level.addFreshEntity(car(level, models[i], studio.offset(i * 12, 0, 0), 0));
                }
            });
            wait = 60;
        });
        for (int i = 0; i < models.length; i++) {
            int x = i * 12;
            String name = "car_" + models[i].id();
            add("stand before " + name, () -> true, () -> {
                stand(x - 4.6, 1.2, 5.6, -140, 12);
                wait = 25;
            });
            add("photograph " + name, () -> true, () -> photograph(name));
            add("stand behind " + name, () -> true, () -> {
                stand(x + 5, 1.8, -6, 40, 8);
                wait = 15;
            });
            add("photograph the back of " + name, () -> true, () -> photograph(name + "_back"));
        }
        drive(VehicleModel.MONARCH, 36, "drive");
        drive(VehicleModel.SNOWMOBILE, 84, "sled");
        BlockPos[] target = new BlockPos[1];
        List<UUID> convoy = new ArrayList<>();
        add("be driven", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                level.setDayTime(18000);
                VehicleEntity car = car(level, VehicleModel.MONARCH_ELECTRIC, studio.offset(20, 0, 14), 0);
                level.addFreshEntity(car);
                player.startRiding(car, true);
                FacilityEvents.facility().chauffeur().seen(car);
            });
            wait = 40;
        });
        add("open the tablet in the car", () -> own() != null, () -> {
            minecraft().options.hideGui = false;
            minecraft().setScreen(new TabletScreen(TabletSection.VEHICLES));
            wait = 20;
        });
        add("choose where to go", () -> tablet() != null && tablet().isLoaded(), () -> {
            photograph("car_tablet");
            press("tablet.mantahcorp.action.vehicle_drive");
            wait = 20;
        });
        add("click on the map", () -> tablet() != null && tablet().isLoaded() && tablet().section() == TabletSection.MAP, () -> {
            photograph("car_tablet_map");
            TabletLayout.Rect map = TabletLayout.compute(tablet().width, tablet().height, 2).map();
            double x = map.x() + map.width() * 0.5;
            double y = map.y() + map.height() * 0.5;
            // First somebody drags the map. That must not choose anything.
            tablet().mouseClicked(x, y, 0);
            for (int i = 0; i < 10; i++) {
                tablet().mouseDragged(x, y - 3 * i, 0, 0, -3);
            }
            tablet().mouseReleased(x, y - 30, 0);
            photograph("car_tablet_dragged");
            tablet().mouseClicked(map.x() + map.width() * 0.35, map.bottom() - 30, 0);
            tablet().mouseReleased(map.x() + map.width() * 0.35, map.bottom() - 30, 0);
            tablet().mouseClicked(map.x() + map.width() * 0.6, map.bottom() - 30, 1);
            tablet().mouseReleased(map.x() + map.width() * 0.6, map.bottom() - 30, 1);
            wait = 5;
        });
        add("press drive there", () -> tablet() != null, () -> {
            photograph("car_tablet_chosen");
            press("tablet.mantahcorp.map.go");
            wait = 10;
        });
        add("see it start", () -> own() != null && own().goal().isPresent(), () -> {
            if (minecraft().screen != null) {
                throw new IllegalStateException("The tablet is still open");
            }
            target[0] = own().goal().get();
            MantahCorp.LOGGER.info("From {} to {}", own().position(), target[0]);
            wait = 30;
        });
        add("photograph being driven", () -> own() != null && own().shownSpeed() > 0.2, () -> {
            minecraft().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            wait = 5;
        });
        add("photograph the headlights", () -> true, () -> {
            photograph("car_by_itself_night");
            minecraft().options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            wait = 4;
        });
        add("photograph the front at night", () -> true, () -> photograph("car_by_itself_front"));
        add("wait to arrive", () -> own() != null && own().goal().isEmpty(), () -> {
            double away = Math.hypot(own().getX() - target[0].getX(), own().getZ() - target[0].getZ()) + Math.abs(Mth.wrapDegrees(own().getYRot() - 270));
            if (away > 8) {
                throw new IllegalStateException("The car stopped " + away + " blocks away");
            }
            minecraft().options.setCameraType(CameraType.FIRST_PERSON);
            minecraft().options.fov().set(70);
            onServer(player -> {
                player.serverLevel().setDayTime(6000);
            });
            wait = 20;
        });
        add("put a convoy together", () -> true, () -> {
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                ServerLevel level = player.serverLevel();
                player.stopRiding();
                List<UUID> members = new ArrayList<>();
                VehicleModel[] cars = {VehicleModel.RANGER, VehicleModel.MONARCH, VehicleModel.SOVEREIGN, VehicleModel.TRAIL_RUNNER};
                for (int i = 0; i < cars.length; i++) {
                    VehicleEntity car = car(level, cars[i], studio.offset(-30, 0, 60 - 9 * i), 0);
                    level.addFreshEntity(car);
                    facility.chauffeur().seen(car);
                    members.add(car.getUUID());
                }
                for (int i = 0; i < 4; i++) {
                    SecurityRobot robot = robot(i < 2 ? ModEntities.BRAD : ModEntities.DRONE, level, studio.offset(-26, i < 2 ? 0 : 2, 50 - 6 * i), 0);
                    level.addFreshEntity(robot);
                    members.add(i < 2 ? 2 + i : members.size(), robot.unitId());
                }
                convoy.addAll(members);
            });
            wait = 40;
        });
        add("start the convoy", () -> !convoy.isEmpty(), () -> {
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                facility.convoys().arrange(player.getUUID(), convoy);
                MantahCorp.LOGGER.info("Convoy: {}", facility.convoys().drive(player, studio.getX() + 30, null, studio.getZ() + 100, 270F, false));
            });
            minecraft().options.hideGui = true;
            stand(-14, 9, 74, 120, 24);
            wait = 170;
        });
        add("photograph the convoy", () -> true, () -> {
            photograph("convoy_start");
            for (Entity entity : minecraft().level.entitiesForRendering()) {
                if (entity.getUUID().equals(convoy.get(1))) {
                    // From above, in front of it and to the side, where it will be in a moment.
                    Vec3 ahead = Column.ahead(entity.getYRot());
                    Vec3 at = entity.position().add(ahead.scale(16)).add(ahead.z * 9, 9, -ahead.x * 9);
                    Vec3 look = entity.position().add(ahead.scale(4)).subtract(at);
                    float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90;
                    stand(at.x - studio.getX() - 0.5, 9, at.z - studio.getZ() - 0.5, yaw, 32);
                }
            }
            wait = 12;
        });
        add("photograph it again", () -> true, () -> {
            photograph("convoy_rolling");
            minecraft().options.hideGui = false;
            minecraft().setScreen(new TabletScreen(TabletSection.VEHICLES));
            wait = 20;
        });
        add("open the convoy screen", () -> tablet() != null && tablet().isLoaded(), () -> {
            press("tablet.mantahcorp.action.vehicle_convoy");
            wait = 20;
        });
        add("photograph the convoy screen", () -> minecraft().screen instanceof ConvoyScreen screen && screen.isLoaded(), () -> {
            photograph("convoy_screen");
            minecraft().setScreen(null);
            minecraft().options.hideGui = true;
            stand(12, 9, 86, 0, 30);
            wait = 40;
        });
        boolean[] parked = new boolean[1];
        add("wait for the convoy to park", () -> {
            onServer(player -> parked[0] = FacilityEvents.facility().convoys().state(player.getUUID()).isEmpty());
            return parked[0];
        }, () -> photograph("convoy_parked"));
        add("build corridors in a hill", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                BlockPos hill = studio.offset(20, 0, 130);
                BlockPos.betweenClosed(hill, hill.offset(60, 14, 40)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
                int[][] rooms = {{4, 1, 18, 56, 22}, {10, 1, 6, 14, 17}, {30, 1, 23, 34, 36}, {40, 1, 4, 54, 14}, {46, 1, 15, 48, 17}, // The lower floor,
                        {6, 9, 26, 50, 29}, {20, 9, 8, 32, 25}, {44, 9, 12, 47, 25}}; // and the upper one.
                for (int[] r : rooms) {
                    BlockPos.betweenClosed(hill.offset(r[0], r[1] - 1, r[2]), hill.offset(r[3], r[1] - 1, r[4])).forEach(pos -> level.setBlockAndUpdate(pos, (r[1] == 1 ? Blocks.LIGHT_GRAY_CONCRETE : Blocks.WHITE_CONCRETE).defaultBlockState()));
                    BlockPos.betweenClosed(hill.offset(r[0], r[1], r[2]), hill.offset(r[3], r[1] + 3, r[4])).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
                }
                VehicleEntity car = car(level, VehicleModel.RANGER, hill.offset(22, 1, 20), 90);
                level.addFreshEntity(car);
                FacilityEvents.facility().chauffeur().seen(car);
            });
            stand(50, 1, 150, 90, 0);
            minecraft().options.hideGui = false;
            wait = 60;
        });
        add("open the map underground", () -> true, () -> {
            minecraft().setScreen(new TabletScreen(TabletSection.MAP));
            wait = 30;
        });
        add("photograph the surface", () -> tablet() != null && tablet().isLoaded(), () -> {
            photograph("level_surface");
            press("tablet.mantahcorp.map.me");
            wait = 40;
        });
        add("photograph the lower floor", () -> tablet() != null, () -> {
            photograph("level_lower");
            press("tablet.mantahcorp.map.up");
            press("tablet.mantahcorp.map.up");
            wait = 40;
        });
        add("photograph the upper floor", () -> tablet() != null, () -> {
            photograph("level_upper");
            minecraft().setScreen(null);
        });
    }

    /** With the keys, like everybody does. */
    private static void drive(VehicleModel model, int x, String name) {
        Vec3[] from = new Vec3[1];
        add("get into " + name, () -> true, () -> {
            minecraft().options.hideGui = false;
            minecraft().options.fov().set(70);
            stand(x, 0.2, 3.6, 180, 10);
            onServer(player -> player.serverLevel().getEntitiesOfClass(VehicleEntity.class, new AABB(studio.offset(x, 0, 0)).inflate(3)).forEach(car -> player.startRiding(car, true)));
            wait = 30;
        });
        add("sit in " + name, () -> own() != null && own().model() == model, () -> {
            minecraft().player.setYRot(own().getYRot());
            minecraft().player.setXRot(6);
            wait = 10;
        });
        add("press the pedal of " + name, () -> true, () -> {
            photograph("car_" + name + "_inside");
            from[0] = own().position();
            minecraft().options.keyUp.setDown(true);
            wait = 45;
        });
        add("steer " + name, () -> true, () -> {
            photograph("car_" + name + "_road");
            minecraft().options.keyLeft.setDown(true);
            minecraft().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            wait = 12;
        });
        add("photograph the turn of " + name, () -> true, () -> {
            photograph("car_" + name + "_turn");
            minecraft().options.keyLeft.setDown(false);
            wait = 20;
        });
        add("stop " + name, () -> true, () -> {
            minecraft().options.keyUp.setDown(false);
            double went = own().position().distanceTo(from[0]);
            MantahCorp.LOGGER.info("Drove {} blocks with {}, now at {} blocks per tick", went, name, own().shownSpeed());
            if (went < 25) {
                throw new IllegalStateException(name + " went only " + went + " blocks");
            }
            minecraft().options.keyDown.setDown(true);
            wait = 20;
        });
        add("get out of " + name, () -> true, () -> {
            minecraft().options.keyDown.setDown(false);
            minecraft().options.setCameraType(CameraType.FIRST_PERSON);
            minecraft().options.hideGui = true;
            onServer(player -> {
                if (player.getVehicle() instanceof VehicleEntity car && car.position().distanceTo(from[0]) < 15) {
                    throw new IllegalStateException("The server did not follow " + name);
                }
                player.stopRiding();
            });
            wait = 20;
        });
    }

    /** A large pool with a lagoon, water drones, and real driving with the boat and the submarine. */
    private static void photographSea() {
        add("find the sea", () -> true, () -> {
            minecraft().options.hideGui = true;
            minecraft().options.fov().set(70);
            onServer(player -> {
                studio = home.offset(0, 0, -4300);
                player.serverLevel().setDayTime(6000);
                player.teleportTo(player.serverLevel(), studio.getX() + 0.5, studio.getY() + 24, studio.getZ() + 0.5, 0, 40);
            });
            wait = 80;
        });
        add("fill the sea", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                for (BlockPos pos : BlockPos.betweenClosed(studio.offset(-40, 0, -40), studio.offset(40, 14, 60))) {
                    int x = pos.getX() - studio.getX();
                    int z = pos.getZ() - studio.getZ();
                    int y = pos.getY() - studio.getY();
                    boolean wall = Math.abs(x) == 40 || z == -40 || z == 60;
                    int ground = (int) (2 + 2 * Math.sin(x * 0.21) * Math.cos(z * 0.17));
                    BlockState state = wall ? Blocks.STONE.defaultBlockState() : y < ground ? Blocks.SAND.defaultBlockState() : y <= 13 ? Blocks.WATER.defaultBlockState() : null;
                    if (state != null) {
                        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
                Facility facility = FacilityEvents.facility();
                BlockPos[] ring = {studio.offset(-12, 14, 14), studio.offset(-6, 14, 6), studio.offset(6, 14, 6), studio.offset(12, 14, 14), studio.offset(12, 14, 28), studio.offset(-12, 14, 28)};
                for (int i = 0; i < ring.length; i++) {
                    level.setBlockAndUpdate(ring[i], (i == 1 || i == 2 ? ModBlocks.GATE_BUOY : ModBlocks.SEA_BUOY).get().defaultBlockState());
                }
                for (int i = 0; i < ring.length; i++) {
                    facility.buoys().connect(level, ring[i], ring[(i + 1) % ring.length]);
                }
                level.setBlockAndUpdate(studio.offset(18, 5, 18), ModBlocks.WATER_DRONE_STATION.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
                for (int i = 0; i < 2; i++) {
                    level.addFreshEntity(robot(ModEntities.WATER_DRONE, level, studio.offset(-3 + 6 * i, 8, 0), 180));
                }
                level.addFreshEntity(car(level, VehicleModel.PATROL_BOAT, studio.offset(-20, 13, -30), 0));
                level.addFreshEntity(car(level, VehicleModel.SUBMARINE, studio.offset(20, 11, -30), 0));
                Mob fish = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "mosasaurus")).create(level);
                fish.moveTo(studio.getX(), studio.getY() + 7, studio.getZ() + 18, 180, 0);
                level.addFreshEntity(fish);
                player.getAbilities().flying = true; // Or it sinks.
                player.onUpdateAbilities();
            });
            stand(0, 24, -14, 0, 30);
            wait = 160;
        });
        add("photograph the lagoon", () -> true, () -> {
            photograph("sea_lagoon");
            onServer(player -> player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 6000, 0, true, false)));
            stand(0, 7, -8, 0, 0);
            wait = 40;
        });
        add("photograph the drones under water", () -> true, () -> {
            photograph("sea_drones");
            stand(-3, 8, -2, 0, -10);
            wait = 30;
        });
        add("photograph the wall under water", () -> true, () -> {
            photograph("sea_wall");
            stand(21, 7, 14, 45, 25);
            wait = 30;
        });
        add("photograph the dock", () -> true, () -> {
            photograph("sea_dock");
            minecraft().options.hideGui = false;
            minecraft().setScreen(new TabletScreen(TabletSection.BARRIERS));
            wait = 20;
        });
        add("photograph the gate on the tablet", () -> tablet() != null && tablet().isLoaded(), () -> {
            photograph("sea_tablet");
            minecraft().setScreen(null);
        });
        sail(VehicleModel.PATROL_BOAT, -20, "boat");
        sail(VehicleModel.SUBMARINE, 20, "submarine");
    }

    private static void sail(VehicleModel model, int x, String name) {
        Vec3[] from = new Vec3[1];
        boolean dives = model == VehicleModel.SUBMARINE;
        add("look at the " + name, () -> true, () -> {
            minecraft().options.hideGui = true;
            onServer(player -> {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
            stand(x + (dives ? -5 : 5), dives ? 11.5 : 16, -24, dives ? -138 : 138, dives ? 4 : 20);
            wait = 40;
        });
        add("get into the " + name, () -> true, () -> {
            photograph("sea_" + name);
            onServer(player -> {
                player.removeAllEffects();
                player.serverLevel().getEntitiesOfClass(VehicleEntity.class, new AABB(studio.offset(x, 11, -30)).inflate(6), car -> car.model() == model).forEach(car -> player.startRiding(car, true));
            });
            minecraft().options.hideGui = false;
            wait = 30;
        });
        add("sit in the " + name, () -> own() != null && own().model() == model, () -> {
            minecraft().player.setYRot(own().getYRot());
            minecraft().player.setXRot(dives ? 25 : 5);
            wait = 10;
        });
        add("drive the " + name, () -> true, () -> {
            photograph("sea_" + name + "_inside");
            from[0] = own().position();
            minecraft().options.keyUp.setDown(true);
            wait = 60;
        });
        add("watch the " + name + " from behind", () -> true, () -> {
            photograph("sea_" + name + "_driving");
            minecraft().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            minecraft().options.keyLeft.setDown(true);
            wait = 12;
        });
        add("stop the " + name, () -> true, () -> {
            photograph("sea_" + name + "_turn");
            minecraft().options.keyLeft.setDown(false);
            minecraft().options.keyUp.setDown(false);
            Vec3 went = own().position().subtract(from[0]);
            MantahCorp.LOGGER.info("Sailed {} blocks and {} up with the {}", went.horizontalDistance(), went.y, name);
            if (went.horizontalDistance() < 15 || dives && went.y > -2) {
                throw new IllegalStateException("The " + name + " went " + went);
            }
            from[0] = own().position();
            minecraft().options.keyJump.setDown(dives);
            wait = 60;
        });
        add("get out of the " + name, () -> true, () -> {
            minecraft().options.keyJump.setDown(false);
            double up = own().getY() - from[0].y;
            MantahCorp.LOGGER.info("Then the {} rose by {}", name, up);
            if (dives && up < 2) {
                throw new IllegalStateException("The submarine rose only by " + up);
            }
            photograph("sea_" + name + "_risen");
            minecraft().options.setCameraType(CameraType.FIRST_PERSON);
            onServer(ServerPlayer::stopRiding);
            wait = 20;
        });
    }

    private static VehicleEntity own() {
        return minecraft().player.getVehicle() instanceof VehicleEntity vehicle ? vehicle : null;
    }

    private static VehicleEntity car(ServerLevel level, VehicleModel model, BlockPos at, float yaw) {
        VehicleEntity car = (VehicleEntity) BuiltInRegistries.ENTITY_TYPE.get(MantahCorp.id(model.id())).create(level);
        car.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        return car;
    }

    /** The same corner of a facility with power and in a blackout. */
    private static void photographPower() {
        add("find the power station", () -> true, () -> {
            onServer(player -> {
                studio = home.offset(0, 0, -2100);
                player.teleportTo(player.serverLevel(), studio.getX() + 0.5, studio.getY() + 6, studio.getZ() + 0.5, 0, 20);
            });
            wait = 80;
        });
        add("build the power station", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                Facility facility = FacilityEvents.facility();
                facility.change(FacilitySettings.Setting.POWER, true, "Tour");
                fill(level, studio.offset(-8, -1, 0), studio.offset(10, -1, 10), "facility_floor");
                fill(level, studio.offset(-8, 0, 0), studio.offset(10, 4, 0), "wall_panel");
                monitors(level, studio.offset(5, 1, 1), 5, 3);
                fill(level, studio.offset(-6, 0, 4), studio.offset(3, 0, 4), "power_cable");
                device(level, studio.offset(-7, 0, 4), "power_generator");
                device(level, studio.offset(-5, 0, 3), "power_generator");
                for (int x : new int[]{-7, -5}) {
                    BlockPos at = studio.offset(x, 0, x == -7 ? 4 : 3);
                    ((Container) level.getBlockEntity(at)).setItem(0, new ItemStack(Items.COAL, 40));
                }
                level.setBlockAndUpdate(studio.offset(-2, 0, 3), block("battery_bank").defaultBlockState());
                level.setBlockAndUpdate(studio.offset(-1, 0, 3), block("battery_bank").defaultBlockState());
                level.setBlockAndUpdate(studio.offset(3, 0, 4), block("power_distributor").defaultBlockState());
                fill(level, studio.offset(4, 0, 4), studio.offset(9, 0, 6), "solar_panel");
            });
            stand(0, 2.2, 13, 180, 12);
            wait = 200;
        });
        add("photograph the power station", () -> true, () -> {
            photograph("power_on");
            onServer(player -> FacilityEvents.facility().power().grids().forEach(grid -> FacilityEvents.facility().power().blackout(grid.id(), "Tour")));
            wait = 60;
        });
        add("photograph the blackout", () -> true, () -> {
            photograph("power_blackout");
            // The rest of the tour has no cables.
            onServer(player -> FacilityEvents.facility().change(FacilitySettings.Setting.POWER, true, "Tour"));
            wait = 20;
        });
    }

    /** An analyzer at work, and a B.R.A.D. at the workbench. */
    private static void photographLaboratory() {
        add("find the laboratory", () -> true, () -> {
            onServer(player -> {
                studio = home.offset(0, 0, -2500);
                player.teleportTo(player.serverLevel(), studio.getX() + 0.5, studio.getY() + 6, studio.getZ() + 0.5, 0, 20);
            });
            wait = 80;
        });
        add("build the laboratory", () -> true, () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                fill(level, studio.offset(-8, -1, 0), studio.offset(10, -1, 10), "facility_floor");
                fill(level, studio.offset(-8, 0, 0), studio.offset(10, 4, 0), "wall_panel");
                fill(level, studio.offset(-8, 5, 0), studio.offset(10, 5, 6), "ceiling_light");
                device(level, studio.offset(-5, 0, 1), "sample_analyzer");
                device(level, studio.offset(-3, 0, 1), "sample_analyzer");
                device(level, studio.offset(-1, 0, 1), "research_terminal");
                device(level, studio.offset(5, 0, 2), "robot_workbench");
                Container analyzer = (Container) level.getBlockEntity(studio.offset(-5, 0, 1));
                for (int i = 0; i < 6; i++) {
                    ItemStack tube = new ItemStack(ModItems.BLOOD_SAMPLE.get());
                    tube.set(ModItems.SAMPLE.get(), new Sample("jurassicreborn:" + (i < 3 ? "velociraptor" : "triceratops"), i < 3 ? "Velociraptor" : "Triceratops", "Tour"));
                    analyzer.setItem(i, tube);
                }
                ((Container) level.getBlockEntity(studio.offset(5, 0, 2))).setItem(0, new ItemStack(ModItems.REPAIR_PARTS.get(), 40));
                BradEntity brad = new BradEntity(ModEntities.BRAD.get(), level);
                brad.moveTo(studio.getX() + 5, studio.getY(), studio.getZ() + 8, 180, 0);
                level.addFreshEntity(brad);
                brad.setHealth(10);
                if (FacilityEvents.facility().data().settings().lab().speed() != LabSettings.Speed.FAST) {
                    FacilityEvents.facility().change(FacilitySettings.Setting.RESEARCH_SPEED, true, "Tour");
                }
            });
            stand(-3.5, 0.6, 4, 180, 22);
            wait = 60;
        });
        add("photograph the analyzers", () -> true, () -> {
            photograph("lab_analyzers");
            stand(1, 1.6, 7.5, 215, 18);
        });
        add("wait for the B.R.A.D. at the bench", () -> minecraft().level.getEntitiesOfClass(BradEntity.class, new AABB(studio).inflate(12)).stream().anyMatch(brad -> brad.position().closerThan(studio.offset(5, 0, 2).getCenter(), 2.6)), () -> wait = 40);
        add("photograph the workshop", () -> true, () -> {
            photograph("lab_workshop");
            stand(0.5, 2.4, 11, 180, 12);
            wait = 20;
        });
        add("photograph the laboratory", () -> true, () -> {
            photograph("lab_overview");
            onServer(player -> FacilityEvents.facility().laboratory().start(Project.ANALYSIS, "Tour"));
        });
    }

    private static SeaplaneEntity plane() {
        for (Entity entity : minecraft().level.entitiesForRendering()) {
            if (entity instanceof SeaplaneEntity plane) {
                return plane;
            }
        }
        return null;
    }

    private static Mob patient() {
        Facility facility = FacilityEvents.facility();
        return (Mob) facility.data().dinosaurs().stream().filter(record -> record.name().equals("Trixie")).findFirst()
                .flatMap(record -> facility.liveDinosaurs().find(record.id())).orElseThrow();
    }

    private static MedicalCase.Stage care() {
        Facility facility = FacilityEvents.facility();
        return facility.data().dinosaurs().stream().filter(record -> record.name().equals("Trixie")).findFirst()
                .flatMap(record -> facility.medical().caseOf(record.id())).map(MedicalCase::stage).orElse(null);
    }

    /** The truck with somebody on it, as the client sees it. */
    private static TransporterEntity onDeck() {
        return minecraft().level.getEntitiesOfClass(TransporterEntity.class, minecraft().player.getBoundingBox().inflate(60)).stream()
                .filter(truck -> truck.getPassengers().stream().anyMatch(passenger -> passenger.getBbWidth() > 1.5)).findFirst().orElse(null);
    }

    /** The bay's floor is 5 by 11, from (-2, -5) to (2, 5), open to the north, where the hall has no wall. */
    private static void clinic(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos at = studio.below();
        fill(level, at.offset(-13, 0, -14), at.offset(13, 0, 11), "facility_floor");
        fill(level, at.offset(-3, 0, -13), at.offset(-3, 0, -6), "hazard_floor");
        fill(level, at.offset(3, 0, -13), at.offset(3, 0, -6), "hazard_floor");
        fill(level, at.offset(-2, 0, -5), at.offset(2, 0, 5), "medical_floor");
        fill(level, at.offset(-13, 1, 11), at.offset(13, 9, 11), "wall_panel");
        fill(level, at.offset(-13, 3, 11), at.offset(13, 3, 11), "banded_wall_panel");
        fill(level, at.offset(-13, 1, -14), at.offset(-13, 9, 11), "wall_panel");
        fill(level, at.offset(13, 1, -14), at.offset(13, 9, 11), "wall_panel");
        fill(level, at.offset(-13, 10, -14), at.offset(13, 10, 11), "wall_panel");
        for (int x = -12; x <= 12; x += 3) {
            for (int z = -13; z <= 11; z += 3) {
                level.setBlockAndUpdate(at.offset(x, 10, z), block("ceiling_light").defaultBlockState());
            }
        }
        // Platforms on both sides and at the head, as high as the deck, with stairs and railings.
        fill(level, at.offset(-7, 1, -5), at.offset(-3, 1, 8), "facility_floor");
        fill(level, at.offset(3, 1, -5), at.offset(7, 1, 8), "facility_floor");
        fill(level, at.offset(-2, 1, 6), at.offset(2, 1, 8), "facility_floor");
        for (int side : new int[]{-1, 1}) {
            for (int x = 3; x <= 7; x++) {
                level.setBlockAndUpdate(at.offset(side * x, 1, -6), ModBlocks.SERVICE_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
            }
            for (int z = -5; z <= 8; z++) {
                level.setBlock(at.offset(side * 7, 2, z), ModBlocks.SERVICE_RAILING.get().defaultBlockState().setValue(FenceBlock.NORTH, z > -5).setValue(FenceBlock.SOUTH, z < 8), 2);
            }
            for (int z : new int[]{-2, 3}) {
                level.setBlockAndUpdate(at.offset(side * 4, 2, z), ModBlocks.TREATMENT_ARM.get().defaultBlockState());
            }
            for (int z = 4; z <= 8; z += 2) {
                level.setBlockAndUpdate(at.offset(side * 6, 2, z), block(z == 6 ? "supply_crate_blue" : "supply_crate_red").defaultBlockState());
            }
            level.setBlockAndUpdate(at.offset(side * 6, 3, 6), block(side < 0 ? "supply_crate_red" : "supply_crate_blue").defaultBlockState());
            for (int z = -5; z <= 9; z++) {
                for (int y = 1; y <= 4; y++) {
                    level.setBlock(at.offset(side * 10, y, z), ModBlocks.MEDICAL_CURTAIN.get().defaultBlockState()
                            .setValue(IronBarsBlock.NORTH, z > -5).setValue(IronBarsBlock.SOUTH, z < 9), 2);
                }
            }
        }
        for (int x : new int[]{-5, -4, 4, 5}) {
            level.setBlockAndUpdate(at.offset(x, 2, 8), ModBlocks.MEDICAL_CABINET.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
            ((Container) level.getBlockEntity(at.offset(x, 2, 8))).setItem(0, ModItems.DINOSAUR_MEDICINE.toStack(48));
        }
        level.setBlockAndUpdate(at.offset(0, 6, 10), ModBlocks.MEDICAL_MONITOR.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(at.offset(5, 4, 10), ModBlocks.QUARANTINE_PANEL.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        for (int x = -1; x <= 1; x++) {
            for (int z : new int[]{-2, 1, 4}) {
                level.setBlockAndUpdate(at.offset(x, 9, z), ModBlocks.SURGICAL_LIGHT.get().defaultBlockState());
            }
        }
        String result = BuilderToolItem.connect(FacilityEvents.facility(), level, at.offset(-2, 0, -5), at.offset(2, 0, 5));
        if (!result.equals("connected_bay")) {
            throw new IllegalStateException("The bay was not connected: " + result);
        }
        if (FacilityEvents.facility().bays().at(level, at).orElseThrow().entry() != Direction.NORTH) {
            throw new IllegalStateException("The entry of the bay is at the wrong end");
        }
    }

    /** Walls of monitors of several sizes, somebody at a console who uses every page, and leaving with Shift. */
    private static void photographCommandCenter() {
        add("go to the command center", () -> true, () -> {
            minecraft().options.hideGui = true;
            minecraft().options.fov().set(70);
            onServer(player -> {
                studio = home.offset(0, 0, -2200);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
            stand(0, 3, 12, 180, 5);
            wait = 100;
        });
        add("build the command center", () -> true, () -> {
            onServer(ScreenshotTour::commandCenter);
            wait = 100;
        });
        add("wait for the escape", () -> FacilityEvents.facility().security().incidents().stream().anyMatch(incident -> incident.alarming()
                && FacilityEvents.facility().data().dinosaur(incident.dinosaurId()).name().equals("Ghost")) && CenterClient.isLoaded(), () -> {
            stand(0, 1.2, 12.4, 180, 2);
            wait = 60;
        });
        add("photograph the room", () -> true, () -> {
            photograph("center_room");
            BlockPos console = studio.offset(0, 0, 8);
            minecraft().options.hideGui = false;
            stand(0, 0, 10, 180, 10);
            wait = 20;
            click = console;
        });
        useTheWall();
        add("sneak", () -> true, () -> {
            onServer(player -> player.setShiftKeyDown(true));
            stand(0, 0, 10, 180, 10);
            wait = 20;
        });
        add("use the console", () -> true, () -> {
            minecraft().gameMode.useItemOn(minecraft().player, InteractionHand.MAIN_HAND, new BlockHitResult(click.getCenter(), Direction.SOUTH, click, false));
            wait = 10;
        });
        add("stand up", () -> true, () -> onServer(player -> player.setShiftKeyDown(false)));
        for (View view : VIEWS) {
            add("command center at " + view.name, () -> center() != null, () -> {
                minecraft().options.guiScale().set(view.guiScale);
                minecraft().getWindow().setWindowed(view.width, view.height);
                wait = 10;
            });
            add("apply scale", () -> true, () -> {
                minecraft().resizeDisplay();
                wait = 5;
            });
            for (ScreenState.Page page : ScreenState.Page.values()) {
                add("open " + page, () -> center() != null, () -> {
                    Rect button = CenterLayout.compute(center().width, center().height).nav(page.ordinal(), ScreenState.Page.values().length);
                    clickAt(button.x() + 20, button.y() + 5);
                    center().view().lookAt(studio.getX() + 36, studio.getZ() + 26, 0.5);
                    if (page == ScreenState.Page.CAMERAS) {
                        center().view().watch(cameraNear(studio.offset(62, 5, 21)));
                    }
                    wait = page == ScreenState.Page.CAMERAS ? 60 : 15;
                });
                add("photograph " + page, () -> page != ScreenState.Page.CAMERAS || CenterClient.isWatching(cameraNear(studio.offset(62, 5, 21))),
                        () -> photograph("center_" + view.name + "_" + page.name().toLowerCase(Locale.ROOT)));
            }
        }
        add("watch the paddock", () -> true, () -> {
            center().view().watch(cameraNear(studio.offset(42, 6, 16)));
            wait = 60;
        });
        add("photograph the paddock", () -> CenterClient.isWatching(cameraNear(studio.offset(42, 6, 16))), () -> photograph("center_camera_paddock"));
        add("plan a patrol on the map", () -> true, () -> {
            Rect body = CenterLayout.compute(center().width, center().height).body();
            center().view().open(ScreenState.Page.MAP);
            center().view().lookAt(studio.getX() + 36, studio.getZ() + 26, 0.5);
            center().view().choose(FacilityEvents.facility().security().units().stream().filter(unit -> unit.unitType() == UnitType.TRANSPORTER
                    && unit.unitPosition().distanceSquared(new FacilityPos(unit.unitPosition().dimension(), studio.getX(), studio.getY(), studio.getZ())) < 100 * 100).findFirst().orElseThrow().unitId());
            mapButton = CenterLayout.cell(new Rect(body.x(), body.bottom() - CenterLayout.gridHeight(body, 19), body.width(), 100), 1);
            wait = 10;
        });
        add("press patrol", () -> true, () -> {
            clickAt(mapButton.x() + 5, mapButton.y() + 5);
            wait = 5;
        });
        for (int i = 0; i < 3; i++) {
            int point = i;
            add("click point " + i, () -> true, () -> {
                Rect body = CenterLayout.compute(center().width, center().height).body();
                clickAt(body.x() + body.width() / 2.0 - 60 + 50 * point, body.y() + 60 + 40 * (point % 2));
                wait = 5;
            });
        }
        add("start the patrol", () -> true, () -> {
            photograph("center_patrol");
            clickAt(mapButton.x() + 5, mapButton.y() + 5);
        });
        add("wait for the order", () -> FacilityEvents.facility().security().units().stream().anyMatch(unit -> unit.unitType() == UnitType.TRANSPORTER && unit.patrolRoute().size() == 3), () -> { });
        add("rename the truck", () -> true, () -> {
            center().view().open(ScreenState.Page.FLEET);
            wait = 5;
        });
        add("press rename", () -> true, () -> {
            Rect body = CenterLayout.compute(center().width, center().height).body();
            Rect button = CenterLayout.cell(new Rect(body.x(), body.bottom() - CenterLayout.gridHeight(body, 14), body.width(), 100), 13);
            clickAt(button.x() + 5, button.y() + 5);
            center().keyPressed(GLFW.GLFW_KEY_LEFT_SHIFT, 0, 0);
            if (center() == null) {
                throw new IllegalStateException("Shift closed the command center while typing");
            }
            center().charTyped('X', 0);
            center().charTyped('1', 0);
            center().keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        });
        add("wait for the name", () -> FacilityEvents.facility().data().units().stream().anyMatch(unit -> unit.type() == UnitType.TRANSPORTER && unit.name().endsWith("X1")), () -> {
            center().keyPressed(GLFW.GLFW_KEY_LEFT_SHIFT, 0, 0);
            if (minecraft().screen != null) {
                throw new IllegalStateException("Shift did not close the command center");
            }
            minecraft().getWindow().setWindowed(1280, 720);
            minecraft().options.guiScale().set(2);
            minecraft().options.hideGui = true;
            wait = 10;
        });
        add("apply scale", () -> FacilityEvents.facility().center().operators() == 0, () -> minecraft().resizeDisplay());
        for (ScreenState.Page page : ScreenState.Page.values()) {
            add("wall shows " + page, () -> true, () -> {
                wallState(new ScreenState(page, studio.getX() + 36, studio.getZ() + 26, 0.5, Optional.of(cameraNear(studio.offset(62, 5, 21)))));
                stand(0, 1.8, 6.4, 180, -8);
                wait = 60;
            });
            add("photograph the wall", () -> true, () -> photograph("center_wall_" + page.name().toLowerCase(Locale.ROOT)));
        }
        add("go to the row of screens", () -> true, () -> {
            wallState(new ScreenState(ScreenState.Page.OVERVIEW, studio.getX() + 36, studio.getZ() + 26, 0.5, Optional.empty()));
            stand(-86, 3, 17, 180, 0);
            wait = 100;
        });
        add("photograph the row", () -> true, () -> {
            photograph("center_sizes");
            stand(-50.5, 8, 20, 180, 0);
            wait = 100;
        });
        for (ScreenState.Page page : List.of(ScreenState.Page.OVERVIEW, ScreenState.Page.MAP, ScreenState.Page.CAMERAS)) {
            add("largest screen shows " + page, () -> true, () -> {
                wallState(new ScreenState(page, studio.getX() + 36, studio.getZ() + 26, 0.5, Optional.of(cameraNear(studio.offset(62, 5, 21)))));
                wait = 60;
            });
            add("photograph the largest", () -> true, () -> {
                photograph("center_largest_" + page.name().toLowerCase(Locale.ROOT));
                MantahCorp.LOGGER.info("Screenshot tour: {} fps in front of 20x20 monitors", minecraft().getFps());
            });
        }
        add("look at the camera", () -> true, () -> {
            stand(60.5, 5.4, 24, -150, 12);
            wait = 60;
        });
        add("photograph the camera", () -> true, () -> {
            photograph("center_camera_block");
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                for (String name : List.of("Ghost", "Bruno")) {
                    facility.data().dinosaurs().stream().filter(record -> record.name().equals(name)).map(DinosaurRecord::id).toList().forEach(id -> {
                        facility.liveDinosaurs().find(id).ifPresent(Entity::discard);
                        facility.unregister(id);
                    });
                }
                facility.areaByName("South Valley").ifPresent(area -> facility.removeArea(area.id()));
                player.serverLevel().getEntitiesOfClass(SecurityRobot.class, player.getBoundingBox().inflate(150)).forEach(Entity::discard);
            });
            minecraft().options.hideGui = false;
        });
    }

    private static BlockPos click;
    private static Rect mapButton;

    private static void clickAt(double x, double y) {
        center().mouseClicked(x, y, 0);
        center().mouseReleased(x, y, 0);
    }

    private static CenterScreen center() {
        return minecraft().screen instanceof CenterScreen screen ? screen : null;
    }

    private static UUID cameraNear(BlockPos pos) {
        return FacilityEvents.facility().data().cameras().stream().filter(camera -> camera.pos().closerThan(pos, 3)).findFirst().orElseThrow().id();
    }

    /** What all screens around show. */
    private static void wallState(ScreenState state) {
        onServer(player -> FacilityEvents.facility().center().screens().forEach(device -> {
            if (player.serverLevel().isLoaded(device.pos()) && player.serverLevel().getBlockEntity(device.pos()) instanceof ScreenBlockEntity screen) {
                screen.show(state);
            }
        }));
    }

    private static void monitors(ServerLevel level, BlockPos corner, int wide, int high) {
        fill(level, corner.offset(-1, -1, -1), corner.offset(wide, high, -1), "wall_panel");
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(wide - 1, high - 1, 0))) {
            device(level, pos, "command_screen");
        }
    }

    /** Without any window: with a pointer from a console, and by looking at the wall. */
    private static void useTheWall() {
        add("sit down at the console", () -> true, () -> minecraft().gameMode.useItemOn(minecraft().player, InteractionHand.MAIN_HAND,
                new BlockHitResult(click.getCenter(), Direction.SOUTH, click, false)));
        add("wait for the pointer", () -> WallPointer.isSitting() && WallPointer.view() != null, () -> wait = 60);
        add("click on the fleet", () -> minecraft().screen == null, () -> {
            pointAt(CenterLayout.compute(512, 320).nav(ScreenState.Page.FLEET.ordinal(), ScreenState.Page.values().length));
            wait = 15;
        });
        add("photograph the pointer", () -> wallPage() == ScreenState.Page.FLEET, () -> {
            photograph("wall_console");
            Rect body = CenterLayout.compute(512, 320).body();
            pointAt(new Rect(body.x() + 10, body.y() + 2, 20, 6));
            for (char letter : "truck".toCharArray()) {
                if (!WallPointer.typedLetter(letter)) {
                    throw new IllegalStateException("Nothing can be typed on the wall");
                }
            }
            wait = 15;
        });
        add("photograph the typing", () -> true, () -> {
            photograph("wall_typing");
            WallPointer.typed(GLFW.GLFW_KEY_ENTER);
            WallPointer.view().watch(cameraNear(studio.offset(62, 5, 21)));
            WallPointer.changed();
            wait = 100;
        });
        add("photograph the live picture", () -> CenterClient.isRealView(cameraNear(studio.offset(62, 5, 21))), () -> {
            photograph("wall_live");
            WallPointer.view().watch(cameraNear(studio.offset(42, 6, 16)));
            WallPointer.changed();
            wait = 100;
        });
        add("photograph the other live picture", () -> CenterClient.isRealView(cameraNear(studio.offset(42, 6, 16))), () -> {
            photograph("wall_live_paddock");
            WallPointer.leave();
            // The button for the map: 64 units are a block, from the upper left corner of the screen.
            Rect button = CenterLayout.compute(512, 320).nav(ScreenState.Page.MAP.ordinal(), ScreenState.Page.values().length);
            double x = -4.5 + (button.x() + 30) / 64.0;
            double y = 7 - (button.y() + button.height() / 2.0) / 64.0;
            onServer(player -> {
                player.getAbilities().flying = true; // Standing on the floor ended it.
                player.onUpdateAbilities();
            });
            stand(x, y - 1.62, 5, 180, 0);
            wait = 60;
        });
        add("photograph the crosshair on the wall", () -> !WallPointer.isSitting() && WallPointer.view() != null, () -> {
            photograph("wall_crosshair");
            WallPointer.press(0);
            WallPointer.release();
            wait = 20;
        });
        add("wait for the map", () -> wallPage() == ScreenState.Page.MAP, () -> {
            photograph("wall_map");
            wait = 5;
        });
    }

    private static void pointAt(Rect target) {
        WallPointer.point((target.x() + target.width() / 2.0) / 512, (target.y() + target.height() / 2.0) / 320);
        WallPointer.press(0);
        WallPointer.release();
    }

    /** What the server says, and so what everybody sees. */
    private static ScreenState.Page wallPage() {
        return minecraft().level.getBlockEntity(studio.offset(-4, 2, 1)) instanceof ScreenBlockEntity screen ? screen.state().page() : null;
    }

    private static void commandCenter(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos at = studio;
        fill(level, at.offset(-9, -1, 0), at.offset(9, -1, 14), "facility_floor");
        fill(level, at.offset(-9, 0, 0), at.offset(9, 7, 0), "wall_panel");
        for (int x : new int[]{-9, 9}) {
            fill(level, at.offset(x, 0, 1), at.offset(x, 7, 14), "wall_panel");
            fill(level, at.offset(x, 1, 1), at.offset(x, 1, 14), "banded_wall_panel");
        }
        fill(level, at.offset(-9, 8, 0), at.offset(9, 8, 14), "facility_floor");
        fill(level, at.offset(-6, 8, 4), at.offset(6, 8, 4), "ceiling_light");
        fill(level, at.offset(-6, 8, 10), at.offset(6, 8, 10), "ceiling_light");
        monitors(level, at.offset(-4, 2, 1), 8, 5);
        monitors(level, at.offset(-8, 3, 1), 3, 2);
        monitors(level, at.offset(5, 3, 1), 3, 2);
        for (int x : new int[]{-3, 0, 3}) {
            device(level, at.offset(x, 0, 8), "command_console");
        }
        device(level, at.offset(-7, 1, 1), "research_terminal");
        monitors(level, at.offset(-60, 1, 1), 20, 20);
        monitors(level, at.offset(-104, 2, 1), 1, 1);
        monitors(level, at.offset(-101, 2, 1), 5, 3);
        monitors(level, at.offset(-94, 1, 1), 8, 8);
        monitors(level, at.offset(-84, 1, 1), 10, 6);

        Facility facility = FacilityEvents.facility();
        ContainmentArea valley = ContainmentArea.between(UUID.randomUUID(), "South Valley", level.dimension().location().toString(),
                at.getX() + 30, at.getY() - 3, at.getZ() + 18, at.getX() + 54, at.getY() + 20, at.getZ() + 44);
        facility.addArea(valley);
        fill(level, at.offset(42, 0, 15), at.offset(42, 7, 15), "wall_panel");
        level.setBlockAndUpdate(at.offset(42, 6, 16), ModBlocks.SECURITY_CAMERA.get().defaultBlockState().setValue(CameraBlock.FACING, Direction.SOUTH));
        fill(level, at.offset(62, 0, 20), at.offset(62, 6, 20), "wall_panel");
        level.setBlockAndUpdate(at.offset(62, 5, 21), ModBlocks.SECURITY_CAMERA.get().defaultBlockState().setValue(CameraBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(at.offset(0, 7, 12), ModBlocks.SECURITY_CAMERA.get().defaultBlockState().setValue(CameraBlock.FACING, Direction.DOWN));
        dinosaur(facility, level, "triceratops", "Bruno", at.offset(42, 0, 28), valley);
        dinosaur(facility, level, "velociraptor", "Ghost", at.offset(62, 0, 30), valley);
        facility.data().dinosaurs().forEach(record -> facility.liveDinosaurs().find(record.id()).ifPresent(entity -> facility.tracking().implant(entity, true)));
        level.addFreshEntity(robot(ModEntities.BRAD, level, at.offset(16, 0, 30), 0));
        level.addFreshEntity(robot(ModEntities.BRAD, level, at.offset(18, 0, 34), 0));
        level.addFreshEntity(robot(ModEntities.BRAD_X, level, at.offset(22, 0, 26), 0));
        level.addFreshEntity(robot(ModEntities.DRONE, level, at.offset(20, 3, 38), 0));
        level.addFreshEntity(robot(ModEntities.DRONE, level, at.offset(24, 3, 38), 0));
        level.addFreshEntity(robot(ModEntities.TRANSPORTER, level, at.offset(12, 0, 40), 0));
    }

    private static List<TransporterEntity> trucks(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(TransporterEntity.class, player.getBoundingBox().inflate(80));
    }

    private static double studioHeight(int frame) {
        return frame == 0 ? 10 : 5;
    }

    private static void doorMode(ServerPlayer player, DoorMode mode) {
        Facility facility = FacilityEvents.facility();
        facility.doors().all().stream().filter(door -> door.area().box().distanceToSqr(player.position()) < 400).map(DoorRecord::id).toList()
                .forEach(id -> facility.doors().setMode(id, mode));
    }

    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(MantahCorp.id(name));
    }

    private static void fill(ServerLevel level, BlockPos from, BlockPos to, String name) {
        BlockPos.betweenClosed(from, to).forEach(pos -> level.setBlockAndUpdate(pos, block(name).defaultBlockState()));
    }

    private static void build(ServerLevel level, BlockPos from, BlockPos to, String name) {
        fill(level, from, to, name);
        BuilderToolItem.connect(FacilityEvents.facility(), level, from, to);
    }

    private static void device(ServerLevel level, BlockPos pos, String name) {
        level.setBlockAndUpdate(pos, block(name).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
    }

    private static void shooter(Consumer<BradXEntity> action) {
        onServer(player -> player.serverLevel().getEntitiesOfClass(BradXEntity.class, player.getBoundingBox().inflate(12)).forEach(action));
    }

    /** Plans a dome with the item and the screen, waits until it stands, and tries every kind of weather in it. */
    private static void photographDomes() {
        add("go to the building site", () -> true, () -> {
            minecraft().options.hideGui = false;
            minecraft().options.fov().set(70);
            onServer(player -> {
                studio = home.offset(0, 0, -1400);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.DOME_PLANNER.toStack());
            });
            stand(0, 0, 3, 180, 30);
            wait = 100;
        });
        add("use the planner", () -> true, () -> {
            BlockPos ground = studio.below();
            minecraft().gameMode.useItemOn(minecraft().player, InteractionHand.MAIN_HAND, new BlockHitResult(ground.getCenter(), Direction.UP, ground, false));
        });
        add("step back", () -> minecraft().screen instanceof PlannerScreen, () -> {
            press("tablet.mantahcorp.dome.look");
            stand(-6, 12, 44, 176, 14);
            wait = 60;
        });
        add("open the plan again", () -> minecraft().screen == null, () -> {
            minecraft().gameMode.useItem(minecraft().player, InteractionHand.MAIN_HAND);
            wait = 10;
        });
        add("photograph the plan", () -> true, () -> photograph("dome_planner"));
        add("build it", () -> true, () -> press("tablet.mantahcorp.dome.build"));
        add("look from outside", () -> minecraft().screen == null, () -> {
            minecraft().options.hideGui = true;
            stand(34, 12, 48, 145, 14);
            wait = 14;
        });
        add("photograph the construction", () -> true, () -> photograph("dome_building"));
        add("wait for the dome", () -> ClientDomes.all().stream().anyMatch(dome -> dome.stage() == DomeRecord.Stage.READY), () -> {
            onServer(player -> {
                ServerLevel level = player.serverLevel();
                for (int[] tree : new int[][]{{-9, -8}, {7, -11}, {-14, 2}, {12, 3}, {-4, -15}}) {
                    BlockPos foot = studio.offset(tree[0], 0, tree[1]);
                    BlockPos.betweenClosed(foot.offset(-2, 3, -2), foot.offset(2, 5, 2)).forEach(pos ->
                            level.setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2));
                    BlockPos.betweenClosed(foot, foot.above(4)).forEach(pos -> level.setBlock(pos, Blocks.OAK_LOG.defaultBlockState(), 2));
                }
                Mob rex = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", "tyrannosaurus")).create(level);
                rex.setNoAi(true);
                rex.moveTo(studio.getX() + 2, studio.getY(), studio.getZ() - 8, 30, 0);
                rex.yBodyRot = 30;
                rex.yHeadRot = 30;
                level.addFreshEntity(rex);
            });
            wait = 60;
        });
        add("photograph the dome", () -> true, () -> photograph("dome_outside"));
        add("go to the airlock", () -> true, () -> {
            stand(9, 4, 45, 155, 10);
            wait = 40;
        });
        add("photograph the airlock", () -> true, () -> photograph("dome_airlock"));
        // The small door is at the back, 21 blocks north of the middle.
        add("go in", () -> true, () -> {
            stand(-3, 0.2, 13, 178, -8);
            wait = 60;
        });
        add("stand before the hidden door", () -> true, () -> {
            stand(0, 0.2, -13, 180, 0);
            wait = 60;
        });
        add("photograph the hidden door", () -> true, () -> {
            photograph("door_hidden");
            stand(0, 0.2, -20.5, 180, 0);
            wait = 60;
        });
        add("photograph the outline", () -> true, () -> {
            photograph("door_noticed");
            BlockPos door = studio.offset(0, 1, -24);
            minecraft().gameMode.useItemOn(minecraft().player, InteractionHand.MAIN_HAND, new BlockHitResult(door.getCenter(), Direction.SOUTH, door, false));
        });
        add("photograph the opening door", () -> slid() > 0.3, () -> photograph("door_opening"));
        add("photograph the open door", () -> slid() >= 1, () -> photograph("door_found"));
        add("look around in the tunnel", () -> true, () -> {
            stand(-0.6, 0.2, -28.2, -28, 4);
            wait = 80;
        });
        add("photograph the panel", () -> true, () -> photograph("door_panel"));
        add("walk to the large door", () -> true, () -> {
            stand(-3, 0.2, 16, -25, 0);
            wait = 60;
        });
        add("photograph the large door", () -> true, () -> photograph("door_large"));
        add("switch the bars on", () -> true, () -> {
            stand(-3, 0.2, 13, 178, -8);
            onServer(player -> FacilityEvents.facility().domes().all().forEach(dome -> FacilityEvents.facility().domes().setSupports(dome.id(), true)));
            wait = 120;
        });
        add("photograph the bars", () -> true, () -> {
            photograph("dome_bars");
            onServer(player -> FacilityEvents.facility().domes().all().forEach(dome -> FacilityEvents.facility().domes().setSupports(dome.id(), false)));
            wait = 120;
        });
        climate("tropical", climate -> climate.with(ClimatePreset.TROPICAL).withClock(false, 4000), 190);
        climate("storm_front", climate -> climate.with(DomeWeather.THUNDERSTORM), 85);
        climate("thunderstorm", climate -> climate.withLight(100), 110);
        climate("rainforest", climate -> climate.with(ClimatePreset.RAINFOREST), 190);
        climate("desert_dusk", climate -> climate.with(ClimatePreset.DESERT).withClock(false, 11700), 190);
        climate("sandstorm", climate -> climate.with(DomeWeather.SANDSTORM).withClock(false, 5000), 190);
        climate("arctic", climate -> climate.with(ClimatePreset.ARCTIC), 190);
        climate("blizzard", climate -> climate.with(DomeWeather.BLIZZARD), 190);
        climate("swamp", climate -> climate.with(ClimatePreset.SWAMP).withClock(false, 5000), 190);
        climate("redwood", climate -> climate.with(ClimatePreset.REDWOOD), 190);
        climate("redwood_dusk", climate -> climate.withClock(false, 11500), 190);
        climate("night", climate -> climate.with(ClimatePreset.TROPICAL).withClock(false, 18000), 190);
        climate("ceiling", climate -> climate.withClock(false, 5000), 190);
        add("use the planner in the dome", () -> true, () -> {
            minecraft().options.hideGui = false;
            BlockPos ground = minecraft().player.blockPosition().below();
            minecraft().gameMode.useItemOn(minecraft().player, InteractionHand.MAIN_HAND, new BlockHitResult(ground.getCenter(), Direction.UP, ground, false));
        });
        for (View view : VIEWS) {
            add("resize for the climate screen", () -> minecraft().screen instanceof ClimateScreen, () -> {
                minecraft().options.guiScale().set(view.guiScale);
                minecraft().getWindow().setWindowed(view.width, view.height);
                wait = 10;
            });
            add("apply scale", () -> true, () -> {
                minecraft().resizeDisplay();
                wait = 5;
            });
            add("photograph the climate", () -> true, () -> photograph("climate_" + view.name));
        }
        add("choose sand", () -> true, () -> press("tablet.mantahcorp.dome.weather_sandstorm"));
        add("wait for the server", () -> ClientDomes.all().iterator().next().climate().weather() == DomeWeather.SANDSTORM, () -> {
            minecraft().options.guiScale().set(2);
            minecraft().getWindow().setWindowed(1280, 720);
            minecraft().screen.onClose();
            wait = 10;
        });
        add("apply scale", () -> true, () -> minecraft().resizeDisplay());
        add("look at real weather", () -> true, () -> {
            minecraft().options.hideGui = true;
            onServer(player -> player.serverLevel().setWeatherParameters(0, 6000, true, false));
            stand(34, 12, 48, 145, 14);
            wait = 140;
        });
        add("photograph the rain outside", () -> true, () -> photograph("dome_rain_outside"));
        add("go in again", () -> true, () -> {
            onServer(player -> FacilityEvents.facility().domes().all().forEach(dome ->
                    FacilityEvents.facility().domes().setClimate(dome.id(), dome.climate().with(ClimatePreset.TROPICAL), "Tour")));
            stand(-3, 0.2, 13, 178, -8);
            wait = 200;
        });
        add("photograph the dry inside", () -> true, () -> {
            photograph("dome_dry_inside");
            onServer(player -> player.serverLevel().setWeatherParameters(6000, 0, false, false));
        });
    }

    /** Two dinosaurs in the dome, and one that should be there but is not. */
    private static void photographHolograms() {
        add("move into the dome", () -> true, () -> {
            onServer(player -> {
                Facility facility = FacilityEvents.facility();
                ServerLevel level = player.serverLevel();
                UUID area = facility.domes().all().iterator().next().area().orElseThrow();
                Mob rex = level.getEntitiesOfClass(Mob.class, new AABB(studio).inflate(20), facility.gateway()::isDinosaur).getFirst();
                facility.register(rex, "Duchess").orElseThrow();
                facility.assign(rex.getUUID(), Optional.of(area));
                facility.tracking().implant(rex, true);
                dinosaur(facility, level, "triceratops", "Domino", studio.offset(-8, 0, -4), facility.data().area(area));
                dinosaur(facility, level, "velociraptor", "Dash", studio.offset(60, 0, 0), facility.data().area(area));
            });
            stand(-1, 0.2, 9, 180, -19);
            wait = 160;
        });
        add("photograph the holograms", () -> HologramPanels.open() == 3, () -> {
            photograph("holograms");
            stand(0, 4, -2, 180, -14);
            wait = 60;
        });
        add("photograph them closer", () -> true, () -> {
            photograph("holograms_close");
            onServer(player -> FacilityEvents.facility().domes().all().forEach(dome ->
                    FacilityEvents.facility().domes().setClimate(dome.id(), dome.climate().with(DomeWeather.THUNDERSTORM), "Tour")));
            stand(-1, 0.2, 9, 180, -19);
            wait = 190;
        });
        add("photograph them in a storm", () -> true, () -> {
            photograph("holograms_storm");
            MantahCorp.LOGGER.info("Screenshot tour: {} fps with three holograms", minecraft().getFps());
            onServer(player -> FacilityEvents.facility().domes().all().forEach(dome -> FacilityEvents.facility().domes().setHolograms(dome.id(), false)));
        });
        add("take the tablet into the dome", () -> true, () -> {
            onServer(player -> player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.COMMAND_TABLET.toStack()));
            wait = 20;
        });
        add("use it there", () -> true, () -> minecraft().gameMode.useItem(minecraft().player, InteractionHand.MAIN_HAND));
        add("open the map there", () -> tablet() != null, () -> {
            tablet().open(TabletSection.MAP);
            wait = 60;
        });
        add("photograph the dome on the map", () -> tablet().isLoaded(), () -> {
            photograph("map_dome");
            tablet().onClose();
        });
        add("wait until they are gone", () -> HologramPanels.open() == 0, () -> onServer(player -> {
            Facility facility = FacilityEvents.facility();
            facility.data().dinosaurs().stream().filter(record -> List.of("Duchess", "Domino", "Dash").contains(record.name())).map(DinosaurRecord::id).toList().forEach(id -> {
                facility.unregister(id);
                facility.liveDinosaurs().find(id).filter(entity -> !facility.gateway().read(entity).speciesId().endsWith("tyrannosaurus")).ifPresent(Entity::discard);
            });
        }));
    }

    /** Holds the boundary tool before the paddocks, and makes a new one the way a player does. */
    private static void photographBoundaries() {
        add("take the boundary tool", () -> true, () -> {
            minecraft().options.hideGui = false;
            minecraft().options.fov().set(70);
            onServer(player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.BOUNDARY_TOOL.toStack());
                player.teleportTo(player.serverLevel(), home.getX() + 0.5, home.getY() + 5, home.getZ() - 5.5, 0, 14);
            });
            wait = 100;
        });
        add("photograph the borders", () -> true, () -> {
            photograph("boundaries");
            onServer(player -> player.teleportTo(player.serverLevel(), home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0, 20));
            wait = 20;
        });
        for (BlockPos corner : List.of(new BlockPos(-3, -1, 0), new BlockPos(3, -1, 3))) {
            add("mark a corner", () -> true, () -> {
                BlockPos ground = home.offset(corner);
                minecraft().gameMode.useItemOn(minecraft().player, InteractionHand.MAIN_HAND, new BlockHitResult(ground.getCenter(), Direction.UP, ground, false));
                wait = 10;
            });
        }
        add("step back from the new area", () -> minecraft().screen instanceof BoundaryScreen, () -> {
            onServer(player -> player.teleportTo(player.serverLevel(), home.getX() - 5.5, home.getY() + 12, home.getZ() - 16.5, -12, 28));
            wait = 30;
        });
        add("photograph the new area", () -> true, () -> {
            photograph("boundary_new");
            press("tablet.mantahcorp.profile.create");
        });
        add("wait for the new area", () -> FacilityEvents.facility().areaByName("Paddock 1").isPresent(), () ->
                onServer(player -> FacilityEvents.facility().areaByName("Paddock 1").ifPresent(area -> FacilityEvents.facility().removeArea(area.id()))));
    }

    /** From the lists of the tablet to one dinosaur, the map and one paddock, and back again. */
    private static void photographProfiles() {
        for (int i = 0; i < 6; i++) {
            int step = i;
            add("walk a dinosaur around", () -> true, () -> {
                onServer(player -> {
                    Facility facility = FacilityEvents.facility();
                    facility.data().dinosaurs().stream().filter(record -> record.name().equals("Harriet")).findFirst().flatMap(record -> facility.liveDinosaurs().find(record.id()))
                            .ifPresent(entity -> entity.moveTo(home.getX() + 8 - step * 3.4, home.getY(), home.getZ() + (step % 2 == 0 ? 12 : 24) + step % 3));
                });
                wait = 25;
            });
        }
        for (View view : List.of(VIEWS.get(1), VIEWS.get(0))) {
            add("resize for the profiles", () -> tablet() != null, () -> {
                minecraft().options.guiScale().set(view.guiScale);
                minecraft().getWindow().setWindowed(view.width, view.height);
                wait = 10;
            });
            add("apply scale", () -> true, () -> minecraft().resizeDisplay());
            add("open the dinosaurs", () -> tablet() != null, () -> {
                tablet().open(TabletSection.PADDOCKS);
                tablet().open(TabletSection.DINOSAURS);
            });
            add("choose the second", () -> tablet().isLoaded(), () -> {
                TabletLayout.Rect list = TabletLayout.compute(tablet().width, tablet().height, 2).list();
                tablet().mouseClicked(list.x() + 10, list.y() + 34, 0);
                press("tablet.mantahcorp.action.dinosaur_profile");
            });
            add("wait for the profile", () -> minecraft().screen instanceof ProfileScreen screen && screen.isLoaded(), () -> wait = 40);
            add("photograph the profile", () -> true, () -> {
                photograph("profile_" + view.name);
                press("tablet.mantahcorp.profile.move");
                wait = 5;
            });
            add("photograph the choice of areas", () -> true, () -> {
                photograph("profile_move_" + view.name);
                minecraft().screen.onClose();
                wait = 10;
            });
            add("show it on the map", () -> tablet() != null && tablet().isLoaded(), () -> {
                TabletLayout.Rect list = TabletLayout.compute(tablet().width, tablet().height, 2).list();
                tablet().mouseClicked(list.x() + 10, list.y() + 34, 0);
                press("tablet.mantahcorp.action.dinosaur_map");
                wait = 40;
            });
            add("photograph the map", () -> tablet().isLoaded(), () -> {
                photograph("map_" + view.name);
                tablet().open(TabletSection.PADDOCKS);
            });
            add("open the paddock", () -> tablet().isLoaded(), () -> {
                TabletLayout.Rect list = TabletLayout.compute(tablet().width, tablet().height, 2).list();
                tablet().mouseClicked(list.x() + 10, list.y() + 10, 0);
                press("tablet.mantahcorp.action.area_details");
            });
            add("wait for the area", () -> minecraft().screen instanceof AreaScreen screen && screen.isLoaded(), () -> {
                press("tablet.mantahcorp.area.seal");
                wait = 20;
            });
            add("photograph the area", () -> true, () -> {
                photograph("area_" + view.name);
                press("tablet.mantahcorp.area.unseal");
                minecraft().screen.onClose();
                wait = 10;
            });
        }
    }

    /** Under a hill of solid stone, where no sunlight has ever been. */
    private static void photographUndergroundDome() {
        add("pile up a hill", () -> true, () -> {
            onServer(player -> {
                studio = studio.offset(140, 0, 0);
                ServerLevel level = player.serverLevel();
                BlockPos.betweenClosed(studio.offset(-18, 0, -18), studio.offset(18, 16, 26)).forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2));
                Facility facility = FacilityEvents.facility();
                facility.domes().build(level, studio, "Deep", new DomeShape(12, 9), Direction.SOUTH, DomeEntrances.PEOPLE, true, false);
            });
            stand(0, 30, 0, 0, 40);
            wait = 60;
        });
        add("wait for it", () -> ClientDomes.all().size() == 2 && ClientDomes.all().stream().allMatch(dome -> dome.stage() == DomeRecord.Stage.READY), () -> {
            stand(3, 0.2, 7, 155, -6);
            wait = 200;
        });
        add("photograph it", () -> true, () -> photograph("dome_underground"));
    }

    private static void climate(String name, UnaryOperator<Climate> change, int ticks) {
        add("change to " + name, () -> true, () -> {
            onServer(player -> FacilityEvents.facility().domes().all().forEach(dome ->
                    FacilityEvents.facility().domes().setClimate(dome.id(), change.apply(dome.climate()), "Tour")));
            if (name.equals("ceiling")) {
                stand(-3, 0.2, 13, 178, -50);
            }
            wait = ticks;
        });
        add("photograph " + name, () -> true, () -> {
            photograph("dome_" + name);
            MantahCorp.LOGGER.info("Screenshot tour: {} fps in the {} dome", minecraft().getFps(), name);
        });
    }

    /** How far the small door of the dome has opened. */
    private static float slid() {
        return minecraft().level.getBlockEntity(studio.offset(-1, 0, -24)) instanceof DoorBlockEntity door ? door.apart(1) : 0;
    }

    /** A place counted from the studio. */
    private static void stand(double x, double y, double z, float yaw, float pitch) {
        onServer(player -> player.teleportTo(player.serverLevel(), studio.getX() + 0.5 + x, studio.getY() + y, studio.getZ() + 0.5 + z, yaw, pitch));
    }

    private static void press(String key) {
        String label = Component.translatable(key).getString();
        minecraft().screen.children().stream().filter(child -> child instanceof TabletButton button && button.getMessage().getString().equals(label))
                .map(TabletButton.class::cast).findFirst().orElseThrow().onPress();
    }

    private static void returnHome() {
        add("return", () -> true, () -> {
            minecraft().options.hideGui = false;
            minecraft().options.fov().set(70);
            onServer(player -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.COMMAND_TABLET.toStack());
                player.teleportTo(player.serverLevel(), home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0, 0);
            });
            wait = 60;
        });
    }

    /** Blocks along the track, counted from where the walker starts. */
    private static double trackPosition(int frame) {
        return 4.6 + frame * 0.8;
    }

    private static boolean passing(double from) {
        var area = new AABB(studio).move(150, 0, 0).inflate(0.5, 2, 2).expandTowards(20, 0, 0);
        return minecraft().level.getEntitiesOfClass(SecurityRobot.class, area).stream()
                .anyMatch(brad -> brad.getX() - (studio.getX() + 150.5) >= from);
    }

    private static SecurityRobot robot(Supplier<? extends EntityType<? extends SecurityRobot>> type, ServerLevel level, BlockPos at, float yaw) {
        SecurityRobot brad = type.get().create(level);
        brad.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        brad.yBodyRot = yaw;
        brad.yHeadRot = yaw;
        return brad;
    }

    private static void portrait(Supplier<? extends EntityType<? extends SecurityRobot>> type, ServerLevel level, BlockPos at,
                                 int x, float yaw, RobotStance stance, boolean alert) {
        SecurityRobot brad = robot(type, level, at.offset(x, 0, 0), yaw);
        brad.setNoAi(true);
        brad.setStance(stance);
        brad.setAlert(alert);
        level.addFreshEntity(brad);
    }

    /** Looks at the studio line from the south, slightly from above. */
    private static void camera(int x, double distance) {
        onServer(player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(player.serverLevel(), studio.getX() + x + 0.5, studio.getY() + 0.1, studio.getZ() + 0.5 + distance, 180, 14);
        });
    }

    private static void createWorld() {
        minecraft().options.pauseOnLostFocus = false;
        minecraft().options.renderDistance().set(6);
        minecraft().createWorldOpenFlows().createFreshLevel("tour-" + System.currentTimeMillis(),
                new LevelSettings("Tour", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(1, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                minecraft().screen);
    }

    private static void stage(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.setDayTime(3000);
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.COMMAND_TABLET.toStack());
        BlockPos at = player.blockPosition();
        player.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);

        Facility facility = FacilityEvents.facility();
        String dimension = level.dimension().location().toString();
        ContainmentArea paddock = ContainmentArea.between(UUID.randomUUID(), "North Paddock", dimension,
                at.getX() - 12, at.getY() - 3, at.getZ() + 6, at.getX() + 12, at.getY() + 20, at.getZ() + 30);
        facility.addArea(paddock);
        facility.addArea(ContainmentArea.between(UUID.randomUUID(), "Rainforest Dome", dimension,
                at.getX() + 40, at.getY() - 3, at.getZ(), at.getX() + 90, at.getY() + 40, at.getZ() + 50));
        dinosaur(facility, level, "tyrannosaurus", "Big Eatie", at.offset(-6, 0, 18), paddock);
        dinosaur(facility, level, "triceratops", "Harriet", at.offset(7, 0, 16), paddock);
        dinosaur(facility, level, "velociraptor", "Whiskers", at.offset(2, 0, 4), paddock); // Outside: escapes.
        var control = facility.mindControl();
        facility.data().dinosaurs().stream().map(DinosaurRecord::id).toList().forEach(id ->
                control.implant(facility.liveDinosaurs().find(id).orElseThrow(), true));
        for (DinosaurRecord record : List.copyOf(facility.data().dinosaurs())) {
            switch (record.name()) {
                case "Big Eatie" -> control.follow(record.id(), player.getUUID());
                case "Harriet" -> control.stay(record.id());
                default -> control.setActive(record.id(), false);
            }
        }
        FacilityPos post = new FacilityPos(dimension, at.getX() + 5, at.getY(), at.getZ());
        for (int i = 0; i < 7; i++) {
            facility.connect(new TestUnit(i < 2 ? UnitType.BRAD : i < 3 ? UnitType.BRAD_X : UnitType.DRONE, post, 1 - i * 0.08F));
        }
    }

    private static void dinosaur(Facility facility, ServerLevel level, String species, String name, BlockPos at, ContainmentArea area) {
        Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("jurassicreborn", species)).create(level);
        mob.setNoAi(true);
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 150, 0);
        level.addFreshEntity(mob);
        facility.register(mob, name).orElseThrow();
        facility.assign(mob.getUUID(), Optional.of(area.id()));
    }

    private static void onServer(Consumer<ServerPlayer> action) {
        var server = minecraft().getSingleplayerServer();
        UUID id = minecraft().player.getUUID();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(id)));
    }

    private static void photograph(String name) {
        Screenshot.grab(minecraft().gameDirectory, name + ".png", minecraft().getMainRenderTarget(),
                message -> MantahCorp.LOGGER.info("{}", message.getString()));
    }

    private static TabletScreen tablet() {
        return minecraft().screen instanceof TabletScreen screen ? screen : null;
    }

    private static void add(String name, BooleanSupplier ready, Runnable action) {
        STEPS.add(new Step(name, ready, action));
    }

    private static Minecraft minecraft() {
        return Minecraft.getInstance();
    }

    private ScreenshotTour() {}
}
