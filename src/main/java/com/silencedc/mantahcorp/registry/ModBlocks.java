package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.behavior.BehaviorPostBlock;
import com.silencedc.mantahcorp.center.CameraBlock;
import com.silencedc.mantahcorp.center.CameraBlockEntity;
import com.silencedc.mantahcorp.center.ConsoleBlock;
import com.silencedc.mantahcorp.center.ResearchTerminalBlock;
import com.silencedc.mantahcorp.center.ScreenBlock;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.dome.DomeGlassBlock;
import com.silencedc.mantahcorp.infrastructure.AlarmBlock;
import com.silencedc.mantahcorp.infrastructure.ClimatePanelBlock;
import com.silencedc.mantahcorp.infrastructure.ControlPanelBlock;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorBlockEntity;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.ElevatorPlatformBlock;
import com.silencedc.mantahcorp.infrastructure.FloorMarkerBlock;
import com.silencedc.mantahcorp.infrastructure.StorageBayBlock;
import com.silencedc.mantahcorp.infrastructure.StorageBayBlockEntity;
import com.silencedc.mantahcorp.medical.CeilingLampBlock;
import com.silencedc.mantahcorp.medical.MedicalCabinetBlock;
import com.silencedc.mantahcorp.medical.MedicalCabinetBlockEntity;
import com.silencedc.mantahcorp.medical.MonitorBlock;
import com.silencedc.mantahcorp.medical.MonitorBlockEntity;
import com.silencedc.mantahcorp.medical.QuarantinePanelBlock;
import com.silencedc.mantahcorp.medical.TreatmentArmBlock;
import com.silencedc.mantahcorp.medical.TreatmentArmBlockEntity;
import com.silencedc.mantahcorp.power.PowerCableBlock;
import com.silencedc.mantahcorp.power.PowerNodeBlock;
import com.silencedc.mantahcorp.robot.ChargingStationBlock;
import com.silencedc.mantahcorp.robot.WaterStationBlock;
import com.silencedc.mantahcorp.sea.BuoyBlock;
import com.silencedc.mantahcorp.sea.BuoyBlockEntity;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.supply.LandingBeaconBlock;
import com.silencedc.mantahcorp.supply.SupplyBlock;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import com.silencedc.mantahcorp.supply.WaterTroughBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MantahCorp.MOD_ID);

    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MantahCorp.MOD_ID);

    public static final DeferredBlock<ChargingStationBlock> BRAD_STATION = station("brad_station", UnitType.BRAD);
    public static final DeferredBlock<ChargingStationBlock> BRAD_X_STATION = station("brad_x_station", UnitType.BRAD_X);
    public static final DeferredBlock<ChargingStationBlock> DRONE_STATION = station("drone_station", UnitType.DRONE);
    public static final DeferredBlock<WaterStationBlock> WATER_DRONE_STATION = BLOCKS.registerBlock("water_drone_station", WaterStationBlock::new, stationProperties());
    public static final DeferredBlock<ChargingStationBlock> TRANSPORTER_STATION = station("transporter_station", UnitType.TRANSPORTER);

    public static final DeferredBlock<DoorBlock> SECURITY_DOOR = BLOCKS.registerBlock("security_door",
            properties -> new DoorBlock(DoorKind.DOOR, properties), solid().strength(5, 30).noOcclusion());
    public static final DeferredBlock<DoorBlock> CONTAINMENT_GATE = BLOCKS.registerBlock("containment_gate",
            properties -> new DoorBlock(DoorKind.GATE, properties), solid().strength(8, 60).noOcclusion());
    public static final DeferredBlock<DoorBlock> SECURITY_BARRIER = BLOCKS.registerBlock("security_barrier",
            properties -> new DoorBlock(DoorKind.BARRIER, properties), solid().strength(6, 60).noOcclusion());
    public static final DeferredBlock<StorageBayBlock> STORAGE_BAY = BLOCKS.registerBlock("storage_bay", StorageBayBlock::new, solid().noOcclusion().lightLevel(state -> 4));
    public static final DeferredBlock<ElevatorPlatformBlock> ELEVATOR_PLATFORM = BLOCKS.registerBlock("elevator_platform", ElevatorPlatformBlock::new, solid());
    public static final DeferredBlock<FloorMarkerBlock> FLOOR_MARKER = BLOCKS.registerBlock("floor_marker", FloorMarkerBlock::new, solid().lightLevel(state -> 5));
    public static final DeferredBlock<ControlPanelBlock> CONTROL_PANEL = BLOCKS.registerBlock("control_panel", ControlPanelBlock::new,
            solid().noOcclusion().noCollission().lightLevel(state -> state.getValue(ControlPanelBlock.SCREEN) == ControlPanelBlock.Screen.BLANK ? 0 : 6));
    public static final DeferredBlock<AlarmBlock> WARNING_LIGHT = BLOCKS.registerBlock("warning_light",
            properties -> new AlarmBlock(false, 8, 8, 5, properties), solid().noOcclusion().noCollission().lightLevel(state -> state.getValue(AlarmBlock.LIT) ? 11 : 0));
    public static final DeferredBlock<AlarmBlock> EMERGENCY_BUTTON = BLOCKS.registerBlock("emergency_button",
            properties -> new AlarmBlock(true, 8, 10, 4, properties), solid().noOcclusion().noCollission().lightLevel(state -> state.getValue(AlarmBlock.LIT) ? 7 : 2));

    public static final DeferredBlock<ClimatePanelBlock> CLIMATE_PANEL = BLOCKS.registerBlock("climate_panel", ClimatePanelBlock::new,
            solid().noOcclusion().noCollission().lightLevel(state -> 6));
    /** Strong enough that no dinosaur or explosion gets through by accident. */
    public static final DeferredBlock<DomeGlassBlock> DOME_GLASS = BLOCKS.registerBlock("dome_glass", DomeGlassBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(4, 1200).sound(SoundType.GLASS).noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false));
    public static final DeferredBlock<BuoyBlock> SEA_BUOY = BLOCKS.registerBlock("sea_buoy", properties -> new BuoyBlock(false, properties), buoy());
    public static final DeferredBlock<BuoyBlock> GATE_BUOY = BLOCKS.registerBlock("gate_buoy", properties -> new BuoyBlock(true, properties), buoy());

    private static BlockBehaviour.Properties buoy() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(1.5F, 1200).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 9);
    }

    /** Holds dinosaurs, but not rain or light. */
    public static final DeferredBlock<TransparentBlock> AVIARY_NET = BLOCKS.registerBlock("aviary_net", TransparentBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(4, 1200).sound(SoundType.CHAIN).noOcclusion().forceSolidOff()
                    .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false));
    public static final DeferredBlock<Block> DOME_FRAME = BLOCKS.registerSimpleBlock("dome_frame", solid().strength(5, 1200));

    public static final DeferredBlock<Block> MEDICAL_FLOOR = BLOCKS.registerSimpleBlock("medical_floor", solid());
    public static final DeferredBlock<TreatmentArmBlock> TREATMENT_ARM = BLOCKS.registerBlock("treatment_arm", TreatmentArmBlock::new,
            solid().noOcclusion().lightLevel(state -> 4));
    public static final DeferredBlock<MonitorBlock> MEDICAL_MONITOR = BLOCKS.registerBlock("medical_monitor", MonitorBlock::new,
            solid().noOcclusion().noCollission().lightLevel(state -> 8));
    public static final DeferredBlock<MedicalCabinetBlock> MEDICAL_CABINET = BLOCKS.registerBlock("medical_cabinet", MedicalCabinetBlock::new, solid());
    public static final DeferredBlock<QuarantinePanelBlock> QUARANTINE_PANEL = BLOCKS.registerBlock("quarantine_panel", QuarantinePanelBlock::new,
            solid().noOcclusion().noCollission().lightLevel(state -> 6));
    public static final DeferredBlock<CeilingLampBlock> SURGICAL_LIGHT = BLOCKS.registerBlock("surgical_light", CeilingLampBlock::new,
            solid().noOcclusion().lightLevel(state -> 15));
    public static final DeferredBlock<IronBarsBlock> MEDICAL_CURTAIN = BLOCKS.registerBlock("medical_curtain", IronBarsBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.5F).sound(SoundType.WOOL).noOcclusion());
    public static final DeferredBlock<StairBlock> SERVICE_STAIRS = BLOCKS.registerBlock("service_stairs",
            properties -> new StairBlock(Blocks.IRON_BLOCK.defaultBlockState(), properties), solid());
    public static final DeferredBlock<FenceBlock> SERVICE_RAILING = BLOCKS.registerBlock("service_railing", FenceBlock::new, solid().noOcclusion());

    public static final DeferredBlock<ScreenBlock> COMMAND_SCREEN = BLOCKS.registerBlock("command_screen", ScreenBlock::new,
            solid().noOcclusion().lightLevel(state -> 7));
    public static final DeferredBlock<ConsoleBlock> COMMAND_CONSOLE = BLOCKS.registerBlock("command_console", ConsoleBlock::new,
            solid().noOcclusion().lightLevel(state -> 5));
    public static final DeferredBlock<ResearchTerminalBlock> RESEARCH_TERMINAL = BLOCKS.registerBlock("research_terminal", ResearchTerminalBlock::new,
            solid().noOcclusion().lightLevel(state -> 4));
    public static final DeferredBlock<CameraBlock> SECURITY_CAMERA = BLOCKS.registerBlock("security_camera", CameraBlock::new,
            solid().noOcclusion().noCollission());

    public static final DeferredBlock<SupplyBlock> SUPPLY_DEPOT = BLOCKS.registerBlock("supply_depot",
            properties -> new SupplyBlock(DeviceRecord.Type.DEPOT, 6, 16, properties), solid().noOcclusion());
    public static final DeferredBlock<SupplyBlock> FEEDING_STATION = BLOCKS.registerBlock("feeding_station",
            properties -> new SupplyBlock(DeviceRecord.Type.FEEDER, 1, 11, properties), solid().noOcclusion());
    public static final DeferredBlock<WaterTroughBlock> WATER_TROUGH = BLOCKS.registerBlock("water_trough", WaterTroughBlock::new, solid().noOcclusion());
    public static final DeferredBlock<LandingBeaconBlock> LANDING_BEACON = BLOCKS.registerBlock("landing_beacon", LandingBeaconBlock::new,
            solid().noOcclusion().lightLevel(state -> 12));

    public static final DeferredBlock<SupplyBlock> POWER_GENERATOR = BLOCKS.registerBlock("power_generator",
            properties -> new SupplyBlock(DeviceRecord.Type.GENERATOR, 1, 16, properties), solid().noOcclusion());

    public static final DeferredBlock<BehaviorPostBlock> BEHAVIOR_POST = BLOCKS.registerBlock("behavior_post", BehaviorPostBlock::new, solid().noOcclusion().lightLevel(state -> 7));
    public static final DeferredBlock<SupplyBlock> SAMPLE_ANALYZER = BLOCKS.registerBlock("sample_analyzer",
            properties -> new SupplyBlock(DeviceRecord.Type.ANALYZER, 1, 16, properties), solid().noOcclusion().lightLevel(state -> state.getValue(SupplyBlock.FILL) > 0 ? 6 : 2));
    public static final DeferredBlock<SupplyBlock> ROBOT_WORKBENCH = BLOCKS.registerBlock("robot_workbench",
            properties -> new SupplyBlock(DeviceRecord.Type.WORKBENCH, 1, 14, properties), solid().noOcclusion());
    public static final DeferredBlock<PowerNodeBlock> BATTERY_BANK = BLOCKS.registerBlock("battery_bank",
            properties -> new PowerNodeBlock(DeviceRecord.Type.BATTERY, 16, properties), solid().noOcclusion().lightLevel(state -> state.getValue(PowerNodeBlock.CHARGE)));
    public static final DeferredBlock<PowerNodeBlock> POWER_DISTRIBUTOR = BLOCKS.registerBlock("power_distributor",
            properties -> new PowerNodeBlock(DeviceRecord.Type.DISTRIBUTOR, 16, properties), solid().noOcclusion().lightLevel(state -> state.getValue(PowerNodeBlock.CHARGE) * 2));
    public static final DeferredBlock<PowerNodeBlock> SOLAR_PANEL = BLOCKS.registerBlock("solar_panel",
            properties -> new PowerNodeBlock(DeviceRecord.Type.PANEL_SOLAR, 9, properties), solid().noOcclusion());
    public static final DeferredBlock<PowerCableBlock> POWER_CABLE = BLOCKS.registerBlock("power_cable", PowerCableBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1, 6).sound(SoundType.WOOL).noOcclusion());

    public static final List<DeferredBlock<Block>> BUILDING_BLOCKS = List.of(
            BLOCKS.registerSimpleBlock("wall_panel", solid()),
            BLOCKS.registerSimpleBlock("banded_wall_panel", solid()),
            BLOCKS.registerSimpleBlock("wall_vent", solid()),
            BLOCKS.registerSimpleBlock("facility_floor", solid()),
            BLOCKS.registerSimpleBlock("hazard_floor", solid()),
            BLOCKS.registerSimpleBlock("supply_crate_red", solid()),
            BLOCKS.registerSimpleBlock("supply_crate_blue", solid()),
            BLOCKS.registerSimpleBlock("ceiling_light", solid().lightLevel(state -> 15)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DoorBlockEntity>> DOOR_ENTITY = BLOCK_ENTITIES.register("door",
            () -> BlockEntityType.Builder.of(DoorBlockEntity::new, SECURITY_DOOR.get(), CONTAINMENT_GATE.get(), SECURITY_BARRIER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TreatmentArmBlockEntity>> ARM_ENTITY = BLOCK_ENTITIES.register("treatment_arm",
            () -> BlockEntityType.Builder.of(TreatmentArmBlockEntity::new, TREATMENT_ARM.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BuoyBlockEntity>> BUOY_ENTITY = BLOCK_ENTITIES.register("buoy",
            () -> BlockEntityType.Builder.of(BuoyBlockEntity::new, SEA_BUOY.get(), GATE_BUOY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MonitorBlockEntity>> MONITOR_ENTITY = BLOCK_ENTITIES.register("medical_monitor",
            () -> BlockEntityType.Builder.of(MonitorBlockEntity::new, MEDICAL_MONITOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MedicalCabinetBlockEntity>> CABINET_ENTITY = BLOCK_ENTITIES.register("medical_cabinet",
            () -> BlockEntityType.Builder.of(MedicalCabinetBlockEntity::new, MEDICAL_CABINET.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StorageBayBlockEntity>> STORAGE_ENTITY = BLOCK_ENTITIES.register("storage_bay",
            () -> BlockEntityType.Builder.of(StorageBayBlockEntity::new, STORAGE_BAY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScreenBlockEntity>> SCREEN_ENTITY = BLOCK_ENTITIES.register("command_screen",
            () -> BlockEntityType.Builder.of(ScreenBlockEntity::new, COMMAND_SCREEN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CameraBlockEntity>> CAMERA_ENTITY = BLOCK_ENTITIES.register("security_camera",
            () -> BlockEntityType.Builder.of(CameraBlockEntity::new, SECURITY_CAMERA.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SupplyBlockEntity>> SUPPLY_ENTITY = BLOCK_ENTITIES.register("supplies",
            () -> BlockEntityType.Builder.of(SupplyBlockEntity::new, SUPPLY_DEPOT.get(), FEEDING_STATION.get(), POWER_GENERATOR.get(),
                    SAMPLE_ANALYZER.get(), ROBOT_WORKBENCH.get()).build(null));

    private static BlockBehaviour.Properties solid() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 9).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops();
    }

    private static DeferredBlock<ChargingStationBlock> station(String name, UnitType type) {
        return BLOCKS.registerBlock(name, properties -> new ChargingStationBlock(type, properties),
                stationProperties());
    }

    private static BlockBehaviour.Properties stationProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                .requiresCorrectToolForDrops().lightLevel(state -> state.getValue(ChargingStationBlock.CHARGING) ? 9 : 3);
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }

    private ModBlocks() {}
}
