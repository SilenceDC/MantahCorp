package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.access.KeycardItem;
import com.silencedc.mantahcorp.containment.BoundaryToolItem;
import com.silencedc.mantahcorp.control.ControlChipItem;
import com.silencedc.mantahcorp.control.ControlRemoteItem;
import com.silencedc.mantahcorp.dome.DomePlannerItem;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.lab.BloodSampleItem;
import com.silencedc.mantahcorp.lab.Sample;
import com.silencedc.mantahcorp.lab.SampleKitItem;
import com.silencedc.mantahcorp.medical.MedicineInjectorItem;
import com.silencedc.mantahcorp.medical.VeterinaryScannerItem;
import com.silencedc.mantahcorp.robot.PatrolPlannerItem;
import com.silencedc.mantahcorp.robot.PatrolRoute;
import com.silencedc.mantahcorp.robot.RobotItem;
import com.silencedc.mantahcorp.tablet.CommandTabletItem;
import com.silencedc.mantahcorp.tracking.ShockCollarItem;
import com.silencedc.mantahcorp.tracking.TrackingImplantItem;
import com.silencedc.mantahcorp.vehicle.VehicleItem;
import com.silencedc.mantahcorp.vehicle.VehicleModel;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.UUID;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MantahCorp.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MantahCorp.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MantahCorp.MOD_ID);

    public static final DeferredItem<CommandTabletItem> COMMAND_TABLET = ITEMS.registerItem("command_tablet",
            CommandTabletItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<RobotItem> BRAD = ITEMS.registerItem("brad",
            properties -> new RobotItem(ModEntities.BRAD, properties), new Item.Properties().stacksTo(1));

    public static final DeferredItem<RobotItem> BRAD_X = ITEMS.registerItem("brad_x",
            properties -> new RobotItem(ModEntities.BRAD_X, properties), new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> BRAD_X_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.BRAD_X_STATION);

    public static final DeferredItem<BlockItem> BRAD_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.BRAD_STATION);

    public static final DeferredItem<RobotItem> DRONE = ITEMS.registerItem("drone",
            properties -> new RobotItem(ModEntities.DRONE, properties), new Item.Properties().stacksTo(4));

    public static final DeferredItem<RobotItem> WATER_DRONE = ITEMS.registerItem("water_drone",
            properties -> new RobotItem(ModEntities.WATER_DRONE, properties), new Item.Properties().stacksTo(4));
    public static final DeferredItem<BlockItem> WATER_DRONE_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.WATER_DRONE_STATION);
    public static final DeferredItem<PlaceOnWaterBlockItem> SEA_BUOY = ITEMS.registerItem("sea_buoy", properties -> new PlaceOnWaterBlockItem(ModBlocks.SEA_BUOY.get(), properties));
    public static final DeferredItem<PlaceOnWaterBlockItem> GATE_BUOY = ITEMS.registerItem("gate_buoy", properties -> new PlaceOnWaterBlockItem(ModBlocks.GATE_BUOY.get(), properties));
    public static final DeferredItem<BlockItem> DRONE_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.DRONE_STATION);

    public static final DeferredItem<RobotItem> TRANSPORTER = ITEMS.registerItem("transporter",
            properties -> new RobotItem(ModEntities.TRANSPORTER, properties), new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> TRANSPORTER_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.TRANSPORTER_STATION);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PatrolRoute>> PATROL_ROUTE =
            COMPONENTS.registerComponentType("patrol_route", builder -> builder.persistent(PatrolRoute.CODEC).networkSynchronized(PatrolRoute.STREAM_CODEC));

    public static final DeferredItem<PatrolPlannerItem> PATROL_PLANNER = ITEMS.registerItem("patrol_planner",
            PatrolPlannerItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<ControlChipItem> CONTROL_CHIP = ITEMS.registerItem("control_chip",
            ControlChipItem::new, new Item.Properties().stacksTo(16));

    /** The dinosaurs a control remote commands. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<UUID>>> CONTROL_SELECTION =
            COMPONENTS.registerComponentType("control_selection", builder -> builder.persistent(UUIDUtil.CODEC.listOf())
                    .networkSynchronized(UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list())));

    public static final DeferredItem<ControlRemoteItem> CONTROL_REMOTE = ITEMS.registerItem("control_remote",
            ControlRemoteItem::new, new Item.Properties().stacksTo(1));

    /** The first of two blocks marked with the builder's tool. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> MARKED =
            COMPONENTS.registerComponentType("marked", builder -> builder.persistent(GlobalPos.CODEC).networkSynchronized(GlobalPos.STREAM_CODEC));

    public static final DeferredItem<BuilderToolItem> BUILDER_TOOL = ITEMS.registerItem("builder_tool",
            BuilderToolItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AccessLevel>> CARD_LEVEL =
            COMPONENTS.registerComponentType("card_level", builder -> builder.persistent(AccessLevel.CODEC)
                    .networkSynchronized(NeoForgeStreamCodecs.enumCodec(AccessLevel.class)));

    public static final DeferredItem<KeycardItem> KEYCARD = ITEMS.registerItem("keycard", KeycardItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<BlockItem> SECURITY_DOOR = ITEMS.registerSimpleBlockItem(ModBlocks.SECURITY_DOOR);
    public static final DeferredItem<BlockItem> CONTAINMENT_GATE = ITEMS.registerSimpleBlockItem(ModBlocks.CONTAINMENT_GATE);
    public static final DeferredItem<BlockItem> SECURITY_BARRIER = ITEMS.registerSimpleBlockItem(ModBlocks.SECURITY_BARRIER);
    public static final DeferredItem<BlockItem> STORAGE_BAY = ITEMS.registerSimpleBlockItem(ModBlocks.STORAGE_BAY);
    public static final DeferredItem<BlockItem> ELEVATOR_PLATFORM = ITEMS.registerSimpleBlockItem(ModBlocks.ELEVATOR_PLATFORM);
    public static final DeferredItem<BlockItem> FLOOR_MARKER = ITEMS.registerSimpleBlockItem(ModBlocks.FLOOR_MARKER);
    public static final DeferredItem<BlockItem> CONTROL_PANEL = ITEMS.registerSimpleBlockItem(ModBlocks.CONTROL_PANEL);
    public static final DeferredItem<BlockItem> WARNING_LIGHT = ITEMS.registerSimpleBlockItem(ModBlocks.WARNING_LIGHT);
    public static final DeferredItem<BlockItem> EMERGENCY_BUTTON = ITEMS.registerSimpleBlockItem(ModBlocks.EMERGENCY_BUTTON);

    public static final DeferredItem<TrackingImplantItem> TRACKING_IMPLANT = ITEMS.registerItem("tracking_implant",
            TrackingImplantItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<ShockCollarItem> SHOCK_COLLAR = ITEMS.registerItem("shock_collar",
            ShockCollarItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<BoundaryToolItem> BOUNDARY_TOOL = ITEMS.registerItem("boundary_tool",
            BoundaryToolItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<DomePlannerItem> DOME_PLANNER = ITEMS.registerItem("dome_planner", DomePlannerItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> CLIMATE_PANEL = ITEMS.registerSimpleBlockItem(ModBlocks.CLIMATE_PANEL);
    public static final DeferredItem<BlockItem> DOME_GLASS = ITEMS.registerSimpleBlockItem(ModBlocks.DOME_GLASS);
    public static final DeferredItem<BlockItem> AVIARY_NET = ITEMS.registerSimpleBlockItem(ModBlocks.AVIARY_NET);
    public static final DeferredItem<BlockItem> DOME_FRAME = ITEMS.registerSimpleBlockItem(ModBlocks.DOME_FRAME);

    public static final DeferredItem<VeterinaryScannerItem> VETERINARY_SCANNER = ITEMS.registerItem("veterinary_scanner",
            VeterinaryScannerItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<MedicineInjectorItem> MEDICINE_INJECTOR = ITEMS.registerItem("medicine_injector",
            MedicineInjectorItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> DINOSAUR_MEDICINE = ITEMS.registerSimpleItem("dinosaur_medicine");
    public static final DeferredItem<BlockItem> MEDICAL_FLOOR = ITEMS.registerSimpleBlockItem(ModBlocks.MEDICAL_FLOOR);
    public static final DeferredItem<BlockItem> TREATMENT_ARM = ITEMS.registerSimpleBlockItem(ModBlocks.TREATMENT_ARM);
    public static final DeferredItem<BlockItem> MEDICAL_MONITOR = ITEMS.registerSimpleBlockItem(ModBlocks.MEDICAL_MONITOR);
    public static final DeferredItem<BlockItem> MEDICAL_CABINET = ITEMS.registerSimpleBlockItem(ModBlocks.MEDICAL_CABINET);
    public static final DeferredItem<BlockItem> QUARANTINE_PANEL = ITEMS.registerSimpleBlockItem(ModBlocks.QUARANTINE_PANEL);
    public static final DeferredItem<BlockItem> SURGICAL_LIGHT = ITEMS.registerSimpleBlockItem(ModBlocks.SURGICAL_LIGHT);
    public static final DeferredItem<BlockItem> MEDICAL_CURTAIN = ITEMS.registerSimpleBlockItem(ModBlocks.MEDICAL_CURTAIN);
    public static final DeferredItem<BlockItem> SERVICE_STAIRS = ITEMS.registerSimpleBlockItem(ModBlocks.SERVICE_STAIRS);
    public static final DeferredItem<BlockItem> SERVICE_RAILING = ITEMS.registerSimpleBlockItem(ModBlocks.SERVICE_RAILING);

    public static final DeferredItem<BlockItem> COMMAND_SCREEN = ITEMS.registerSimpleBlockItem(ModBlocks.COMMAND_SCREEN);
    public static final DeferredItem<BlockItem> COMMAND_CONSOLE = ITEMS.registerSimpleBlockItem(ModBlocks.COMMAND_CONSOLE);
    public static final DeferredItem<BlockItem> RESEARCH_TERMINAL = ITEMS.registerSimpleBlockItem(ModBlocks.RESEARCH_TERMINAL);
    public static final DeferredItem<BlockItem> SECURITY_CAMERA = ITEMS.registerSimpleBlockItem(ModBlocks.SECURITY_CAMERA);

    public static final DeferredItem<Item> MEAT_FEED = ITEMS.registerSimpleItem("meat_feed");
    public static final DeferredItem<Item> PLANT_FEED = ITEMS.registerSimpleItem("plant_feed");
    public static final DeferredItem<Item> FISH_FEED = ITEMS.registerSimpleItem("fish_feed");
    public static final DeferredItem<Item> REPAIR_PARTS = ITEMS.registerSimpleItem("repair_parts");
    public static final DeferredItem<BlockItem> SUPPLY_DEPOT = ITEMS.registerSimpleBlockItem(ModBlocks.SUPPLY_DEPOT);
    public static final DeferredItem<BlockItem> FEEDING_STATION = ITEMS.registerSimpleBlockItem(ModBlocks.FEEDING_STATION);
    public static final DeferredItem<BlockItem> WATER_TROUGH = ITEMS.registerSimpleBlockItem(ModBlocks.WATER_TROUGH);
    public static final DeferredItem<BlockItem> LANDING_BEACON = ITEMS.registerSimpleBlockItem(ModBlocks.LANDING_BEACON);

    public static final DeferredItem<BlockItem> POWER_GENERATOR = ITEMS.registerSimpleBlockItem(ModBlocks.POWER_GENERATOR);
    public static final DeferredItem<BlockItem> BATTERY_BANK = ITEMS.registerSimpleBlockItem(ModBlocks.BATTERY_BANK);
    public static final DeferredItem<BlockItem> POWER_DISTRIBUTOR = ITEMS.registerSimpleBlockItem(ModBlocks.POWER_DISTRIBUTOR);
    public static final DeferredItem<BlockItem> SOLAR_PANEL = ITEMS.registerSimpleBlockItem(ModBlocks.SOLAR_PANEL);
    public static final DeferredItem<BlockItem> POWER_CABLE = ITEMS.registerSimpleBlockItem(ModBlocks.POWER_CABLE);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Sample>> SAMPLE =
            COMPONENTS.registerComponentType("sample", builder -> builder.persistent(Sample.CODEC).networkSynchronized(Sample.STREAM_CODEC));
    public static final DeferredItem<SampleKitItem> SAMPLE_KIT = ITEMS.registerItem("sample_kit", SampleKitItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<BloodSampleItem> BLOOD_SAMPLE = ITEMS.registerItem("blood_sample", BloodSampleItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<BlockItem> SAMPLE_ANALYZER = ITEMS.registerSimpleBlockItem(ModBlocks.SAMPLE_ANALYZER);
    public static final DeferredItem<BlockItem> BEHAVIOR_POST = ITEMS.registerSimpleBlockItem(ModBlocks.BEHAVIOR_POST);
    public static final DeferredItem<BlockItem> ROBOT_WORKBENCH = ITEMS.registerSimpleBlockItem(ModBlocks.ROBOT_WORKBENCH);

    public static final DeferredItem<VehicleItem> RANGER = ITEMS.registerItem("ranger",
            properties -> new VehicleItem(ModEntities.RANGER, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> TRAIL_RUNNER = ITEMS.registerItem("trail_runner",
            properties -> new VehicleItem(ModEntities.TRAIL_RUNNER, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> SAFARI_TOURER = ITEMS.registerItem("safari_tourer",
            properties -> new VehicleItem(ModEntities.SAFARI_TOURER, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> MONARCH = ITEMS.registerItem("monarch",
            properties -> new VehicleItem(ModEntities.MONARCH, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> MONARCH_ELECTRIC = ITEMS.registerItem("monarch_electric",
            properties -> new VehicleItem(ModEntities.MONARCH_ELECTRIC, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> SOVEREIGN = ITEMS.registerItem("sovereign",
            properties -> new VehicleItem(ModEntities.SOVEREIGN, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> POLAR_CRAWLER = ITEMS.registerItem("polar_crawler",
            properties -> new VehicleItem(ModEntities.POLAR_CRAWLER, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> SNOWMOBILE = ITEMS.registerItem("snowmobile",
            properties -> new VehicleItem(ModEntities.SNOWMOBILE, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> PATROL_BOAT = ITEMS.registerItem("patrol_boat",
            properties -> new VehicleItem(ModEntities.PATROL_BOAT, properties), new Item.Properties().stacksTo(1));
    public static final DeferredItem<VehicleItem> SUBMARINE = ITEMS.registerItem("submarine",
            properties -> new VehicleItem(ModEntities.SUBMARINE, properties), new Item.Properties().stacksTo(1));

    public static Item vehicle(VehicleModel model) {
        return switch (model) {
            case RANGER -> RANGER.get();
            case TRAIL_RUNNER -> TRAIL_RUNNER.get();
            case SAFARI_TOURER -> SAFARI_TOURER.get();
            case MONARCH -> MONARCH.get();
            case MONARCH_ELECTRIC -> MONARCH_ELECTRIC.get();
            case SOVEREIGN -> SOVEREIGN.get();
            case POLAR_CRAWLER -> POLAR_CRAWLER.get();
            case SNOWMOBILE -> SNOWMOBILE.get();
            case PATROL_BOAT -> PATROL_BOAT.get();
            case SUBMARINE -> SUBMARINE.get();
        };
    }

    static {
        ModBlocks.BUILDING_BLOCKS.forEach(ITEMS::registerSimpleBlockItem);
    }

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.mantahcorp"))
                    .icon(() -> COMMAND_TABLET.get().getDefaultInstance())
                    .displayItems((parameters, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get())))
                    .build());

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
    }

    private ModItems() {}
}
