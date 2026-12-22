package com.silencedc.mantahcorp.registry;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.infrastructure.AlarmBlock;
import com.silencedc.mantahcorp.infrastructure.ClimatePanelBlock;
import com.silencedc.mantahcorp.infrastructure.ControlPanelBlock;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorBlockEntity;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.ElevatorPlatformBlock;
import com.silencedc.mantahcorp.infrastructure.FloorMarkerBlock;
import com.silencedc.mantahcorp.robot.ChargingStationBlock;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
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
    public static final DeferredBlock<ChargingStationBlock> TRANSPORTER_STATION = station("transporter_station", UnitType.TRANSPORTER);

    public static final DeferredBlock<DoorBlock> SECURITY_DOOR = BLOCKS.registerBlock("security_door",
            properties -> new DoorBlock(DoorKind.DOOR, properties), solid().strength(5, 30).noOcclusion());
    public static final DeferredBlock<DoorBlock> CONTAINMENT_GATE = BLOCKS.registerBlock("containment_gate",
            properties -> new DoorBlock(DoorKind.GATE, properties), solid().strength(8, 60).noOcclusion());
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
    public static final DeferredBlock<TransparentBlock> DOME_GLASS = BLOCKS.registerBlock("dome_glass", TransparentBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(4, 1200).sound(SoundType.GLASS).noOcclusion()
                    .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false));
    public static final DeferredBlock<Block> DOME_FRAME = BLOCKS.registerSimpleBlock("dome_frame", solid().strength(5, 1200));

    public static final List<DeferredBlock<Block>> BUILDING_BLOCKS = List.of(
            BLOCKS.registerSimpleBlock("wall_panel", solid()),
            BLOCKS.registerSimpleBlock("banded_wall_panel", solid()),
            BLOCKS.registerSimpleBlock("wall_vent", solid()),
            BLOCKS.registerSimpleBlock("facility_floor", solid()),
            BLOCKS.registerSimpleBlock("hazard_floor", solid()),
            BLOCKS.registerSimpleBlock("ceiling_light", solid().lightLevel(state -> 15)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DoorBlockEntity>> DOOR_ENTITY = BLOCK_ENTITIES.register("door",
            () -> BlockEntityType.Builder.of(DoorBlockEntity::new, SECURITY_DOOR.get(), CONTAINMENT_GATE.get()).build(null));

    private static BlockBehaviour.Properties solid() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 9).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops();
    }

    private static DeferredBlock<ChargingStationBlock> station(String name, UnitType type) {
        return BLOCKS.registerBlock(name, properties -> new ChargingStationBlock(type, properties),
                BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                        .requiresCorrectToolForDrops().lightLevel(state -> state.getValue(ChargingStationBlock.CHARGING) ? 9 : 3));
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }

    private ModBlocks() {}
}
